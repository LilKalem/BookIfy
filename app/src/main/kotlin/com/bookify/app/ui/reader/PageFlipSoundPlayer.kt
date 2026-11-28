package com.bookify.app.ui.reader

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 100% offline procedural paper-flip sound synthesizer (zero external audio files or third-party
 * libraries). Generates a short (~190ms) soft paper-rustle PCM waveform using a sweeping resonant
 * band-pass filter over pink-tinted noise, played asynchronously on a dedicated single-thread
 * audio executor so UI frames are never blocked.
 */
class PageFlipSoundPlayer(context: Context) {
  private val audioManager: AudioManager? =
    context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val executor: ExecutorService = Executors.newSingleThreadExecutor()

  @Volatile private var released = false
  private val pcmSample: ShortArray by lazy { synthesizePaperSwishPcm() }

  fun playFlipSound(enabled: Boolean) {
    if (!enabled || released) return
    val ringer = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
    if (ringer != AudioManager.RINGER_MODE_NORMAL) return

    executor.execute {
      if (released) return@execute
      playPcmOnce(pcmSample)
    }
  }

  fun release() {
    released = true
    executor.shutdownNow()
  }

  private fun playPcmOnce(samples: ShortArray) {
    val byteSize = samples.size * 2
    val minBuffer =
      AudioTrack.getMinBufferSize(
        SAMPLE_RATE_HZ,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    val bufferSize = maxOf(byteSize, minBuffer.coerceAtLeast(byteSize))
    var track: AudioTrack? = null
    try {
      track =
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build(),
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(SAMPLE_RATE_HZ)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build(),
          )
          .setBufferSizeInBytes(bufferSize)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()

      if (track.state != AudioTrack.STATE_INITIALIZED) return
      track.setVolume(0.28f)
      val written = track.write(samples, 0, samples.size)
      if (written <= 0) return
      track.play()
      Thread.sleep(DURATION_MS.toLong() + 30L)
    } catch (_: InterruptedException) {
      Thread.currentThread().interrupt()
    } catch (_: Exception) {
      // Audio playback failure is non-fatal and must never crash reading flow
    } finally {
      runCatching {
        track?.stop()
        track?.release()
      }
    }
  }

  companion object {
    private const val SAMPLE_RATE_HZ = 22050
    private const val DURATION_MS = 190

    internal fun synthesizePaperSwishPcm(): ShortArray {
      val count = (SAMPLE_RATE_HZ * DURATION_MS) / 1000
      val out = ShortArray(count)
      val rng = Random(4207)

      // 2-pole state-variable resonant filter state + pink-noise integrator
      var lp = 0.0
      var bp = 0.0
      var pink = 0.0

      for (i in 0 until count) {
        val t = i.toDouble() / count.toDouble()

        // Smooth paper lift-and-settle amplitude envelope
        val attack = if (t < 0.14) sin((t / 0.14) * (PI * 0.5)) else 1.0
        val decay = exp(-3.4 * (t - 0.14).coerceAtLeast(0.0))
        // Subtle second puff when page lands (~72% through)
        val settleBump = 0.24 * exp(-(((t - 0.72) / 0.11) * ((t - 0.72) / 0.11)))
        val env = (attack * decay + settleBump) * (1.0 - t * t * t)

        // Sweep paper-fiber center frequency from 950 Hz -> 2350 Hz -> 1100 Hz
        val centerHz = 950.0 + 1400.0 * sin(PI * t) * (1.0 - 0.2 * t)
        val f = 2.0 * sin(PI * centerHz / SAMPLE_RATE_HZ)
        val q = 0.58 // broad organic paper rustle

        val white = rng.nextDouble(-1.0, 1.0)
        pink = 0.65 * pink + 0.35 * white
        val hp = pink - lp - q * bp
        bp += f * hp
        lp += f * bp

        // Soft paper body low-end warmth
        val body = 0.12 * cos(2.0 * PI * 140.0 * i / SAMPLE_RATE_HZ) * exp(-12.0 * t)
        val sample = ((bp * 1.45 + body) * env).coerceIn(-0.95, 0.95)
        out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
      }
      return out
    }
  }
}
