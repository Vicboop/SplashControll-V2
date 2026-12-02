package com.splashcontroll.v2.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Lightweight poolside audio cues using Android's built-in ToneGenerator (no audio assets required).
 */
object TimerAudioFeedback {
    @Volatile
    private var toneGenerator: ToneGenerator? = null

    private fun ensureGenerator(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 85) }.getOrNull()
        }
        return toneGenerator
    }

    fun playStartBeep() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 140) }
    }

    fun playLapBeep() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_ACK, 90) }
    }

    fun playCountdownTick() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP, 80) }
    }

    fun playRestCompleteBeep() {
        runCatching { ensureGenerator()?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 220) }
    }
}
