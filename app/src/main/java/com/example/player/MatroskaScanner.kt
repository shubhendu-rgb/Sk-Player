package com.example.player

/** Random access to the bytes of a local file. */
interface RandomSource {
    val length: Long
    /** Reads up to [len] bytes at [pos]; returns the count, or -1 at the end of the file. */
    fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int
    fun close()
}

/**
 * Finds where to jump in a Matroska / WebM file that has no seek index (no Cues) or no duration, like many files saved from a
 * browser, a recording or a live stream. Media3 plays such a file but cannot seek in it (every seek starts again from 0:00).
 *
 * This does what FFmpeg and MX Player do: it reads the file itself. The duration comes from the header, or from the last cluster;
 * a jump goes by bisection on the file position, looking at the time stamp of the cluster found there.
 * Pure Kotlin, no Android classes, so it can be tested on a computer.
 */
class MatroskaScanner(private val src: RandomSource) {
    class Cluster(val pos: Long, val ticks: Long)

    var durationUs: Long = -1L; private set
    private var scaleNs = 1_000_000L
    private var first: Cluster? = null

    // ---- small buffered reader ----
    private val buf = ByteArray(64 * 1024)
    private var bufPos = -1L
    private var bufLen = 0

    private fun byteAt(pos: Long): Int {
        if (pos < 0 || pos >= src.length) return -1
        if (bufPos < 0 || pos < bufPos || pos >= bufPos + bufLen) {
            bufLen = src.read(pos, buf, 0, buf.size).coerceAtLeast(0)
            bufPos = pos
            if (bufLen == 0) { bufPos = -1; return -1 }
        }
        return buf[(pos - bufPos).toInt()].toInt() and 0xFF
    }

    /** Element id with its length marker bits kept (as written in the specification). Returns (id, length in bytes) or null. */
    private fun readId(pos: Long): Pair<Long, Int>? {
        val b0 = byteAt(pos)
        if (b0 <= 0) return null
        val n = Integer.numberOfLeadingZeros(b0) - 24 + 1
        if (n > 4) return null
        var v = b0.toLong()
        for (i in 1 until n) { val b = byteAt(pos + i); if (b < 0) return null; v = (v shl 8) or b.toLong() }
        return v to n
    }

    /** Element size. -1 = unknown size. Returns (size, length in bytes) or null. */
    private fun readSize(pos: Long): Pair<Long, Int>? {
        val b0 = byteAt(pos)
        if (b0 <= 0) return null
        val n = Integer.numberOfLeadingZeros(b0) - 24 + 1
        if (n > 8) return null
        var v = (b0 and (0xFF shr n)).toLong()
        var allOnes = v == (0xFF shr n).toLong()
        for (i in 1 until n) {
            val b = byteAt(pos + i); if (b < 0) return null
            if (b != 0xFF) allOnes = false
            v = (v shl 8) or b.toLong()
        }
        return (if (allOnes) -1L else v) to n
    }

    private fun readUInt(pos: Long, len: Int): Long {
        var v = 0L
        for (i in 0 until len) { val b = byteAt(pos + i); if (b < 0) return -1; v = (v shl 8) or b.toLong() }
        return v
    }

    private fun readFloat(pos: Long, len: Int): Double {
        val bits = readUInt(pos, len)
        return when (len) { 4 -> java.lang.Float.intBitsToFloat(bits.toInt()).toDouble(); 8 -> java.lang.Double.longBitsToDouble(bits); else -> 0.0 }
    }

    // ---- opening ----
    /** Reads the start of the file. False when this does not look like a Matroska file that can be scanned. */
    fun open(): Boolean {
        var pos = 0L
        val ebml = readId(pos) ?: return false
        if (ebml.first != ID_EBML) return false
        val ebmlSize = readSize(pos + ebml.second) ?: return false
        if (ebmlSize.first < 0) return false
        pos += ebml.second + ebmlSize.second + ebmlSize.first
        val seg = readId(pos) ?: return false
        if (seg.first != ID_SEGMENT) return false
        val segSize = readSize(pos + seg.second) ?: return false
        pos += seg.second + segSize.second

        var headerDurationTicks = 0.0
        while (first == null) {
            val id = readId(pos) ?: return false
            val size = readSize(pos + id.second) ?: return false
            val start = pos + id.second + size.second
            when (id.first) {
                ID_CLUSTER -> { first = clusterAt(pos) ?: return false }
                ID_INFO -> {
                    if (size.first < 0) return false
                    var p = start
                    val end = start + size.first
                    while (p < end) {
                        val cid = readId(p) ?: break
                        val csize = readSize(p + cid.second) ?: break
                        val cstart = p + cid.second + csize.second
                        if (csize.first < 0) break
                        if (cid.first == ID_TIMECODE_SCALE) readUInt(cstart, csize.first.toInt()).takeIf { it > 0 }?.let { scaleNs = it }
                        if (cid.first == ID_DURATION) headerDurationTicks = readFloat(cstart, csize.first.toInt())
                        p = cstart + csize.first
                    }
                    pos = end
                }
                else -> { if (size.first < 0) return false; pos = start + size.first }
            }
            if (pos >= src.length) return false
        }
        durationUs = if (headerDurationTicks > 0) (headerDurationTicks * scaleNs / 1000.0).toLong() else estimateDuration()
        return durationUs > 0
    }

    // ---- clusters ----
    /** The cluster that starts exactly at [pos], with its time stamp; null if there is none (a false match). */
    private fun clusterAt(pos: Long): Cluster? {
        val id = readId(pos) ?: return null
        if (id.first != ID_CLUSTER) return null
        val size = readSize(pos + id.second) ?: return null
        var p = pos + id.second + size.second
        // a real cluster starts with its Timecode element (this is what rules out the same four bytes inside video data);
        // some muxers put a CRC-32 or a Void element in front of it
        var tid = readId(p) ?: return null
        var skipped = 0
        while ((tid.first == ID_CRC32 || tid.first == ID_VOID) && skipped++ < 3) {
            val s = readSize(p + tid.second) ?: return null
            if (s.first < 0) return null
            p += tid.second + s.second + s.first
            tid = readId(p) ?: return null
        }
        if (tid.first != ID_TIMECODE) return null
        val tsize = readSize(p + tid.second) ?: return null
        if (tsize.first !in 1..8) return null
        p += tid.second + tsize.second
        val ticks = readUInt(p, tsize.first.toInt())
        if (ticks < 0) return null
        return Cluster(pos, ticks)
    }

    /** The first cluster that starts at or after [from] and before [limit]. */
    private fun clusterFrom(from: Long, limit: Long): Cluster? {
        var p = from
        val end = minOf(limit, src.length)
        while (p < end) {
            val b = byteAt(p)
            if (b < 0) return null
            if (b == 0x1F && byteAt(p + 1) == 0x43 && byteAt(p + 2) == 0xB6 && byteAt(p + 3) == 0x75) {
                clusterAt(p)?.let { return it }
            }
            p++
        }
        return null
    }

    /** The cluster to start playing from for [timeUs]: the last one that starts at or before that time. */
    @Synchronized
    fun seek(timeUs: Long): Cluster {
        val head = first!!
        val target = timeUs.coerceAtLeast(0L) * 1000L / scaleNs
        if (target <= head.ticks) return head
        var lo = head
        var hi = src.length
        while (hi - lo.pos > 256 * 1024) {
            val mid = lo.pos + (hi - lo.pos) / 2
            val c = clusterFrom(mid, hi)
            if (c == null) hi = mid
            else if (c.ticks <= target) lo = c
            else hi = c.pos
        }
        while (true) {
            val next = clusterFrom(lo.pos + 1, hi) ?: break
            if (next.ticks > target) break
            lo = next
        }
        return lo
    }

    fun ticksToUs(ticks: Long): Long = ticks * scaleNs / 1000L

    // ---- duration of a file whose header has none ----
    private fun estimateDuration(): Long {
        var window = 8L * 1024 * 1024
        while (true) {
            val from = (src.length - window).coerceAtLeast(0L)
            var last: Cluster? = null
            var p = from
            while (true) { val c = clusterFrom(p, src.length) ?: break; last = c; p = c.pos + 1 }
            if (last != null) {
                val endTicks = lastBlockTicks(last)
                return endTicks * scaleNs / 1000L
            }
            if (from == 0L || window >= 64L * 1024 * 1024) return -1L
            window *= 2
        }
    }

    /** Latest time (cluster ticks) found inside a cluster: its blocks carry a time relative to the cluster. */
    private fun lastBlockTicks(c: Cluster): Long {
        val id = readId(c.pos)!!
        val size = readSize(c.pos + id.second)!!
        var p = c.pos + id.second + size.second
        val end = if (size.first >= 0) p + size.first else src.length
        var best = c.ticks
        var guard = 0
        while (p < end && guard++ < 2_000_000) {
            val cid = readId(p) ?: break
            if (cid.first == ID_CLUSTER || cid.first == ID_CUES || cid.first == ID_TAGS) break
            val csize = readSize(p + cid.second) ?: break
            val cstart = p + cid.second + csize.second
            if (csize.first < 0) break
            when (cid.first) {
                ID_SIMPLE_BLOCK -> best = maxOf(best, c.ticks + blockRel(cstart))
                ID_BLOCK_GROUP -> {
                    var q = cstart
                    val gend = cstart + csize.first
                    var dur = 0L
                    var rel = Long.MIN_VALUE
                    while (q < gend) {
                        val gid = readId(q) ?: break
                        val gsize = readSize(q + gid.second) ?: break
                        val gstart = q + gid.second + gsize.second
                        if (gsize.first < 0) break
                        if (gid.first == ID_BLOCK) rel = blockRel(gstart)
                        if (gid.first == ID_BLOCK_DURATION) dur = readUInt(gstart, gsize.first.toInt()).coerceAtLeast(0)
                        q = gstart + gsize.first
                    }
                    if (rel != Long.MIN_VALUE) best = maxOf(best, c.ticks + rel + dur)
                }
            }
            p = cstart + csize.first
        }
        return best
    }

    /** The time of a block relative to its cluster (a signed 16 bit number after the track number). */
    private fun blockRel(blockStart: Long): Long {
        val t = readSize(blockStart) ?: return 0L
        val hi = byteAt(blockStart + t.second); val lo = byteAt(blockStart + t.second + 1)
        if (hi < 0 || lo < 0) return 0L
        return ((hi shl 8) or lo).toShort().toLong()
    }

    fun close() = src.close()

    private companion object {
        const val ID_EBML = 0x1A45DFA3L
        const val ID_SEGMENT = 0x18538067L
        const val ID_INFO = 0x1549A966L
        const val ID_TIMECODE_SCALE = 0x2AD7B1L
        const val ID_DURATION = 0x4489L
        const val ID_CLUSTER = 0x1F43B675L
        const val ID_CUES = 0x1C53BB6BL
        const val ID_TAGS = 0x1254C367L
        const val ID_TIMECODE = 0xE7L
        const val ID_CRC32 = 0xBFL
        const val ID_VOID = 0xECL
        const val ID_SIMPLE_BLOCK = 0xA3L
        const val ID_BLOCK_GROUP = 0xA0L
        const val ID_BLOCK = 0xA1L
        const val ID_BLOCK_DURATION = 0x9BL
    }
}
