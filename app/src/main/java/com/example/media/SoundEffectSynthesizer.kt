package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import com.example.model.SoundEffectType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "SoundEffectSynth"
private const val SAMPLE_RATE = 22050

class SoundEffectSynthesizer(private val context: Context) {

    private var soundPool: SoundPool? = null
    private val loadedIds = mutableMapOf<SoundEffectType, Int>()
    private var isInitialized = false

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (isInitialized) return@withContext
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attrs)
                .build()

            val sfxDir = File(context.cacheDir, "sfx_bank").apply { mkdirs() }
            SoundEffectType.entries.forEach { type ->
                val wavFile = File(sfxDir, "${type.name.lowercase()}.wav")
                if (!wavFile.exists()) {
                    val pcm = synthesizePcm(type)
                    writeWavFile(wavFile, pcm)
                }
                val soundId = pool.load(wavFile.absolutePath, 1)
                loadedIds[type] = soundId
            }
            soundPool = pool
            isInitialized = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize SoundEffectSynthesizer", e)
        }
    }

    fun play(type: SoundEffectType, volume: Float = 0.85f) {
        val pool = soundPool ?: return
        val id = loadedIds[type] ?: return
        val clampedVol = volume.coerceIn(0.1f, 1.0f)
        pool.play(id, clampedVol, clampedVol, 1, 0, 1.0f)
    }

    fun release() {
        soundPool?.release()
        soundPool = null
        loadedIds.clear()
        isInitialized = false
    }

    private fun synthesizePcm(type: SoundEffectType): ShortArray {
        val rng = Random(type.ordinal + 42)
        return when (type) {
            SoundEffectType.WHOOSH -> {
                val len = (SAMPLE_RATE * 0.45).toInt()
                ShortArray(len) { i ->
                    val t = i.toFloat() / len
                    val env = sin(PI * t).toFloat()
                    val noise = (rng.nextFloat() * 2f - 1f)
                    val sweep = sin(2.0 * PI * (180.0 + 900.0 * sin(PI * t)) * (i.toDouble() / SAMPLE_RATE)).toFloat()
                    ((noise * 0.55f + sweep * 0.35f) * env * 22000f).toInt().coerceIn(-32767, 32767).toShort()
                }
            }

            SoundEffectType.BASS_DROP -> {
                val len = (SAMPLE_RATE * 0.65).toInt()
                var phase = 0.0
                ShortArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val freq = 145.0 * exp(-t * 4.2) + 38.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = exp(-t * 4.5).toFloat()
                    val punch = sin(phase).toFloat()
                    (punch * env * 30000f).toInt().coerceIn(-32767, 32767).toShort()
                }
            }

            SoundEffectType.CAMERA_SHUTTER -> {
                val len = (SAMPLE_RATE * 0.18).toInt()
                ShortArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val click1 = if (t < 0.025f) (rng.nextFloat() * 2f - 1f) * exp(-t * 140f) else 0f
                    val click2 = if (t in 0.07f..0.11f) (rng.nextFloat() * 2f - 1f) * exp(-(t - 0.07f) * 130f) else 0f
                    ((click1 + click2) * 26000f).toInt().coerceIn(-32767, 32767).toShort()
                }
            }

            SoundEffectType.RISER -> {
                val len = (SAMPLE_RATE * 0.85).toInt()
                var phase = 0.0
                ShortArray(len) { i ->
                    val p = i.toFloat() / len
                    val freq = 160.0 + p * p * 1100.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = p * p
                    val shimmer = sin(phase).toFloat() + (rng.nextFloat() * 2f - 1f) * 0.18f
                    (shimmer * env * 22000f).toInt().coerceIn(-32767, 32767).toShort()
                }
            }

            SoundEffectType.POP_NOTIFICATION -> {
                val len = (SAMPLE_RATE * 0.16).toInt()
                var phase = 0.0
                ShortArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val freq = 480.0 + 620.0 * (1.0 - exp(-t * 28.0))
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val env = exp(-t * 24.0).toFloat()
                    (sin(phase).toFloat() * env * 26000f).toInt().coerceIn(-32767, 32767).toShort()
                }
            }

            SoundEffectType.APPLAUSE -> {
                val len = (SAMPLE_RATE * 0.9).toInt()
                ShortArray(len) { i ->
                    val p = i.toFloat() / len
                    val env = sin(PI * p).toFloat()
                    val burst = if (i % 410 < 70) 1.0f else 0.35f
                    val noise = (rng.nextFloat() * 2f - 1f)
                    (noise * env * burst * 18000f).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }
    }

    private fun writeWavFile(file: File, samples: ShortArray) {
        val dataBytes = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataBytes)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort()) // PCM
            putShort(1.toShort()) // Mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray())
            putInt(dataBytes)
        }.array()

        val pcmBuffer = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { pcmBuffer.putShort(it) }

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmBuffer.array())
        }
    }
}
