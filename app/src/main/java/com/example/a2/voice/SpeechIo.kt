package com.example.a2.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

// Hearing and speaking on the phone. Hearing is Android's SpeechRecognizer, which on this phone is Google's: the sound goes to Google's recogniser (not to this app's
// own code, which makes no connections of its own) and the words come back as text. Speaking is the phone's text-to-speech (Google's voice, normally). Neither needs
// anything beyond the microphone permission, which is asked for once.

/** What the listener tells the page. */
interface SpeechInputListener {
    /** The microphone is open: speak now. */
    fun onListening()

    /** Words heard so far (while the person is still talking). */
    fun onPartial(text: String)

    /** What was said: the recogniser's best guesses, best first. */
    fun onResult(alternatives: List<String>)

    /** It couldn't be heard: [message] says why, in plain words. */
    fun onError(message: String)
}

/** Listens once each time [start] is called. Create and use it on the main thread; [destroy] it when the page goes. */
class SpeechInput(private val context: Context, private val listener: SpeechInputListener) {
    private var recognizer: SpeechRecognizer? = null

    /** Whether this phone has a speech recogniser at all (the Google app provides it). */
    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start() {
        if (!isAvailable()) {
            listener.onError("This phone has no speech recogniser (it comes with the Google app) — you can type instead.")
            return
        }
        val speech = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = listener.onListening()
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(listener::onPartial)
                }
                override fun onResults(results: Bundle?) {
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                    if (heard.isEmpty()) listener.onError(speechErrorMessage(SpeechRecognizer.ERROR_NO_MATCH)) else listener.onResult(heard)
                }
                override fun onError(error: Int) = listener.onError(speechErrorMessage(error))
            })
            recognizer = it
        }
        speech.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            },
        )
    }

    /** Stops listening and uses what was heard so far. */
    fun stop() {
        recognizer?.stopListening()
    }

    /** Stops listening and throws away what was heard. */
    fun cancel() {
        recognizer?.cancel()
    }

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
    }
}

/** What a SpeechRecognizer error means for the person using the page. */
fun speechErrorMessage(error: Int): String = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that — tap the microphone and try again."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mimi needs the microphone to hear you — allow it in the phone's settings, or type instead."
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
        "The speech service couldn't be reached — check the connection, or type instead."
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy — try again in a moment."
    SpeechRecognizer.ERROR_AUDIO -> "The microphone didn't work — try again."
    else -> "I couldn't hear that — try again, or type it."
}

/** Reads answers out loud. Create it on the main thread; the voice is ready a moment later (what is said before that waits for it). [shutdown] when done. */
class Speaker(context: Context) {
    private var engine: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.getDefault()
                ready = true
                waiting?.let { speak(it) }
                waiting = null
            }
        }
    }

    /** Says [text], cutting off anything still being said. */
    fun speak(text: String) {
        if (!ready) {
            waiting = text
            return
        }
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mimi_reply")
    }

    fun stop() {
        waiting = null
        engine?.stop()
    }

    fun shutdown() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
