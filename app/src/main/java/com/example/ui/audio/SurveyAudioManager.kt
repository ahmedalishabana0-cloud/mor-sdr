package com.example.ui.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import java.util.Locale

class SurveyAudioManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var toneGenerator: ToneGenerator? = null

    fun playPointSavedBeep(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 120)
        }
    }

    fun speakFirstLaunchWelcomeIfNeeded(alreadyPlayed: Boolean, onMarkedPlayed: () -> Unit) {
        if (alreadyPlayed) return
        onMarkedPlayed()
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val arEg = Locale("ar", "EG")
                val res = tts?.setLanguage(arEg)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale("ar"))
                }
                tts?.speak(
                    "أهلاً بيك في تطبيق MORESDR للمساحة، نتمنى لك تجربة عملية مميزة.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "moresdr_welcome"
                )
            }
        }
    }

    fun release() {
        runCatching { tts?.stop(); tts?.shutdown() }
        runCatching { toneGenerator?.release() }
    }
}
