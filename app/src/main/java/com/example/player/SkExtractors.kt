package com.example.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.SniffFailure
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The standard Media3 file readers, with one repair: a Matroska / WebM file with no seek index or no duration (typical for a file
 * saved from a browser) normally cannot be seeked, every jump starts at 0:00. For a file on the phone, such a file is now indexed
 * by reading it (see [MatroskaScanner]), so seeking, skipping 10 seconds and resuming work like in MX Player.
 */
@OptIn(UnstableApi::class)
class SkExtractorsFactory(private val context: Context) : ExtractorsFactory {
    private val base = DefaultExtractorsFactory()

    override fun createExtractors(): Array<Extractor> = base.createExtractors()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders)
            .map { e -> if (e is MatroskaExtractor) SeekableMatroskaExtractor(e) { openLocal(uri) } else e }
            .toTypedArray()

    // DefaultMediaSourceFactory configures the factory it is given (for example the subtitle parsing of tracks inside the file):
    // these settings must reach the standard factory, or embedded subtitles stop working.
    @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled: Boolean): ExtractorsFactory {
        base.experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled); return this
    }

    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        base.setSubtitleParserFactory(subtitleParserFactory); return this
    }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecsToParseWithinGopSampleDependencies: Int): ExtractorsFactory {
        base.experimentalSetCodecsToParseWithinGopSampleDependencies(codecsToParseWithinGopSampleDependencies); return this
    }

    /** Opens a file on the phone for reading at any position. Web addresses are not scanned (null). */
    private fun openLocal(uri: Uri): RandomSource? = runCatching {
        when (uri.scheme) {
            null, "", "file" -> uri.path?.let { FileSource(null, RandomAccessFile(File(it), "r").channel) }
            "content" -> context.contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
                FileSource(pfd, FileInputStream(pfd.fileDescriptor).channel)
            }
            else -> null
        }?.takeIf { it.length > 0 }
    }.getOrNull()

    private class FileSource(private val pfd: ParcelFileDescriptor?, private val channel: FileChannel) : RandomSource {
        override val length: Long = runCatching { channel.size() }.getOrDefault(0L)
        override fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int = channel.read(ByteBuffer.wrap(buf, off, len), pos)
        override fun close() { runCatching { channel.close() }; runCatching { pfd?.close() } }
    }
}

/** Passes everything to the real Matroska reader, and replaces its "cannot seek" answer with a seek map made by [MatroskaScanner]. */
@OptIn(UnstableApi::class)
class SeekableMatroskaExtractor(private val delegate: Extractor, private val openSource: () -> RandomSource?) : Extractor {
    private var scanner: MatroskaScanner? = null

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun getSniffFailureDetails(): List<SniffFailure> = delegate.sniffFailureDetails

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)
            override fun endTracks() = output.endTracks()
            override fun seekMap(seekMap: SeekMap) { output.seekMap(if (seekMap.isSeekable) seekMap else scanned() ?: seekMap) }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)

    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)

    override fun release() {
        scanner?.close(); scanner = null
        delegate.release()
    }

    override fun getUnderlyingImplementation(): Extractor = delegate.underlyingImplementation

    /** A seek map made by reading the file, or null when that is not possible (then the file stays as it was: playable, not seekable). */
    private fun scanned(): SeekMap? {
        val source = openSource() ?: return null
        val sc = MatroskaScanner(source)
        val ok = runCatching { sc.open() }.getOrDefault(false)
        if (!ok) { sc.close(); return null }
        scanner?.close()
        scanner = sc
        return object : SeekMap {
            override fun isSeekable(): Boolean = true
            override fun getDurationUs(): Long = sc.durationUs
            override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints = runCatching {
                val c = sc.seek(timeUs.coerceIn(0L, sc.durationUs))
                SeekMap.SeekPoints(SeekPoint(sc.ticksToUs(c.ticks), c.pos))
            }.getOrDefault(SeekMap.SeekPoints(SeekPoint.START))
        }
    }
}
