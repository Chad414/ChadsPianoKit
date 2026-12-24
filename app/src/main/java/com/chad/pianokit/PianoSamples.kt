package com.chad.pianokit

import android.content.res.AssetManager
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class PianoSamples private constructor(private val samples: Map<Int, ShortArray>) {
    operator fun get(root: Int, layer: Int): ShortArray = samples.getValue(root * 16 + layer)

    companion object {
        private val mutex = Mutex()
        private var cached: PianoSamples? = null

        suspend fun load(assets: AssetManager): PianoSamples = mutex.withLock {
            cached ?: PianoSamples(buildMap {
                for (root in pianoRoots) for (layer in pianoLayers) {
                    currentCoroutineContext().ensureActive()
                    put(root * 16 + layer, decode(assets, "piano/$root-$layer.ogg"))
                }
            }).also { cached = it }
        }

        private suspend fun decode(assets: AssetManager, path: String): ShortArray {
            val extractor = MediaExtractor()
            try {
                assets.openFd(path).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                val format = extractor.getTrackFormat(0)
                extractor.selectTrack(0)
                val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: throw IOException(path))
                try {
                    decoder.configure(format, null, null, 0)
                    decoder.start()
                    val info = MediaCodec.BufferInfo()
                    val pcm = ByteArrayOutputStream()
                    var inputDone = false
                    var outputDone = false
                    var idle = 0
                    while (!outputDone) {
                        currentCoroutineContext().ensureActive()
                        if (!inputDone) {
                            val input = decoder.dequeueInputBuffer(10_000)
                            if (input >= 0) {
                                val size = extractor.readSampleData(checkNotNull(decoder.getInputBuffer(input)), 0)
                                if (size < 0) {
                                    decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val output = decoder.dequeueOutputBuffer(info, 10_000)
                        when {
                            output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val decoded = decoder.outputFormat
                                check(decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE) == PIANO_RATE)
                                check(decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1)
                                check(decoded.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) == AudioFormat.ENCODING_PCM_16BIT)
                            }
                            output >= 0 -> {
                                if (info.size > 0) {
                                    val buffer = checkNotNull(decoder.getOutputBuffer(output))
                                    val bytes = ByteArray(info.size)
                                    buffer.position(info.offset)
                                    buffer.get(bytes)
                                    pcm.write(bytes)
                                }
                                outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                                decoder.releaseOutputBuffer(output, false)
                                idle = 0
                            }
                            ++idle > 200 -> throw IOException("Piano sample decoder stalled: $path")
                        }
                    }
                    val bytes = pcm.toByteArray()
                    if (bytes.size < 4 || bytes.size % 2 != 0) throw IOException("Invalid piano sample: $path")
                    val samples = ShortArray(bytes.size / 2)
                    ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer().get(samples)
                    return samples
                } finally {
                    decoder.release()
                }
            } finally {
                extractor.release()
            }
        }
    }
}
