package com.example.core.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies the audio track out of a video without re-encoding (fast, no battery drain).
 * The file extension matches the real container (m4a / webm / 3gp / ogg), so players open it correctly.
 */
object AudioExtractor {

    suspend fun extract(context: Context, videoUri: String, title: String): File? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            val uri = Uri.parse(videoUri)
            if (uri.scheme == "content") extractor.setDataSource(context, uri, null) else extractor.setDataSource(uri.path ?: videoUri)

            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext null
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()

            val (container, ext) = when {
                mime.contains("opus") || mime.contains("vorbis") -> MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM to "webm"
                mime.contains("amr") || mime.contains("3gpp") -> MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP to "3gp"
                else -> MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 to "m4a"
            }
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).apply { mkdirs() }
            val out = File(dir, title.replace(Regex("[^A-Za-z0-9_.\\- ]"), "_").take(80) + ".$ext")

            extractor.selectTrack(track)
            val muxer = MediaMuxer(out.absolutePath, container)
            val dst = muxer.addTrack(format)
            muxer.start()
            val buf = ByteBuffer.allocate(runCatching { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(256 * 1024))
            val info = MediaCodec.BufferInfo()
            while (true) {
                val n = extractor.readSampleData(buf, 0)
                if (n < 0) break
                info.set(0, n, extractor.sampleTime, extractor.sampleFlags)
                muxer.writeSampleData(dst, buf, info)
                extractor.advance()
            }
            muxer.stop(); muxer.release()
            android.media.MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), null, null)
            out
        } catch (e: Exception) { null } finally { extractor.release() }
    }
}
