package com.example.data.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import com.example.data.preferences.VoiceEffectMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure-Kotlin 16-bit mono PCM voice DSP processor implementing all five NEXAGRAM voice presets:
 * Normal, Echo, Robot, Adult (deeper pitch), and Child (higher pitch).
 */
object VoiceEffectProcessor {

    const val DEFAULT_SAMPLE_RATE = 22_050

    fun processPcm16(
        samples: ShortArray,
        sampleRate: Int,
        mode: VoiceEffectMode,
    ): ShortArray {
        if (samples.isEmpty() || mode == VoiceEffectMode.NORMAL) {
            return samples.copyOf()
        }
        return when (mode) {
            VoiceEffectMode.NORMAL -> samples.copyOf()
            VoiceEffectMode.ECHO -> applyEcho(samples, sampleRate)
            VoiceEffectMode.ROBOT -> applyRobot(samples, sampleRate)
            VoiceEffectMode.ADULT -> applyPitchShift(samples, pitchFactor = 0.78f)
            VoiceEffectMode.CHILD -> applyPitchShift(samples, pitchFactor = 1.34f)
        }
    }

    private fun applyEcho(samples: ShortArray, sampleRate: Int): ShortArray {
        val delay1 = (sampleRate * 0.16f).roundToInt().coerceAtLeast(1)
        val delay2 = (sampleRate * 0.32f).roundToInt().coerceAtLeast(delay1 + 1)
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            var mixed = samples[i].toFloat()
            if (i >= delay1) mixed += out[i - delay1] * 0.45f
            if (i >= delay2) mixed += samples[i - delay2] * 0.22f
            out[i] = softClipToShort(mixed)
        }
        return out
    }

    private fun applyRobot(samples: ShortArray, sampleRate: Int): ShortArray {
        val carrierHz = 95.0
        val out = ShortArray(samples.size)
        val twoPiFOverSr = 2.0 * PI * carrierHz / sampleRate.toDouble()
        for (i in samples.indices) {
            val carrier = sin(i * twoPiFOverSr)
            val dry = samples[i].toDouble()
            // Blend ring-modulated carrier with metallic quantized harmonic edge
            val modulated = (dry * carrier * 0.85) + (dry * 0.25)
            val quantized = (modulated / 256.0).roundToInt() * 256.0
            out[i] = softClipToShort((modulated * 0.7 + quantized * 0.3).toFloat())
        }
        return out
    }

    /**
     * Granular overlap-add pitch shifter preserving approximate clip duration while shifting formants.
     * pitchFactor < 1.0 produces a deeper ("Adult") voice; > 1.0 produces a higher ("Child") voice.
     */
    private fun applyPitchShift(samples: ShortArray, pitchFactor: Float): ShortArray {
        if (samples.size < 64) return samples.copyOf()
        val windowSize = 1024
        val hopOut = windowSize / 2
        val out = FloatArray(samples.size)
        val norm = FloatArray(samples.size)

        var outPos = 0
        while (outPos < samples.size) {
            val frameLen = minOf(windowSize, samples.size - outPos)
            for (j in 0 until frameLen) {
                val srcPos = outPos + j * pitchFactor
                val i0 = srcPos.toInt().coerceIn(0, samples.lastIndex)
                val i1 = (i0 + 1).coerceIn(0, samples.lastIndex)
                val frac = (srcPos - i0).coerceIn(0f, 1f)
                val interp = samples[i0] * (1f - frac) + samples[i1] * frac
                val hann = (0.5 * (1.0 - kotlin.math.cos(2.0 * PI * j / frameLen))).toFloat()
                out[outPos + j] += interp * hann
                norm[outPos + j] += hann
            }
            outPos += hopOut
        }

        return ShortArray(samples.size) { i ->
            val v = if (norm[i] > 1e-4f) out[i] / norm[i] else samples[i].toFloat()
            softClipToShort(v)
        }
    }

    private fun softClipToShort(value: Float): Short {
        return value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    /**
     * Writes a standard 16-bit mono PCM RIFF/WAVE file readable by Android MediaPlayer and TDLib.
     */
    fun writeWavFile(samples: ShortArray, sampleRate: Int, outFile: File) {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) pcmBytes.putShort(s)

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes.array())
            fos.flush()
        }
    }
}

/**
 * Dual-mode voice note recorder:
 * - Uses compact AAC MediaRecorder for [VoiceEffectMode.NORMAL].
 * - Uses raw PCM AudioRecord + [VoiceEffectProcessor] WAV rendering when Echo/Robot/Adult/Child is active.
 */
class EffectVoiceNoteRecorder(private val context: Context) {
    private val normalRecorder = VoiceNoteRecorder(context)
    private var activeEffect: VoiceEffectMode = VoiceEffectMode.NORMAL

    @Volatile
    private var isPcmRecording = false
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private var pcmBuffer = ByteArrayOutputStream()
    private var startedAtMillis: Long = 0L

    @SuppressLint("MissingPermission")
    fun startRecording(effectMode: VoiceEffectMode): Boolean {
        stopAndDiscard()
        activeEffect = effectMode
        if (effectMode == VoiceEffectMode.NORMAL) {
            return normalRecorder.startRecording()
        }

        return runCatching {
            val sampleRate = VoiceEffectProcessor.DEFAULT_SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val ar = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                ar.release()
                return false
            }

            pcmBuffer = ByteArrayOutputStream()
            audioRecord = ar
            isPcmRecording = true
            startedAtMillis = System.currentTimeMillis()
            ar.startRecording()

            recordThread = Thread({
                val chunk = ByteArray(minBuf)
                while (isPcmRecording) {
                    val read = ar.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        synchronized(pcmBuffer) {
                            pcmBuffer.write(chunk, 0, read)
                        }
                    }
                }
            }, "nexagram-voice-dsp").apply { start() }
            true
        }.getOrElse {
            stopAndDiscard()
            false
        }
    }

    fun stopAndFinalize(): Pair<String, Int>? {
        if (activeEffect == VoiceEffectMode.NORMAL) {
            return normalRecorder.stopAndFinalize()
        }

        isPcmRecording = false
        val ar = audioRecord
        audioRecord = null
        runCatching { ar?.stop() }
        runCatching { recordThread?.join(600L) }
        recordThread = null
        runCatching { ar?.release() }

        val rawBytes = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        pcmBuffer.reset()
        if (rawBytes.size < 2) return null

        val sampleCount = rawBytes.size / 2
        val rawSamples = ShortArray(sampleCount)
        ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawSamples)

        val processed = VoiceEffectProcessor.processPcm16(
            samples = rawSamples,
            sampleRate = VoiceEffectProcessor.DEFAULT_SAMPLE_RATE,
            mode = activeEffect,
        )

        val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
        val outFile = File(dir, "voice_${activeEffect.name.lowercase()}_${System.currentTimeMillis()}.wav")
        return runCatching {
            VoiceEffectProcessor.writeWavFile(processed, VoiceEffectProcessor.DEFAULT_SAMPLE_RATE, outFile)
            val durationSec = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
            if (outFile.exists() && outFile.length() > 44L) outFile.absolutePath to durationSec else null
        }.getOrElse {
            outFile.delete()
            null
        }
    }

    fun stopAndDiscard() {
        normalRecorder.stopAndDiscard()
        isPcmRecording = false
        val ar = audioRecord
        audioRecord = null
        runCatching { ar?.stop() }
        runCatching { recordThread?.join(300L) }
        recordThread = null
        runCatching { ar?.release() }
        synchronized(pcmBuffer) { pcmBuffer.reset() }
    }
}

/**
 * Extracts audio duration in seconds from a local file or SAF Uri using Android MediaMetadataRetriever.
 */
suspend fun resolveAudioDurationSec(context: Context, uriOrPath: String): Int = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        if (uriOrPath.startsWith("content://") || uriOrPath.startsWith("file://")) {
            retriever.setDataSource(context, Uri.parse(uriOrPath))
        } else {
            retriever.setDataSource(uriOrPath)
        }
        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1_000L
        (ms / 1000L).toInt().coerceAtLeast(1)
    } catch (_: Throwable) {
        1
    } finally {
        runCatching { retriever.release() }
    }
}
