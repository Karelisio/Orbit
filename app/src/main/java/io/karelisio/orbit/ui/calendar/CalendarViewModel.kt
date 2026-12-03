package io.karelisio.orbit.ui.calendar

import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.timing
import io.karelisio.orbit.data.prefs.SpaceStore
import io.karelisio.orbit.logic.EventTiming
import io.karelisio.orbit.logic.FALLBACK_EVENT_COLOR
import io.karelisio.orbit.logic.WennSummary
import io.karelisio.orbit.logic.eventDisplayColor
import io.karelisio.orbit.logic.eventTimeRange
import io.karelisio.orbit.logic.parseTimestamp
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.tasks.TaskRowUi
import io.karelisio.orbit.ui.tasks.TaskSettler
import io.karelisio.orbit.ui.tasks.pendingTaskRows
import io.karelisio.orbit.ui.missingPartnerHint
import io.karelisio.orbit.ui.userMessage
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Événement prêt à afficher (dates lues une fois, couleur résolue). */
data class CalendarEventUi(
    val event: OrbitEvent,
    val timing: EventTiming,
    val colorHex: String,
    val birthday: Boolean,
    val timeRange: String,
)

data class CalendarUiState(
    val loaded: Boolean = false,
    val events: List<CalendarEventUi> = emptyList(),
    /** Tâches en attente avec échéance, par jour d'échéance. */
    val tasksByDay: Map<LocalDate, List<TaskRowUi>> = emptyMap(),
    /** Pastilles « tâche » au-dessus du numéro : couleur « #rrggbb » de chaque tâche non faite du jour. */
    val taskDotsByDay: Map<LocalDate, List<String>> = emptyMap(),
    val summary: WennSummary? = null,
    val showPeriod: Boolean = true,
    val categories: List<OrbitEventCategory> = emptyList(),
    val memberId: String? = null,
    val partnerId: String? = null,
    /** Espace sans partenaire : explication sous « Pour qui ». */
    val partnerHint: String? = null,
)

/** Échéance « aaaa-mm-jj » en date locale (jamais un instant UTC) ; null si absente ou illisible. */
private fun dueDay(row: TaskRowUi): LocalDate? =
    row.task.dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Tâches en attente (retenues comprises) groupées par jour d'échéance. */
fun tasksByDueDay(rows: List<TaskRowUi>): Map<LocalDate, List<TaskRowUi>> =
    rows.mapNotNull { row -> dueDay(row)?.let { it to row } }.groupBy({ it.first }, { it.second })

/**
 * Pastilles « tâche » du calendrier : pour chaque jour d'échéance, la couleur
 * de chaque tâche non faite (coche en cours exclue) — celle de la personne
 * assignée, gris neutre ([FALLBACK_EVENT_COLOR]) pour « Ensemble ».
 */
fun taskDotColorsByDay(rows: List<TaskRowUi>, ownerId: String?, partnerId: String?): Map<LocalDate, List<String>> =
    rows.filter { !it.checked && !it.task.done }
        .mapNotNull { row ->
            dueDay(row)?.let { it to eventDisplayColor(row.task.assignedTo, FALLBACK_EVENT_COLOR, ownerId, partnerId) }
        }
        .groupBy({ it.first }, { it.second })

/** EventSheet ouverte : événement modifié (null = nouveau), saisie et état. */
data class EventSheetState(
    val eventId: String?,
    val form: EventForm,
    val error: String? = null,
    val saving: Boolean = false,
    val confirmDelete: Boolean = false,
)

class CalendarViewModel(private val container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository

    private val _selected = MutableStateFlow(LocalDate.now())
    val selected: StateFlow<LocalDate> = _selected.asStateFlow()

    private val _sheet = MutableStateFlow<EventSheetState?>(null)
    val sheet: StateFlow<EventSheetState?> = _sheet.asStateFlow()

    private val _jumps = Channel<LocalDate>(Channel.CONFLATED)
    /** Jour demandé par un lien profond, vers lequel faire défiler la grille. */
    val jumps: Flow<LocalDate> = _jumps.receiveAsFlow()

    init {
        // Lien profond (widget, rappel) : jour sélectionné, une seule fois par
        // demande, y compris quand le calendrier est déjà affiché.
        val requests = container.calendarRequests
        viewModelScope.launch {
            requests.latest.filterNotNull().collect { request ->
                if (requests.claimSelection(request)) {
                    _selected.value = request.date
                    _jumps.trySend(request.date)
                }
            }
        }
    }

    private val settler = TaskSettler(viewModelScope)
    private val tasks = combine(repository.tasks, settler.held, ::pendingTaskRows)
    private val rows = combine(repository.events, tasks, repository.eventCategories, ::Triple)
    private val context = combine(
        container.spaceStore.space,
        container.sessionStore.session,
        container.wennRepository.summary,
        container.prefsStore.showPeriodInCalendar
    ) { space, session, summary, showPeriod ->
        CalendarContext(space, session?.memberId, summary, showPeriod)
    }

    val state: StateFlow<CalendarUiState> = combine(rows, context) { (events, tasks, categories), ctx ->
        val ownerId = ctx.space?.couple?.ownerId
        val partnerId = ctx.space?.couple?.partnerId
        CalendarUiState(
            loaded = true,
            events = events.mapNotNull { event ->
                val timing = event.timing() ?: return@mapNotNull null
                CalendarEventUi(
                    event = event,
                    timing = timing,
                    colorHex = eventDisplayColor(event.assignedTo, event.color, ownerId, partnerId),
                    birthday = event.category == BIRTHDAY_CATEGORY,
                    timeRange = eventTimeRange(timing.startsAt, parseTimestamp(event.endsAt), event.allDay)
                )
            },
            tasksByDay = tasksByDueDay(tasks),
            taskDotsByDay = taskDotColorsByDay(tasks, ownerId, partnerId),
            summary = ctx.summary,
            showPeriod = ctx.showPeriod,
            categories = categories,
            memberId = ctx.memberId,
            partnerId = SpaceStore.partnerOf(ctx.space, ctx.memberId),
            partnerHint = missingPartnerHint(ctx.space)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarUiState())

    fun select(date: LocalDate) {
        _selected.value = date
    }

    /** Coche : écrit tout de suite, la ligne reste le temps de la coche et du repli ([animate]). */
    fun toggleTask(task: OrbitTask, animate: Boolean) {
        settler.hold(task, animate)
        launchAction { repository.toggleTask(task.id) }
    }

    // --- EventSheet -------------------------------------------------------

    fun openNew() {
        _sheet.value = EventSheetState(eventId = null, form = EventForm.newOn(_selected.value))
    }

    fun openEdit(event: OrbitEvent) {
        _sheet.value = EventSheetState(eventId = event.id, form = EventForm.fromEvent(event))
    }

    fun closeSheet() {
        _sheet.value = null
    }

    fun updateForm(transform: (EventForm) -> EventForm) {
        _sheet.update { it?.copy(form = transform(it.form), error = null) }
    }

    fun save() {
        val current = _sheet.value ?: return
        if (current.saving) return
        val colors = state.value.categories.associate { it.name to it.color }
        val draft = current.form.toDraft({ colors[it] }).getOrElse { error ->
            _sheet.update { it?.copy(error = error.message) }
            return
        }
        _sheet.update { it?.copy(saving = true, error = null) }
        launchAction(onError = { e -> _sheet.update { it?.copy(saving = false, error = userMessage(e)) } }) {
            if (current.eventId == null) repository.createEvent(draft) else repository.updateEvent(current.eventId, draft)
            _sheet.value = null
        }
    }

    fun askDelete(ask: Boolean) {
        _sheet.update { it?.copy(confirmDelete = ask) }
    }

    fun delete() {
        val id = _sheet.value?.eventId ?: return
        _sheet.value = null
        launchAction { repository.deleteEvent(id) }
    }

    /** Catégorie créée à la volée, aussitôt choisie dans la saisie. */
    fun addCategory(name: String, color: String, onAdded: () -> Unit) {
        launchAction(onError = { e -> _sheet.update { it?.copy(error = userMessage(e)) } }) {
            val category = repository.addEventCategory(name, color)
            updateForm { it.selectCategory(category.name) }
            onAdded()
        }
    }

    private data class CalendarContext(
        val space: SpaceInfo?,
        val memberId: String?,
        val summary: WennSummary?,
        val showPeriod: Boolean,
    )
}
