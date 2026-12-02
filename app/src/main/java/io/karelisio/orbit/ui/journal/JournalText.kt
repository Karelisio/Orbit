package io.karelisio.orbit.ui.journal

import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.repo.canEditJournalEntry
import io.karelisio.orbit.logic.eventDisplayColor
import io.karelisio.orbit.logic.parseTimestamp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Notes du journal prêtes à afficher (portage de src/pages/Journal.tsx). Kotlin pur, testé.

/** Note affichée : auteur·ice, sa couleur fixe, date, et si CE téléphone peut la modifier. */
data class JournalNoteUi(
    val entry: OrbitJournalEntry,
    /** « Toi » / « Ton/ta partenaire ». */
    val author: String,
    val authorColorHex: String,
    /** « 2 déc., 14:05 » (heure locale). */
    val date: String,
    /** Seul·e l'auteur·ice modifie ou supprime sa note. */
    val mine: Boolean,
)

private val NOTE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.FRENCH)

/** Date de création en heure locale ; vide si illisible. */
fun journalDateLabel(createdAt: String, zone: ZoneId = ZoneId.systemDefault()): String =
    parseTimestamp(createdAt)?.atZone(zone)?.let(NOTE_DATE::format).orEmpty()

/**
 * [memberId] : la personne de CE téléphone ; [ownerId] / [partnerId] : la
 * titulaire et le partenaire de l'espace (couleurs fixes par personne).
 */
fun journalNoteUi(
    entry: OrbitJournalEntry,
    memberId: String?,
    ownerId: String?,
    partnerId: String?,
    zone: ZoneId = ZoneId.systemDefault()
): JournalNoteUi {
    val mine = canEditJournalEntry(entry, memberId)
    return JournalNoteUi(
        entry = entry,
        author = if (mine) "Toi" else "Ton/ta partenaire",
        authorColorHex = eventDisplayColor(entry.authorId, null, ownerId, partnerId),
        date = journalDateLabel(entry.createdAt, zone),
        mine = mine
    )
}

/** Notes de la plus récente à la plus ancienne (sortEntries de useJournal.ts). */
fun sortJournal(entries: List<OrbitJournalEntry>): List<OrbitJournalEntry> =
    entries.sortedByDescending { parseTimestamp(it.createdAt) ?: Instant.EPOCH }
