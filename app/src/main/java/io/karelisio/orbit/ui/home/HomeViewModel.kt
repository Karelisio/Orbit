package io.karelisio.orbit.ui.home

import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.timing
import io.karelisio.orbit.data.prefs.HomeSection
import io.karelisio.orbit.logic.CycleStatus
import io.karelisio.orbit.logic.HOME_TASK_COUNT
import io.karelisio.orbit.logic.WennSummary
import io.karelisio.orbit.logic.countdownLabel
import io.karelisio.orbit.logic.eventDisplayColor
import io.karelisio.orbit.logic.formatTogetherDuration
import io.karelisio.orbit.logic.statusFromSummary
import io.karelisio.orbit.logic.togetherDuration
import io.karelisio.orbit.logic.upcomingOccurrences
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.tasks.TaskRowUi
import io.karelisio.orbit.ui.tasks.TaskSettler
import io.karelisio.orbit.ui.tasks.pendingTaskRows
import io.karelisio.orbit.ui.journal.JournalNoteUi
import io.karelisio.orbit.ui.journal.journalNoteUi
import io.karelisio.orbit.ui.journal.sortJournal
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Prochain événement affiché sur l'accueil. */
data class UpcomingEventUi(val key: String, val title: String, val colorHex: String, val countdown: String)

/** Compteur « Ensemble depuis » (null sans date de départ). */
data class TogetherUi(val duration: String, val totalDays: Int, val since: String)

data class HomeUiState(
    val loaded: Boolean = false,
    val sections: Set<HomeSection> = HomeSection.entries.toSet(),
    val together: TogetherUi? = null,
    val upcoming: List<UpcomingEventUi> = emptyList(),
    val pendingTasks: List<TaskRowUi> = emptyList(),
    val wennLinked: Boolean = false,
    /** Problème du lien Wenn (révoqué, mauvais jeton) à afficher sur la carte cycle. */
    val wennProblem: String? = null,
    /** Résumé du cycle disponible (null : rien à afficher, carte masquée comme sur le web). */
    val cycle: CycleStatus? = null,
    /** Dernière note du journal (null : journal vide). */
    val lastNote: JournalNoteUi? = null,
)

/** Accueil : tout est lu dans Room et les stores locaux (hors ligne compris). */
class HomeViewModel(private val container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository
    private val settler = TaskSettler(viewModelScope)

    /** Horloge à la minute : un événement passé quitte l'accueil sans relancer l'appli. */
    private val clock: Flow<ZonedDateTime> = flow {
        while (true) {
            emit(ZonedDateTime.now())
            delay(MINUTE_MS)
        }
    }

    private val tasks = combine(repository.tasks, settler.held, ::pendingTaskRows)

    private val data = combine(
        repository.events,
        tasks,
        repository.journal,
        container.spaceStore.space,
        clock
    ) { events, tasks, journal, space, now ->
        HomeData(events, tasks, journal, space, now)
    }

    private val wenn = combine(
        container.wennRepository.linked,
        container.wennRepository.summary,
        container.wennRepository.problem,
        ::WennData
    )

    val state: StateFlow<HomeUiState> = combine(
        data,
        container.prefsStore.homeSections,
        wenn,
        container.sessionStore.session
    ) { (events, tasks, journal, space, now), sections, (linked, summary, problem), session ->
        val ownerId = space?.couple?.ownerId
        val partnerId = space?.couple?.partnerId
        HomeUiState(
            loaded = true,
            sections = sections,
            together = space?.couple?.togetherSince?.let { togetherUi(it, now.toLocalDate()) },
            upcoming = upcomingOccurrences(events, OrbitEvent::timing, now).map { (event, occursAt) ->
                UpcomingEventUi(
                    key = "${event.id}|${occursAt.toInstant()}",
                    title = event.title,
                    colorHex = eventDisplayColor(event.assignedTo, event.color, ownerId, partnerId),
                    countdown = countdownLabel(occursAt, now)
                )
            },
            pendingTasks = tasks.take(HOME_TASK_COUNT),
            wennLinked = linked,
            wennProblem = problem,
            cycle = statusFromSummary(summary, now.toLocalDate()).takeIf { it.available },
            lastNote = sortJournal(journal).firstOrNull()?.let { journalNoteUi(it, session?.memberId, ownerId, partnerId) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Coche : écrit tout de suite, la ligne reste le temps de la coche et du repli ([animate]). */
    fun toggleTask(task: OrbitTask, animate: Boolean) {
        settler.hold(task, animate)
        launchAction { repository.toggleTask(task.id) }
    }

    private data class HomeData(
        val events: List<OrbitEvent>,
        val tasks: List<TaskRowUi>,
        val journal: List<OrbitJournalEntry>,
        val space: SpaceInfo?,
        val now: ZonedDateTime,
    )

    private data class WennData(val linked: Boolean, val summary: WennSummary?, val problem: String?)

    private companion object {
        const val MINUTE_MS = 60_000L
        val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

        fun togetherUi(since: String, today: LocalDate): TogetherUi? = runCatching {
            val duration = togetherDuration(since, today)
            TogetherUi(formatTogetherDuration(duration), duration.totalDays, LONG_DATE.format(LocalDate.parse(since)))
        }.getOrNull()
    }
}
