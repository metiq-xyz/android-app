package xyz.metiq.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.Closeable
import java.io.File
import java.nio.ByteOrder

/**
 * Decodes an audio file a piece at a time, starting over at the end. Unlike [PcmStore] it never
 * holds the whole sound, so a user's file can be any length.
 */
internal class FileLoop(file: File) : Closeable {
    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var samplesThisPass = 0L

    var sampleRate = 0
        private set
    var channelCount = 0
        private set
    val channelMask: Int
        get() = if (channelCount == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO

    init {
        try {
            extractor.setDataSource(file.path)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track")
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            readFormat(format)
            format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also {
                it.configure(format, null, null, 0)
                it.start()
            }
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    private fun readFormat(format: MediaFormat) {
        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        require(channelCount in 1..2) { "Unsupported channel count: $channelCount" }
    }

    /** The next decoded samples, or null when none are ready yet. */
    fun next(): ShortArray? {
        val c = codec ?: error("Closed")
        if (!inputDone) {
            val input = c.dequeueInputBuffer(TIMEOUT_US)
            if (input >= 0) {
                val read = extractor.readSampleData(c.getInputBuffer(input)!!, 0)
                if (read < 0) {
                    c.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    c.queueInputBuffer(input, 0, read, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }
        }
        val output = c.dequeueOutputBuffer(info, TIMEOUT_US)
        if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) readFormat(c.outputFormat)
        if (output < 0) return null
        val buffer = c.getOutputBuffer(output)!!
        buffer.position(info.offset).limit(info.offset + info.size)
        val samples = ShortArray(info.size / 2)
        buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
        c.releaseOutputBuffer(output, false)
        samplesThisPass += samples.size
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            check(samplesThisPass > 0) { "No audio in the file" }
            samplesThisPass = 0
            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            c.flush()
            inputDone = false
        }
        return samples.takeIf { it.isNotEmpty() }
    }

    override fun close() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        extractor.release()
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
