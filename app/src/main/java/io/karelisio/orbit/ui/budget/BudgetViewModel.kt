package io.karelisio.orbit.ui.budget

import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.data.model.toExpenseLine
import io.karelisio.orbit.data.prefs.SpaceStore
import io.karelisio.orbit.logic.ExpenseBalance
import io.karelisio.orbit.logic.computeBalance
import io.karelisio.orbit.logic.eventDisplayColor
import io.karelisio.orbit.logic.formatEuros
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.userMessage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Dépense prête à afficher. */
data class ExpenseUi(
    val expense: OrbitExpense,
    val amount: String,
    /** « Courses · payé par moi · 02/12/2026 ». */
    val detail: String,
    /** Couleur fixe de la personne qui a payé. */
    val payerColorHex: String,
)

data class BudgetUiState(
    val loaded: Boolean = false,
    val expenses: List<ExpenseUi> = emptyList(),
    /** Total et solde (null tant qu'il n'y a pas de partenaire, comme le web). */
    val balance: ExpenseBalance? = null,
    val memberId: String? = null,
    val partnerId: String? = null,
)

/** ExpenseSheet ouverte : dépense modifiée (null = nouvelle), saisie et état. */
data class ExpenseSheetState(
    val expenseId: String?,
    val form: ExpenseForm,
    val error: String? = null,
    val saving: Boolean = false,
    val confirmDelete: Boolean = false,
)

class BudgetViewModel(container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository
    private val sessionStore = container.sessionStore

    private val _sheet = MutableStateFlow<ExpenseSheetState?>(null)
    val sheet: StateFlow<ExpenseSheetState?> = _sheet.asStateFlow()

    val state: StateFlow<BudgetUiState> = combine(
        repository.expenses,
        container.spaceStore.space,
        sessionStore.session
    ) { expenses, space, session ->
        val memberId = session?.memberId
        val partnerId = SpaceStore.partnerOf(space, memberId)
        val ownerId = space?.couple?.ownerId
        val partnerOfSpace = space?.couple?.partnerId
        BudgetUiState(
            loaded = true,
            expenses = expenses.map { expense ->
                ExpenseUi(
                    expense = expense,
                    amount = formatEuros(expense.amount),
                    detail = listOf(
                        expenseCategoryLabel(expense.category),
                        if (expense.paidBy == memberId) "payé par moi" else "payé par partenaire",
                        runCatching { DATE.format(LocalDate.parse(expense.spentAt)) }.getOrDefault(expense.spentAt)
                    ).joinToString(" · "),
                    payerColorHex = eventDisplayColor(expense.paidBy, null, ownerId, partnerOfSpace)
                )
            },
            balance = if (memberId != null && partnerId != null) {
                computeBalance(expenses.map { it.toExpenseLine() }, memberId, partnerId)
            } else {
                null
            },
            memberId = memberId,
            partnerId = partnerId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState())

    // --- ExpenseSheet -----------------------------------------------------

    fun openNew() {
        val memberId = sessionStore.session.value?.memberId ?: return
        _sheet.value = ExpenseSheetState(expenseId = null, form = ExpenseForm.new(memberId, LocalDate.now()))
    }

    fun openEdit(expense: OrbitExpense) {
        _sheet.value = ExpenseSheetState(expenseId = expense.id, form = ExpenseForm.fromExpense(expense, LocalDate.now()))
    }

    fun closeSheet() {
        _sheet.value = null
    }

    fun updateForm(transform: (ExpenseForm) -> ExpenseForm) {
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
            if (current.expenseId == null) repository.createExpense(draft) else repository.updateExpense(current.expenseId, draft)
            _sheet.value = null
        }
    }

    fun askDelete(ask: Boolean) {
        _sheet.update { it?.copy(confirmDelete = ask) }
    }

    fun delete() {
        val id = _sheet.value?.expenseId ?: return
        _sheet.value = null
        launchAction { repository.deleteExpense(id) }
    }

    private companion object {
        /** Comme toLocaleDateString("fr-FR") du web. */
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH)
    }
}
