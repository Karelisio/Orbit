package io.karelisio.orbit.ui

import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.logic.OWNER_EVENT_COLOR
import io.karelisio.orbit.logic.PARTNER_EVENT_COLOR
import io.karelisio.orbit.ui.journal.journalDateLabel
import io.karelisio.orbit.ui.journal.journalNoteUi
import io.karelisio.orbit.ui.journal.sortJournal
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalTextTest {
    private fun entry(id: String, author: String?, createdAt: String) =
        OrbitJournalEntry(id = id, authorId = author, content = "note $id", createdAt = createdAt, updatedAt = createdAt)

    private val paris = ZoneId.of("Europe/Paris")

    @Test
    fun ownNoteIsEditableWithItsAuthorColor() {
        val mine = journalNoteUi(entry("a", "owner", "2026-12-02T13:05:00.000Z"), "owner", "owner", "partner", paris)
        assertTrue(mine.mine)
        assertEquals("Toi", mine.author)
        assertEquals(OWNER_EVENT_COLOR, mine.authorColorHex)
        assertEquals("2 déc., 14:05", mine.date)

        val theirs = journalNoteUi(entry("b", "partner", "2026-12-02T13:05:00.000Z"), "owner", "owner", "partner", paris)
        assertFalse(theirs.mine)
        assertEquals("Ton/ta partenaire", theirs.author)
        assertEquals(PARTNER_EVENT_COLOR, theirs.authorColorHex)
    }

    @Test
    fun dateLabelIsLocalAndEmptyWhenUnreadable() {
        assertEquals("1 janv., 00:30", journalDateLabel("2025-12-31T23:30:00.000Z", paris))
        assertEquals("", journalDateLabel("n’importe quoi", paris))
    }

    @Test
    fun newestNoteFirst() {
        val sorted = sortJournal(
            listOf(
                entry("old", "a", "2026-11-01T10:00:00.000Z"),
                entry("new", "a", "2026-12-02T10:00:00+01:00"),
                entry("mid", "a", "2026-12-02T08:00:00.000Z"),
            )
        )
        assertEquals(listOf("new", "mid", "old"), sorted.map { it.id })
    }
}
