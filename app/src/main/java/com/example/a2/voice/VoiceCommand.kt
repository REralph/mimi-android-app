package com.example.a2.voice

import com.example.a2.care.Slot
import com.example.a2.care.Supplement
import java.util.Locale

// What the user can ask Mimi by voice (or by typing the same words on the Ask Mimi page): [parseVoiceCommand] turns a sentence into one of these. Plain Kotlin
// with no Android classes, so every phrasing is unit-tested. It is rule-based on purpose: it runs on the phone, instantly and with nothing sent anywhere (the
// words themselves are heard by Google's speech recogniser; this only reads the text that comes back).

/** Today or tomorrow. */
enum class DayRef { TODAY, TOMORROW }

/** Which part of the skin-care routine: the morning, the evening, or both. */
enum class SkinPart { MORNING, EVENING, BOTH }

sealed interface VoiceCommand {
    /** "What's the skin care routine for today / tonight / tomorrow?" */
    data class SkinRoutine(val day: DayRef, val part: SkinPart) : VoiceCommand

    /** "Complete my skin care", "I've done my evening skin care". [part] null = the part of the day it is now. */
    data class SkinDone(val part: SkinPart?) : VoiceCommand

    /** "What vitamins are to be taken?", "What are my morning vitamins?". [slots] empty = the whole day. [onlyLeft] = only what is still to be taken. */
    data class VitaminsList(val slots: Set<Slot>, val onlyLeft: Boolean, val day: DayRef) : VoiceCommand

    /** "Complete morning vitamins", "evening vitamins done". [slots] empty = every part of the day that has begun. */
    data class VitaminsDone(val slots: Set<Slot>) : VoiceCommand

    /** "I took my creatine", "zinc done": one supplement ([spoken] is what was said, for the answer). */
    data class VitaminTaken(val supplements: Set<Supplement>, val spoken: String) : VoiceCommand

    /** "Am I working today?", "What time do I finish tomorrow?" */
    data class Shift(val day: DayRef) : VoiceCommand

    /** "When are my days off?", "How long until my day off?" */
    data object DaysOff : VoiceCommand

    /** "What's on today?", "Any tasks tomorrow?" */
    data class Agenda(val day: DayRef) : VoiceCommand

    /** "Undo", "take that back": the last thing Mimi ticked. */
    data object Undo : VoiceCommand

    /** "What can I say?" */
    data object Help : VoiceCommand

    /** Nothing it knows how to do ([heard] is what it got). */
    data class Unknown(val heard: String) : VoiceCommand
}

private val FILLER = setOf("please", "mimi", "hey", "ok", "okay", "hello", "hi", "my", "the", "a", "an", "me", "can", "could", "you", "just", "now", "also", "and")
private val QUESTION_STARTERS = setOf(
    "what", "whats", "which", "show", "tell", "list", "read", "do", "does", "did", "have", "has", "any", "anything", "how", "is", "are", "am", "should",
    "when", "whens", "where", "whos",
)
private val DONE_VERBS = setOf(
    "complete", "completed", "finish", "finished", "done", "tick", "ticked", "mark", "marked", "took", "taken", "had", "logged", "log", "record", "recorded",
    "check", "checked", "did", "applied", "used", "finishing", "completing",
)
private val VITAMIN_WORDS = setOf("vitamin", "vitamins", "supplement", "supplements", "pills", "tablets")
private val SKIN_WORDS = setOf("skin", "face", "moisturiser", "moisturizer", "serum", "glycolic", "toner", "niacinamide", "skincare")

/** The supplements one can name, by what it sounds like in a sentence: a pattern on the joined words, and what it is. */
private val SUPPLEMENT_NAMES: List<Triple<Regex, String, Set<Supplement>>> = listOf(
    Triple(Regex("""\bcreatine\b|\bmorning shot\b"""), "morning shot", setOf(Supplement.CREATINE)),
    Triple(Regex("""\bzinc\b"""), "zinc", setOf(Supplement.ZINC)),
    Triple(Regex("""\bmagnesium\b|\bb ?6\b"""), "magnesium", setOf(Supplement.MAGNESIUM_B6)),
    Triple(Regex("""\bomega\b|\bfish oil\b"""), "omega 3", setOf(Supplement.OMEGA_3)),
    Triple(Regex("""\bk ?(2|two)\b"""), "vitamin K2", setOf(Supplement.VITAMIN_K2)),
    Triple(Regex("""\bd ?(3|three)\b|\bvitamin d\b"""), "vitamin D", setOf(Supplement.VITAMIN_D3, Supplement.VITAMIN_D3_4000)),
    Triple(Regex("""\borgans?\b|\bbeef\b"""), "beef organs", setOf(Supplement.BEEF_ORGANS)),
    Triple(Regex("""\btheanine\b|\blemon balm\b"""), "L-theanine", setOf(Supplement.L_THEANINE_LEMON_BALM)),
    Triple(Regex("""\bamino\b|\baminos\b"""), "amino acids", setOf(Supplement.AMINO_ACIDS)),
    Triple(Regex("""\bcloves?\b(?! water)"""), "clove", setOf(Supplement.CLOVE)),
    Triple(Regex("""\bgarlic\b"""), "garlic", setOf(Supplement.GARLIC)),
)

/** "tonight's" → "tonights" once the apostrophe is gone: these are said and heard as the plain word. */
private val ALIASES = mapOf("tonights" to "tonight", "mornings" to "morning", "evenings" to "evening", "todays" to "today", "tomorrows" to "tomorrow")

/** Every word of [heard], lower case, with punctuation taken out. */
private fun allWords(heard: String): List<String> =
    heard.lowercase(Locale.ROOT)
        .replace("skin-care", "skin care")
        .replace("'", "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .map { ALIASES[it] ?: it }

/** The words of [heard] without the little filler words ("please", "my", "the"…). */
internal fun voiceWords(heard: String): List<String> = allWords(heard).filter { it !in FILLER }

/** What [heard] asks for. Never throws; a sentence it can't make sense of is [VoiceCommand.Unknown]. */
fun parseVoiceCommand(heard: String): VoiceCommand {
    val words = voiceWords(heard)
    if (words.isEmpty()) return VoiceCommand.Unknown(heard.trim())
    val set = words.toSet()
    val text = words.joinToString(" ")
    // "what can you do" has its "can" and "you" among the filler words, so the undo and help phrases are looked for in the whole sentence.
    val whole = allWords(heard).joinToString(" ")
    fun has(vararg w: String) = w.any { it in set }
    fun says(vararg p: String) = p.any { text.contains(it) }

    val isQuestion = words.first() in QUESTION_STARTERS
    val done = !isQuestion && has(*DONE_VERBS.toTypedArray())
    val day = if (has("tomorrow", "tomorrows")) DayRef.TOMORROW else DayRef.TODAY
    // "my morning shot" names a supplement, it is not a time of day: that one "morning" is not counted when the parts of the day are looked for.
    val morningWords = words.count { it == "morning" } - (if (text.contains("morning shot")) 1 else 0)
    val slots = buildSet {
        if (morningWords > 0 || has("breakfast")) add(Slot.MORNING)
        if (has("midday", "lunch", "noon", "afternoon")) add(Slot.MIDDAY)
        if (has("evening", "dinner", "supper", "tonight", "night")) add(Slot.EVENING)
        if (has("training", "workout", "gym", "exercise")) add(Slot.TRAINING)
    }

    // ---- undo and help ----
    fun saysWhole(vararg p: String) = p.any { whole.contains(it) }
    if (saysWhole("undo", "take that back", "cancel that", "revert", "oops", "untick", "un tick", "that was wrong", "that was a mistake")) return VoiceCommand.Undo
    if (has("help") || saysWhole("what can you do", "what can i say", "what can i ask", "what do you do", "commands", "what can mimi")) return VoiceCommand.Help

    // ---- skin care (it wins over vitamins: "vitamin C" is a skin product) ----
    val skin = has(*SKIN_WORDS.toTypedArray()) || says("vitamin c")
    if (skin) {
        val part = when {
            has("morning", "breakfast") && has("evening", "tonight", "night") -> SkinPart.BOTH
            has("morning", "breakfast") -> SkinPart.MORNING
            has("evening", "tonight", "night", "dinner") -> SkinPart.EVENING
            else -> null
        }
        return if (done) VoiceCommand.SkinDone(part) else VoiceCommand.SkinRoutine(day, part ?: SkinPart.BOTH)
    }

    // ---- vitamins ----
    val named = SUPPLEMENT_NAMES.firstOrNull { (pattern, _, _) -> pattern.containsMatchIn(text) }
    if (has(*VITAMIN_WORDS.toTypedArray()) || named != null || says("what do i take", "what should i take", "what am i taking", "what to take", "left to take", "still to take", "need to take")) {
        if (done && named != null && slots.isEmpty()) return VoiceCommand.VitaminTaken(named.third, named.second)
        if (done) return VoiceCommand.VitaminsDone(slots)
        val onlyLeft = has("left", "remaining", "still", "yet", "outstanding", "missed") || says("to take", "to be taken", "need to", "have to", "not taken", "not yet")
        return VoiceCommand.VitaminsList(slots, onlyLeft, day)
    }

    // ---- days off, then work, then what's on ----
    if ((has("off") && has("day", "days", "weekend", "free")) || has("countdown") || (says("how long") && has("off", "free")) || says("when am i off", "when am i free")) {
        return VoiceCommand.DaysOff
    }
    if (has("shift", "shifts", "rota", "roster", "work", "working", "finish", "start") && !has("task", "tasks", "event", "events")) {
        return VoiceCommand.Shift(day)
    }
    if (has("task", "tasks", "event", "events", "agenda", "todo", "reminder", "reminders", "upcoming", "appointment", "appointments", "due", "schedule", "planned", "plan") ||
        says("to do", "whats on", "what is on", "on today", "on tomorrow", "what do i have", "what have i got")
    ) {
        return VoiceCommand.Agenda(day)
    }
    return VoiceCommand.Unknown(heard.trim())
}

/** Whether the app was opened to talk to Mimi: by the Ask Mimi icon (the launcher alias) or by its shortcut's action. */
fun isAskMimiLaunch(action: String?, componentClassName: String?): Boolean =
    action == ACTION_ASK_MIMI || (componentClassName?.endsWith(ASK_MIMI_ALIAS_SUFFIX) == true)

/** The action of the "Ask Mimi" app shortcut (long-press the icon). */
const val ACTION_ASK_MIMI = "com.example.a2.action.ASK_MIMI"

/** The end of the class name of the "Ask Mimi" launcher icon (an alias of the main activity). */
const val ASK_MIMI_ALIAS_SUFFIX = "AskMimiAlias"
