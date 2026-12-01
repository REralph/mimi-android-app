package com.example.a2.ui.dreams

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.Dream
import com.example.a2.data.DreamStatus
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader
import com.example.a2.ui.theme.GlassSurface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Page 2.2 — Record Dream. A real navigable screen (not a popup dialog) specifically so the
 * keyboard can be handled for the whole screen at once. On current Android (apps targeting 35+) the
 * system no longer shrinks the window for the keyboard — the keyboard just covers the bottom of it —
 * so the [Scaffold] applies [imePadding] itself: the whole screen, Save Dream [bottomBar] included,
 * sits on top of the keyboard and the scrolling description area is only what is really visible. On
 * top of that, [descriptionInView] scrolls the page as you type so the newest line stays in view.
 * [dreamId] 0 means "new dream" (same id=0 convention as every other entity here); non-zero edits
 * that existing [Dream] in place.
 *
 * A brand-new dream ([dreamId] 0) is autosaved as [DreamStatus.DRAFT] while typing — [baseDream]
 * tracks whichever row is actually backing the screen right now (null until the first non-blank
 * keystroke, then the same draft row reused/updated on every later autosave tick, never a new one
 * inserted). Editing an existing dream shares this same field but skips the autosave effect
 * entirely, so leaving mid-edit without pressing Save Dream simply discards the in-progress edit
 * and leaves the original saved row untouched — the draft protection is specifically for "don't
 * lose a dream I haven't saved even once yet", not a general undo-my-edits safety net.
 *
 * Copy / Paste (next to Save Dream) support fixing speech-to-text mistakes with an outside AI: Copy
 * puts the dream on the clipboard as labelled "Title: …" and "Description: …" text, Paste brings the corrected text back into the
 * editor for review — see DreamClipboardLogic.kt for exactly what each does. Neither ever saves: the
 * existing rules are untouched (an existing dream stays as it was until Save Dream; a new dream's
 * draft is the same single autosaved row), and a Paste that replaces text can be undone from the
 * snackbar it shows.
 */
@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun RecordDreamScreen(
    dreamId: Long,
    defaultDateEpochDay: Long,
    viewModel: DreamViewModel = viewModel(),
    onBack: () -> Unit,
) {
    val isNew = dreamId == 0L
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var baseDream by remember { mutableStateOf<Dream?>(null) }
    // TextFieldValue (not plain String) so Paste can honour the real cursor / selection.
    var titleField by remember { mutableStateOf(TextFieldValue("")) }
    var descriptionField by remember { mutableStateOf(TextFieldValue("")) }
    var focusedField by remember { mutableStateOf(DreamField.DESCRIPTION) }
    var pendingPaste by remember { mutableStateOf<DreamPastePlan?>(null) }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(defaultDateEpochDay)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var seeded by remember { mutableStateOf(false) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }

    // One-shot initial seed — an existing dream being edited, or a saved-so-far draft for a new
    // one. Runs once (LaunchedEffect(Unit)), so a later Room emission elsewhere can't clobber what
    // the user has since typed here.
    LaunchedEffect(Unit) {
        val initial = if (!isNew) viewModel.dreamById(dreamId).first() else viewModel.loadDraft()
        if (initial != null) {
            baseDream = initial
            titleField = TextFieldValue(initial.title, TextRange(initial.title.length))
            descriptionField = TextFieldValue(initial.description, TextRange(initial.description.length))
            date = LocalDate.ofEpochDay(initial.dateEpochDay)
        }
        seeded = true
    }

    // Continuous debounced autosave for a brand-new dream — the draft is kept current as the user
    // types, so "leaving the page saves a draft" doesn't depend on catching an exact teardown
    // moment (this ViewModel's coroutine scope is cancelled the instant the screen is popped);
    // whatever was typed a moment ago is already safely on disk by the time that happens. Only the
    // TEXT feeds this (not the cursor), so moving the cursor never triggers a save.
    if (isNew) {
        LaunchedEffect(seeded) {
            if (!seeded) return@LaunchedEffect
            snapshotFlow { Triple(titleField.text, descriptionField.text, date) }
                .debounce(400)
                .collectLatest { (t, d, dt) -> baseDream = viewModel.saveDraft(baseDream, t, d, dt.toEpochDay()) }
        }
    }

    // Keeps the newest line of the description in view while typing. The page scrolls as a whole, and
    // the keyboard covers its bottom part (see the screen's note on imePadding). The description field
    // grows with its text, so when you are typing at the end of it — dictating or typing a dream out —
    // its bottom edge IS the newest line: each time the text or the field's height changes, this asks
    // the page to scroll just far enough to show that bottom edge with a little room under it, so the
    // page scrolls up as you type instead of the text vanishing behind the keyboard. (Typing in the
    // middle of the text is left to the text field's own keep-the-cursor-visible behaviour.)
    val descriptionInView = remember { BringIntoViewRequester() }
    var descriptionHeight by remember { mutableIntStateOf(0) }
    var descriptionFocused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    LaunchedEffect(descriptionField.text, descriptionHeight, descriptionFocused) {
        if (!descriptionFocused || descriptionHeight == 0) return@LaunchedEffect
        if (descriptionField.selection.end < descriptionField.text.length) return@LaunchedEffect
        val roomBelow = with(density) { 24.dp.toPx() }
        descriptionInView.bringIntoView(Rect(0f, descriptionHeight - 1f, 1f, descriptionHeight + roomBelow))
    }

    fun handleSave() {
        viewModel.save(
            (baseDream ?: Dream(dateEpochDay = date.toEpochDay())).copy(
                dateEpochDay = date.toEpochDay(),
                title = titleField.text.trim(),
                description = descriptionField.text.trim(),
                status = DreamStatus.SAVED,
            ),
        )
        onBack()
    }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun currentEditor() = DreamEditorState(titleField, descriptionField)

    fun showEditor(state: DreamEditorState) {
        titleField = state.title
        descriptionField = state.description
    }

    /** Puts [state] in the editor; if it replaced text, offers Undo so nothing is lost by accident. */
    fun applyPaste(state: DreamEditorState, replacedText: Boolean) {
        val before = currentEditor()
        showEditor(state)
        if (replacedText) {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "Pasted — your previous text was replaced",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) showEditor(before)
            }
        } else {
            toast("Pasted — review it, then press Save Dream")
        }
    }

    fun copyDream() {
        val text = formatDreamForClipboard(titleField.text, descriptionField.text)
        when {
            text.isEmpty() -> toast("Nothing to copy yet")
            writeClipboard(context, "Dream", text) -> toast("Dream copied")
            else -> toast("Couldn't copy to the clipboard")
        }
    }

    fun pasteDream() {
        val clip = when (val read = readClipboard(context)) {
            is ClipboardRead.Text -> read.value
            ClipboardRead.Empty -> null
            ClipboardRead.Unsupported -> {
                toast("The clipboard doesn't contain text")
                return
            }
        }
        when (val plan = planDreamPaste(clip, currentEditor(), focusedField)) {
            DreamPastePlan.Empty -> toast("The clipboard is empty — copy the corrected dream first")
            DreamPastePlan.Unchanged -> toast("That text is already in the editor")
            is DreamPastePlan.Apply -> applyPaste(plan.result, plan.replacedText)
            is DreamPastePlan.ConfirmReplace, is DreamPastePlan.ChooseMode -> pendingPaste = plan
        }
    }

    Scaffold(
        // Lifts the whole screen — Save Dream bar included — to sit on top of the keyboard, so the
        // scrolling area is only the part you can actually see.
        modifier = Modifier.imePadding(),
        topBar = {
            GlassPageHeader(title = if (isNew) "Record Dream" else "Edit Dream", onBack = onBack)
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            GlassSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Compact text buttons so all three fit side by side even on a narrow phone;
                    // Save Dream takes whatever width is left and stays the prominent one.
                    OutlinedButton(onClick = { copyDream() }, contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Text("Copy", maxLines = 1)
                    }
                    OutlinedButton(onClick = { pasteDream() }, contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Text("Paste", maxLines = 1)
                    }
                    Button(onClick = { handleSave() }, modifier = Modifier.weight(1f)) {
                        Text("Save Dream", maxLines = 1)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            DevId("2.2", "Record Dream")

            Text("Date", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
            TextButton(onClick = { showDatePicker = true }, modifier = Modifier.padding(0.dp)) {
                Text(date.format(dateFmt))
            }

            TextField(
                value = titleField,
                onValueChange = { titleField = it },
                label = { Text("Dream title (optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .onFocusChanged { if (it.isFocused) focusedField = DreamField.TITLE },
            )
            TextField(
                value = descriptionField,
                onValueChange = { descriptionField = it },
                label = { Text("Dream description") },
                minLines = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .onSizeChanged { descriptionHeight = it.height }
                    .bringIntoViewRequester(descriptionInView)
                    .onFocusChanged {
                        descriptionFocused = it.isFocused
                        if (it.isFocused) focusedField = DreamField.DESCRIPTION
                    },
            )
        }
    }

    when (val plan = pendingPaste) {
        is DreamPastePlan.ConfirmReplace -> AlertDialog(
            onDismissRequest = { pendingPaste = null },
            title = { Text("Replace this dream's text?") },
            text = { Text("The clipboard has a title and description. Pasting will replace what's in the editor now. You can undo it straight afterwards, and nothing is saved until you press Save Dream.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingPaste = null
                    applyPaste(plan.result, replacedText = true)
                }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { pendingPaste = null }) { Text("Cancel") } },
        )
        is DreamPastePlan.ChooseMode -> AlertDialog(
            onDismissRequest = { pendingPaste = null },
            title = { Text("Paste into the ${if (plan.field == DreamField.TITLE) "title" else "description"}") },
            text = { Text("It already has text. Replace all of it with the clipboard text, or insert the clipboard text at the cursor? Nothing is saved until you press Save Dream.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingPaste = null
                    applyPaste(plan.replaceAll, replacedText = true)
                }) { Text("Replace all") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingPaste = null }) { Text("Cancel") }
                    TextButton(onClick = {
                        pendingPaste = null
                        applyPaste(plan.insertAtCursor, replacedText = false)
                    }) { Text("Insert at cursor") }
                }
            },
        )
        else -> Unit
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
