package com.mineradio.mobile.audio

import android.content.Context
import android.media.audiofx.Visualizer
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.mineradio.mobile.model.AudioFeatures
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class AudioAnalyzer(
    context: Context,
    private val onFeatures: (AudioFeatures) -> Unit,
    private val onPlaybackChanged: (Boolean) -> Unit,
    private val onTrackEnded: () -> Unit = {},
    private val onSpectrum: ((FloatArray) -> Unit)? = null
) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private var visualizer: Visualizer? = null
    private var prevBass = 0f
    private var magBuffer = FloatArray(0)
    private val spectrum64 = FloatArray(64)

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                onPlaybackChanged(isPlaying)
                if (isPlaying) {
                    attachVisualizerIfPermitted()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onTrackEnded()
                }
            }

            @OptIn(UnstableApi::class)
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0) {
                    attachVisualizerIfPermitted()
                }
            }
        })
    }

    fun playUrl(url: String) {
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    @OptIn(UnstableApi::class)
    fun attachVisualizerIfPermitted() {
        val sessionId = player.audioSessionId
        if (sessionId <= 0) return
        if (visualizer != null) {
            runCatching { visualizer?.enabled = true }
            return
        }
        runCatching {
            val v = Visualizer(sessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(512)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft == null || fft.size < 8) return
                            processFft(fft)
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true
                )
                enabled = true
            }
            visualizer = v
        }
    }

    private fun processFft(fft: ByteArray) {
        val bins = fft.size / 2
        if (magBuffer.size != bins) magBuffer = FloatArray(bins)
        val mag = magBuffer
        for (i in 1 until bins) {
            val re = fft[i * 2].toFloat()
            val im = fft[i * 2 + 1].toFloat()
            mag[i] = hypot(re, im) / 128f
        }

        val bassEnd = max(2, bins / 12)
        val midEnd = max(bassEnd + 1, bins / 3)
        val trebleEnd = min(bins, (bins * 4) / 5)

        val bass = averageRange(mag, 1, bassEnd) * 1.45f
        val mid = averageRange(mag, bassEnd, midEnd) * 1.75f
        val treble = averageRange(mag, midEnd, trebleEnd) * 2.15f
        val energy = (bass * 0.45f + mid * 0.35f + treble * 0.20f).coerceIn(0f, 1.4f)
        val beat = ((bass - prevBass) * 3.8f).coerceIn(0f, 1f)
        prevBass = prevBass * 0.78f + bass * 0.22f

        onFeatures(
            AudioFeatures(
                bass = bass.coerceIn(0f, 1.3f),
                mid = mid.coerceIn(0f, 1.3f),
                treble = treble.coerceIn(0f, 1.3f),
                beat = beat,
                energy = energy
            )
        )

        onSpectrum?.let { cb ->
            val maxBin = max(1, bins - 1)
            for (i in 0 until 64) {
                val src = (i * maxBin) / 64 + 1
                spectrum64[i] = mag[src.coerceIn(1, maxBin)].coerceIn(0f, 1f)
            }
            cb(spectrum64)
        }
    }

    private fun averageRange(arr: FloatArray, start: Int, end: Int): Float {
        if (end <= start) return 0f
        var sum = 0f
        for (i in start until end) sum += arr[i]
        return sum / (end - start)
    }

    fun release() {
        runCatching { visualizer?.release() }
        visualizer = null
        player.release()
    }
}
