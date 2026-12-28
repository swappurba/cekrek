package com.photobooth.photobooth.util

import android.media.AudioManager
import android.media.MediaActionSound
import android.media.ToneGenerator

/**
 * Provides lightweight audio feedback for kiosk countdown ticks and shutter capture
 * without requiring external audio files.
 */
class BoothSoundPlayer {

    private var toneGenerator: ToneGenerator? = null
    private var shutterSound: MediaActionSound? = null

    private fun ensureInitialized() {
        if (toneGenerator == null) {
            toneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_MUSIC, 85)
            }.getOrNull()
        }
        if (shutterSound == null) {
            shutterSound = runCatching {
                MediaActionSound().apply {
                    load(MediaActionSound.SHUTTER_CLICK)
                }
            }.getOrNull()
        }
    }

    fun playCountdownTick(isFinalSecond: Boolean) {
        runCatching {
            ensureInitialized()
            val tone = if (isFinalSecond) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP
            val durationMs = if (isFinalSecond) 180 else 110
            toneGenerator?.startTone(tone, durationMs)
        }
    }

    fun playShutter() {
        runCatching {
            ensureInitialized()
            shutterSound?.play(MediaActionSound.SHUTTER_CLICK)
        }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching { shutterSound?.release() }
        shutterSound = null
    }
}
