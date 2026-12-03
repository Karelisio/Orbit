package io.karelisio.orbit.ui.tasks

import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.prefs.SpaceStore
import io.karelisio.orbit.logic.eventDisplayColor
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.missingPartnerHint
import io.karelisio.orbit.ui.userMessage
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Tâche prête à afficher. */
data class TaskUi(
    val task: OrbitTask,
    val overdue: Boolean,
    val detail: String?,
    /** « Moi » / « Partenaire » ; null = Ensemble. */
    val assignee: String?,
    /** Couleur fixe de la personne assignée. */
    val assigneeColorHex: String,
    /** Coche affichée (celle de l'animation tant que la tâche est retenue). */
    val checked: Boolean = task.done,
    /** Carte en train de se replier avant de changer de section. */
    val leaving: Boolean = false,
)

data class TasksUiState(
    val loaded: Boolean = false,
    val pending: List<TaskUi> = emptyList(),
    val done: List<TaskUi> = emptyList(),
    val memberId: String? = null,
    val partnerId: String? = null,
    /** Espace sans partenaire : explication sous « Pour qui ». */
    val partnerHint: String? = null,
)

/** TaskSheet ouverte : tâche modifiée (null = nouvelle), saisie et état. */
data class TaskSheetState(
    val taskId: String?,
    val form: TaskForm,
    val error: String? = null,
    val saving: Boolean = false,
    val confirmDelete: Boolean = false,
)

class TasksViewModel(container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository

    private val _sheet = MutableStateFlow<TaskSheetState?>(null)
    val sheet: StateFlow<TaskSheetState?> = _sheet.asStateFlow()

    private val settler = TaskSettler(viewModelScope)

    val state: StateFlow<TasksUiState> = combine(
        repository.tasks,
        container.spaceStore.space,
        container.sessionStore.session,
        settler.held
    ) { tasks, space, session, held ->
        val memberId = session?.memberId
        val ownerId = space?.couple?.ownerId
        val partnerOfSpace = space?.couple?.partnerId
        val today = LocalDate.now()
        fun ui(task: OrbitTask) = TaskUi(
            task = task,
            overdue = isOverdue(task, today),
            detail = taskDetailLabel(task, today),
            assignee = assigneeLabel(task.assignedTo, memberId),
            assigneeColorHex = eventDisplayColor(task.assignedTo, null, ownerId, partnerOfSpace),
            checked = displayedChecked(task, held),
            leaving = isLeaving(task, held)
        )
        val lists = splitTasks(applyHolds(tasks, held))
        TasksUiState(
            loaded = true,
            pending = lists.pending.map(::ui),
            done = lists.done.map(::ui),
            memberId = memberId,
            partnerId = SpaceStore.partnerOf(space, memberId),
            partnerHint = missingPartnerHint(space)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    /** Coche / décoche : écrit tout de suite, la carte reste affichée le temps de l'animation ([animate]). */
    fun toggle(task: OrbitTask, animate: Boolean) {
        settler.hold(task, animate)
        launchAction { repository.toggleTask(task.id) }
    }

    // --- TaskSheet --------------------------------------------------------

    fun openNew() {
        _sheet.value = TaskSheetState(taskId = null, form = TaskForm())
    }

    fun openEdit(task: OrbitTask) {
        _sheet.value = TaskSheetState(taskId = task.id, form = TaskForm.fromTask(task))
    }

    fun closeSheet() {
        _sheet.value = null
    }

    fun updateForm(transform: (TaskForm) -> TaskForm) {
        _sheet.update { it?.copy(form = transform(it.form), error = null) }
    }

    fun save() {
        val current = _sheet.value ?: return
        if (current.saving) return
        val draft = current.form.toDraft().getOrElse { error ->
            _sheet.update { it?.copy(error = error.message) }
            return
        }
        _sheet.update { it?.copy(saving = true, error = null) }
        launchAction(onError = { e -> _sheet.update { it?.copy(saving = false, error = userMessage(e)) } }) {
            if (current.taskId == null) repository.createTask(draft) else repository.updateTask(current.taskId, draft)
            _sheet.value = null
        }
    }

    fun askDelete(ask: Boolean) {
        _sheet.update { it?.copy(confirmDelete = ask) }
    }

    fun delete() {
        val id = _sheet.value?.taskId ?: return
        _sheet.value = null
        launchAction { repository.deleteTask(id) }
    }
}
