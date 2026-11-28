package com.bookify.app.ui.reader

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 100% offline procedural paper-flip sound player backed by Android's low-latency [SoundPool] on
 * [AudioAttributes.USAGE_MEDIA] so page-turn audio responds cleanly to Media volume (including when
 * the phone ringer is in Vibrate/Silent mode) and handles rapid consecutive flips without latency.
 */
class PageFlipSoundPlayer(context: Context) {
  private val appContext: Context = context.applicationContext
  private val executor: ExecutorService = Executors.newSingleThreadExecutor()
  private val soundPool: SoundPool =
    SoundPool.Builder()
      .setMaxStreams(2)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build(),
      )
      .build()

  @Volatile private var released = false
  @Volatile private var loadedSoundId = 0
  @Volatile private var isLoaded = false
  @Volatile private var pendingPlay = false
  private var pitchStep = 0

  init {
    soundPool.setOnLoadCompleteListener { pool, sampleId, status ->
      if (released) return@setOnLoadCompleteListener
      if (status == 0 && sampleId == loadedSoundId) {
        isLoaded = true
        if (pendingPlay) {
          pendingPlay = false
          playLoaded(pool, sampleId)
        }
      }
    }

    executor.execute {
      if (released) return@execute
      try {
        val wavFile = ensureCachedWavFile()
        if (released) return@execute
        val id = soundPool.load(wavFile.absolutePath, 1)
        loadedSoundId = id
      } catch (_: Exception) {
        // Audio init failure is non-fatal and must never interrupt reading
      }
    }
  }

  fun playFlipSound(enabled: Boolean) {
    if (!enabled || released) return
    val id = loadedSoundId
    if (isLoaded && id != 0) {
      playLoaded(soundPool, id)
    } else {
      pendingPlay = true
    }
  }

  private fun playLoaded(pool: SoundPool, soundId: Int) {
    val rate = PITCH_VARIATIONS[pitchStep % PITCH_VARIATIONS.size]
    pitchStep++
    runCatching {
      pool.play(soundId, PLAYBACK_VOLUME, PLAYBACK_VOLUME, 1, 0, rate)
    }
  }

  private fun ensureCachedWavFile(): File {
    val file = File(appContext.cacheDir, CACHE_FILE_NAME)
    val expectedBytes = WAV_HEADER_BYTES + ((SAMPLE_RATE_HZ * DURATION_MS) / 1000) * 2
    if (file.exists() && file.length() == expectedBytes.toLong()) {
      return file
    }
    val wavBytes = encodeMonoPcm16Wav(synthesizePaperSwishPcm(), SAMPLE_RATE_HZ)
    val tmpFile = File(appContext.cacheDir, "$CACHE_FILE_NAME.tmp")
    tmpFile.writeBytes(wavBytes)
    if (!tmpFile.renameTo(file)) {
      file.writeBytes(wavBytes)
      tmpFile.delete()
    }
    return file
  }

  fun release() {
    released = true
    pendingPlay = false
    executor.shutdownNow()
    runCatching { soundPool.release() }
  }

  companion object {
    private const val SAMPLE_RATE_HZ = 22050
    private const val DURATION_MS = 210
    private const val WAV_HEADER_BYTES = 44
    private const val PLAYBACK_VOLUME = 0.85f
    private const val CACHE_FILE_NAME = "bookify_page_flip_v2.wav"
    private val PITCH_VARIATIONS = floatArrayOf(1.0f, 0.97f, 1.03f, 0.99f)

    internal fun synthesizePaperSwishPcm(): ShortArray {
      val count = (SAMPLE_RATE_HZ * DURATION_MS) / 1000
      val raw = DoubleArray(count)
      val rng = Random(4207)

      // 2-pole state-variable resonant filter state + pink-noise integrator
      var lp = 0.0
      var bp = 0.0
      var pink = 0.0
      var maxAbs = 1e-6

      for (i in 0 until count) {
        val t = i.toDouble() / count.toDouble()

        // Crisp paper-lift swoosh + softer settle rustle when the page lands (~70% through)
        val attack = if (t < 0.11) sin((t / 0.11) * (PI * 0.5)) else 1.0
        val decay = exp(-2.9 * (t - 0.11).coerceAtLeast(0.0))
        val settleBump = 0.34 * exp(-(((t - 0.70) / 0.12) * ((t - 0.70) / 0.12)))
        val env = (attack * decay + settleBump) * (1.0 - t * t * t)

        // Sweep paper-fiber center frequency from 900 Hz -> 2750 Hz -> 1150 Hz
        val centerHz = 900.0 + 1850.0 * sin(PI * t) * (1.0 - 0.18 * t)
        val f = 2.0 * sin(PI * centerHz / SAMPLE_RATE_HZ)
        val q = 0.62 // organic paper rustle bandwidth

        val white = rng.nextDouble(-1.0, 1.0)
        pink = 0.62 * pink + 0.38 * white
        val hp = pink - lp - q * bp
        bp += f * hp
        lp += f * bp

        // Soft low-end paper body thump on lift & settle
        val liftBody = 0.18 * cos(2.0 * PI * 170.0 * i / SAMPLE_RATE_HZ) * exp(-14.0 * t)
        val sample = (bp * 1.65 + liftBody) * env
        raw[i] = sample
        val mag = abs(sample)
        if (mag > maxAbs) maxAbs = mag
      }

      // Peak-normalize to 84% full-scale so the sound is crisp and clearly audible without clipping
      val gain = 0.84 / maxAbs
      val out = ShortArray(count)
      for (i in 0 until count) {
        val normalized = (raw[i] * gain).coerceIn(-0.95, 0.95)
        out[i] = (normalized * Short.MAX_VALUE).toInt().toShort()
      }
      return out
    }

    internal fun encodeMonoPcm16Wav(samples: ShortArray, sampleRateHz: Int): ByteArray {
      val dataSize = samples.size * 2
      val totalSize = WAV_HEADER_BYTES + dataSize
      val bytes = ByteArray(totalSize)
      val byteRate = sampleRateHz * 2

      fun writeAscii(offset: Int, text: String) {
        for (i in text.indices) {
          bytes[offset + i] = text[i].code.toByte()
        }
      }

      fun writeIntLe(offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        bytes[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        bytes[offset + 3] = ((value ushr 24) and 0xFF).toByte()
      }

      fun writeShortLe(offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
      }

      writeAscii(0, "RIFF")
      writeIntLe(4, 36 + dataSize)
      writeAscii(8, "WAVE")
      writeAscii(12, "fmt ")
      writeIntLe(16, 16) // PCM chunk size
      writeShortLe(20, 1) // PCM format
      writeShortLe(22, 1) // Mono
      writeIntLe(24, sampleRateHz)
      writeIntLe(28, byteRate)
      writeShortLe(32, 2) // Block align (1 ch * 16 bit)
      writeShortLe(34, 16) // Bits per sample
      writeAscii(36, "data")
      writeIntLe(40, dataSize)

      var pos = WAV_HEADER_BYTES
      for (s in samples) {
        val v = s.toInt()
        bytes[pos++] = (v and 0xFF).toByte()
        bytes[pos++] = ((v ushr 8) and 0xFF).toByte()
      }
      return bytes
    }
  }
}
