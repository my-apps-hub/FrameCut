package com.example.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build

/**
 * Manages native Android MediaPlayer synchronized strictly to KineGraph timeline
 * Play/Pause, scrubbing, frame stepping, loop restart, Mute, and Volume.
 */
class AudioPlaybackController {

    private var mediaPlayer: MediaPlayer? = null
    private var prepared: Boolean = false
    private var loadedUri: String? = null
    private var durationMs: Int = 0
    private var volume: Float = 0.85f
    private var muted: Boolean = false

    fun load(context: Context, uriString: String?, volume: Float, muted: Boolean) {
        this.volume = volume.coerceIn(0f, 1f)
        this.muted = muted
        if (uriString.isNullOrBlank()) {
            release()
            return
        }
        if (uriString == loadedUri && mediaPlayer != null) {
            applyVolume()
            return
        }
        release()
        loadedUri = uriString
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context.applicationContext, Uri.parse(uriString))
                setOnPreparedListener { player ->
                    prepared = true
                    durationMs = player.duration.coerceAtLeast(0)
                    applyVolume()
                }
                setOnErrorListener { _, _, _ ->
                    prepared = false
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            release()
        }
    }

    fun setVolume(volume: Float, muted: Boolean) {
        this.volume = volume.coerceIn(0f, 1f)
        this.muted = muted
        applyVolume()
    }

    private fun applyVolume() {
        val mp = mediaPlayer ?: return
        if (!prepared) return
        val effective = if (muted) 0f else volume
        runCatching { mp.setVolume(effective, effective) }
    }

    fun startFromFrame(frame: Int, fps: Int) {
        val mp = mediaPlayer ?: return
        if (!prepared) return
        val targetMs = frameToMs(frame, fps)
        runCatching {
            if (durationMs > 0 && targetMs >= durationMs) {
                if (mp.isPlaying) mp.pause()
                return
            }
            seekPlayer(mp, targetMs)
            applyVolume()
            if (!mp.isPlaying) mp.start()
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        if (!prepared) return
        runCatching {
            if (mp.isPlaying) mp.pause()
        }
    }

    fun seekToFrame(frame: Int, fps: Int) {
        val mp = mediaPlayer ?: return
        if (!prepared) return
        val targetMs = frameToMs(frame, fps)
        runCatching {
            if (durationMs > 0 && targetMs < durationMs) {
                seekPlayer(mp, targetMs)
            } else if (mp.isPlaying) {
                mp.pause()
            }
        }
    }

    fun syncDuringPlayback(frame: Int, fps: Int, loopedToStart: Boolean) {
        val mp = mediaPlayer ?: return
        if (!prepared) return
        val targetMs = frameToMs(frame, fps)
        runCatching {
            if (durationMs > 0 && targetMs >= durationMs) {
                if (mp.isPlaying) mp.pause()
                return
            }
            if (loopedToStart) {
                seekPlayer(mp, targetMs)
                if (!mp.isPlaying) mp.start()
                return
            }
            if (!mp.isPlaying) {
                seekPlayer(mp, targetMs)
                mp.start()
                return
            }
            val drift = kotlin.math.abs(mp.currentPosition - targetMs)
            if (drift > 140) {
                seekPlayer(mp, targetMs)
            }
        }
    }

    private fun seekPlayer(mp: MediaPlayer, targetMs: Int) {
        val clamped = if (durationMs > 0) targetMs.coerceIn(0, (durationMs - 1).coerceAtLeast(0)) else targetMs.coerceAtLeast(0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mp.seekTo(clamped.toLong(), MediaPlayer.SEEK_CLOSEST)
        } else {
            mp.seekTo(clamped)
        }
    }

    private fun frameToMs(frame: Int, fps: Int): Int {
        val safeFps = fps.coerceAtLeast(1)
        return ((frame.toLong() * 1000L) / safeFps).toInt().coerceAtLeast(0)
    }

    fun release() {
        prepared = false
        loadedUri = null
        durationMs = 0
        val mp = mediaPlayer
        mediaPlayer = null
        runCatching {
            if (mp?.isPlaying == true) mp.stop()
            mp?.release()
        }
    }
}
