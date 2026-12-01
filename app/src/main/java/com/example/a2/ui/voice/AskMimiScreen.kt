package com.example.a2.ui.voice

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.care.CareRepository
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader
import com.example.a2.ui.theme.refId
import com.example.a2.voice.AppAssistantSource
import com.example.a2.voice.Speaker
import com.example.a2.voice.SpeechInput
import com.example.a2.voice.SpeechInputListener
import com.example.a2.voice.VoiceAssistant
import com.example.a2.voice.VoiceCommand
import com.example.a2.voice.VoiceReply
import com.example.a2.voice.parseVoiceCommand
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val PREFS = "ask_mimi"
private const val KEY_SPEAK = "speak_answers"

/** Holds the Ask Mimi page's state and runs what is asked, one thing at a time. */
class AskMimiViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val assistant = VoiceAssistant(CareRepository.getInstance(application), AppAssistantSource(application))
    private val oneAtATime = Mutex()

    private val _ui = MutableStateFlow(AskMimiUi(speakOn = prefs.getBoolean(KEY_SPEAK, true)))
    val ui: StateFlow<AskMimiUi> = _ui.asStateFlow()

    private val _speech = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** What to read aloud next. */
    val speech: SharedFlow<String> = _speech.asSharedFlow()

    fun listening(on: Boolean) = _ui.update { it.copy(listening = on, partial = if (on) it.partial else "", status = if (on) null else it.status) }

    fun partial(text: String) = _ui.update { it.copy(partial = text) }

    /** Shows [message] (the microphone or the speech service had a problem) and stops listening. */
    fun showStatus(message: String) = _ui.update { it.copy(listening = false, partial = "", status = message) }

    /** What the recogniser heard, best guess first: the first of them that Mimi understands is used, else the best guess (which it then says it didn't understand). */
    fun askHeard(alternatives: List<String>) {
        val sentence = alternatives.firstOrNull { parseVoiceCommand(it) !is VoiceCommand.Unknown } ?: alternatives.firstOrNull().orEmpty()
        ask(sentence)
    }

    /** Asks [sentence] — said, typed or from a suggestion. */
    fun ask(sentence: String) {
        viewModelScope.launch {
            oneAtATime.withLock {
                val reply = assistant.ask(sentence)
                show(sentence, reply)
            }
        }
    }

    /** Takes back what was last ticked. */
    fun undo() {
        viewModelScope.launch {
            oneAtATime.withLock { show("Undo", assistant.run(VoiceCommand.Undo)) }
        }
    }

    fun toggleSpeak() {
        val on = !_ui.value.speakOn
        prefs.edit().putBoolean(KEY_SPEAK, on).apply()
        _ui.update { it.copy(speakOn = on) }
        if (!on) viewModelScope.launch { _speech.emit("") }
    }

    private suspend fun show(sentence: String, reply: VoiceReply) {
        _ui.update { it.copy(listening = false, partial = "", heard = sentence, status = null, reply = AskReplyUi(reply.headline, reply.lines, reply.undoable)) }
        if (_ui.value.speakOn) _speech.emit(reply.spoken)
    }
}

/**
 * The Ask Mimi page (DevId 0.32): talk to Mimi — "skin care today", "complete morning vitamins", "what vitamins are left?", "am I working today?" — or type it.
 * [listen] opens the microphone as the page opens (the Ask Mimi icon, and "Hey Google, open Ask Mimi", come here this way); [onListenHandled] says it was done.
 */
@Composable
fun AskMimiScreen(listen: Boolean, onListenHandled: () -> Unit, onBack: () -> Unit, viewModel: AskMimiViewModel = viewModel()) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsState()
    val speaker = remember { Speaker(context) }
    val input = remember {
        SpeechInput(
            context,
            object : SpeechInputListener {
                override fun onListening() = viewModel.listening(true)
                override fun onPartial(text: String) = viewModel.partial(text)
                override fun onResult(alternatives: List<String>) = viewModel.askHeard(alternatives)
                override fun onError(message: String) = viewModel.showStatus(message)
            },
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            input.destroy()
            speaker.shutdown()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.speech.collect { text -> if (text.isEmpty()) speaker.stop() else speaker.speak(text) }
    }

    fun startListening() {
        speaker.stop()
        input.start()
    }

    val askForMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else viewModel.showStatus("Mimi needs the microphone to hear you — you can allow it when asked, or type instead.")
    }

    fun mic() {
        if (ui.listening) {
            input.stop()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(listen) {
        if (listen) {
            onListenHandled()
            mic()
        }
    }
    // Leaving the page (or the app) closes the microphone and stops any speech.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        input.cancel()
        speaker.stop()
        viewModel.listening(false)
    }

    Scaffold(topBar = { GlassPageHeader(title = "🎙  Ask Mimi", onBack = onBack, backRef = "0.32.0") }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            DevId("0.32", "Ask Mimi", modifier = Modifier.padding(start = 16.dp))
            AskMimiContent(
                ui = ui,
                onMic = ::mic,
                onAsk = viewModel::ask,
                onUndo = viewModel::undo,
                onToggleSpeak = viewModel::toggleSpeak,
                ref = { id -> Modifier.refId(id) },
            )
        }
    }
}
