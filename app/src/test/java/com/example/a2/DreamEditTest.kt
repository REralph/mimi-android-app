package com.example.a2

import com.example.a2.data.Dream
import com.example.a2.data.DreamStatus
import com.example.a2.link.DreamEditDecision
import com.example.a2.link.LinkDreamEdit
import com.example.a2.link.decideDreamEdit
import com.example.a2.link.linkDream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's say-so over a dream the desktop wants to save. */
class DreamEditTest {
    private val onPhone = Dream(id = 7, dateEpochDay = 20_000, title = "Flying", description = "I was over a lake.", status = DreamStatus.SAVED)

    private fun edit(
        base: Dream = onPhone,
        title: String = "Flying over a lake",
        description: String = "I was gliding over a lake.",
    ) = LinkDreamEdit(base.id, base.title, base.description, title, description)

    @Test fun anEditMadeFromWhatThePhoneHasIsAccepted() {
        val decision = decideDreamEdit(onPhone, edit()) as DreamEditDecision.Accept
        assertEquals("Flying over a lake", decision.dream.title)
        assertEquals("I was gliding over a lake.", decision.dream.description)
        // Everything else about the dream is the phone's, untouched.
        assertEquals(onPhone.id, decision.dream.id)
        assertEquals(onPhone.dateEpochDay, decision.dream.dateEpochDay)
        assertEquals(onPhone.recordedTime, decision.dream.recordedTime)
    }

    @Test fun theTextIsTrimmedLikeTheSaveButtonOnThePhoneDoes() {
        val decision = decideDreamEdit(onPhone, edit(title = "  Spaced  ", description = "\n Body \n")) as DreamEditDecision.Accept
        assertEquals("Spaced", decision.dream.title)
        assertEquals("Body", decision.dream.description)
    }

    @Test fun aDraftOnThePhoneCanBeCompletedFromTheDesktop() {
        val draft = onPhone.copy(status = DreamStatus.DRAFT)
        assertTrue(decideDreamEdit(draft, edit(base = draft)) is DreamEditDecision.Accept)
    }

    @Test fun aDesktopThatIsOutOfDateCannotOverwriteWhatChangedOnThePhone() {
        val changedOnPhone = onPhone.copy(description = "I was over a lake. And then the sea.")
        val refused = decideDreamEdit(changedOnPhone, edit()) as DreamEditDecision.Refuse
        assertTrue(refused.message, refused.message.contains("changed on the phone"))

        val retitled = onPhone.copy(title = "Falling")
        assertTrue(decideDreamEdit(retitled, edit()) is DreamEditDecision.Refuse)
    }

    @Test fun aDreamDeletedOnThePhoneCannotBeSaved() {
        val refused = decideDreamEdit(null, edit()) as DreamEditDecision.Refuse
        assertTrue(refused.message.contains("no longer"))
    }

    @Test fun aDreamWithoutADescriptionIsRefused() {
        assertTrue(decideDreamEdit(onPhone, edit(description = "   ")) is DreamEditDecision.Refuse)
    }

    @Test fun theReplyCarriesThePhonesOwnSavedCopy() {
        val saved = (decideDreamEdit(onPhone, edit()) as DreamEditDecision.Accept).dream.copy(status = DreamStatus.SAVED)
        val sent = linkDream(saved)
        assertEquals(7L, sent.id)
        assertEquals("Flying over a lake", sent.title)
        assertEquals("SAVED", sent.status)
    }
}
