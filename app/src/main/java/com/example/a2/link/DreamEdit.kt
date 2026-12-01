package com.example.a2.link

import com.example.a2.data.Dream

/** What the phone does with a dream the desktop wants to save. */
sealed interface DreamEditDecision {
    /** Safe to save: the dream as it should be written ([title] and [description] already trimmed). */
    data class Accept(val dream: Dream) : DreamEditDecision

    /** Not saved; [message] says why, in words for the desktop user. */
    data class Refuse(val message: String) : DreamEditDecision
}

/**
 * The phone is the source of truth, so it — not the desktop — decides whether a desktop edit goes
 * in. [current] is the phone's copy right now (null if it was deleted). An edit is only accepted
 * when the desktop was looking at exactly that copy ([LinkDreamEdit.baseTitle] and
 * [LinkDreamEdit.baseDescription] match), so a desktop that is out of date can never silently
 * overwrite something changed on the phone since. Pure function — no database here.
 */
fun decideDreamEdit(current: Dream?, edit: LinkDreamEdit): DreamEditDecision {
    if (current == null) return DreamEditDecision.Refuse("That dream is no longer on the phone.")
    if (current.title != edit.baseTitle || current.description != edit.baseDescription) {
        return DreamEditDecision.Refuse("This dream was changed on the phone since the desktop last synced. Sync, then try again — your text is still in the editor.")
    }
    val title = edit.title.trim()
    val description = edit.description.trim()
    if (description.isEmpty()) return DreamEditDecision.Refuse("A dream needs a description before it can be saved.")
    return DreamEditDecision.Accept(current.copy(title = title, description = description))
}
