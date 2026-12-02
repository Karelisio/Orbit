package io.karelisio.orbit.ui.budget

import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.data.repo.ExpenseDraft
import io.karelisio.orbit.logic.EXPENSE_CATEGORIES
import io.karelisio.orbit.logic.EXPENSE_CATEGORY_LABELS
import io.karelisio.orbit.logic.ExpenseBalance
import io.karelisio.orbit.logic.formatEuros
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.abs

// Budget (portage de src/pages/Budget.tsx et src/components/ExpenseSheet.tsx) :
// saisie du montant à la française, brouillon, libellés. Kotlin pur, testé.

/** Espaces possibles dans un montant collé ou saisi (normale, insécable, fine insécable). */
private val AMOUNT_SPACES = charArrayOf(' ', ' ', ' ')

private val AMOUNT_REGEX = Regex("""^\d{1,9}([.,]\d{0,2})?$""")

/**
 * Saisie du montant au fil de la frappe : chiffres et un seul séparateur
 * décimal (virgule, ou point changé en virgule), deux décimales au plus.
 * Une frappe qui rendrait le texte invalide est ignorée (texte précédent gardé).
 */
fun sanitizeAmountInput(previous: String, input: String): String {
    val cleaned = input.filterNot { it in AMOUNT_SPACES }.replace('.', ',')
    if (cleaned.isEmpty()) return ""
    return if (AMOUNT_REGEX.matches(cleaned)) cleaned else previous
}

/** « 12,50 », « 12.5 », « 1 234,5 » → 12.5 / 1234.5 ; null si vide, illisible ou pas strictement positif. */
fun parseAmountFr(text: String): Double? {
    val cleaned = text.trim().filterNot { it in AMOUNT_SPACES }
    if (!AMOUNT_REGEX.matches(cleaned)) return null
    val value = cleaned.replace(',', '.').toDoubleOrNull() ?: return null
    return value.takeIf { it > 0 }
}

/** Montant enregistré → texte de saisie : « 12 », « 12,50 ». */
fun formatAmountInput(amount: Double): String {
    val rounded = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
    if (rounded.stripTrailingZeros().scale() <= 0) return rounded.setScale(0, RoundingMode.UNNECESSARY).toPlainString()
    return rounded.toPlainString().replace('.', ',')
}

/** Saisie de l'ExpenseSheet. */
data class ExpenseForm(
    val description: String = "",
    /** Montant tel que saisi (« 12,50 »). */
    val amount: String = "",
    val category: String = DEFAULT_CATEGORY,
    /** Id du membre qui a payé. */
    val paidBy: String,
    val spentAt: LocalDate,
) {
    fun withAmountInput(input: String): ExpenseForm = copy(amount = sanitizeAmountInput(amount, input))

    /** Brouillon prêt pour OrbitRepository, ou le message d'erreur à afficher. */
    fun toDraft(): Result<ExpenseDraft> {
        val value = parseAmountFr(amount)
        if (description.isBlank() || value == null) return Result.failure(IllegalArgumentException(INVALID_FIELDS))
        return Result.success(
            ExpenseDraft(
                description = description.trim(),
                amount = value,
                category = category,
                paidBy = paidBy,
                spentAt = spentAt.toString()
            )
        )
    }

    companion object {
        const val INVALID_FIELDS = "Description et montant valides sont obligatoires"
        const val DEFAULT_CATEGORY = "autre"

        /** Nouvelle dépense : payée par moi, aujourd'hui (date locale). */
        fun new(memberId: String, today: LocalDate): ExpenseForm = ExpenseForm(paidBy = memberId, spentAt = today)

        fun fromExpense(expense: OrbitExpense, today: LocalDate): ExpenseForm = ExpenseForm(
            description = expense.description,
            amount = formatAmountInput(expense.amount),
            category = expense.category.takeIf { it in EXPENSE_CATEGORIES } ?: DEFAULT_CATEGORY,
            paidBy = expense.paidBy,
            spentAt = runCatching { LocalDate.parse(expense.spentAt) }.getOrDefault(today),
        )
    }
}

/** Libellé d'une catégorie de dépense (la valeur brute si inconnue). */
fun expenseCategoryLabel(category: String): String = EXPENSE_CATEGORY_LABELS[category] ?: category

/**
 * Phrase du solde vu par CE téléphone (`computeBalance(…, moi, partenaire)`) :
 * « Vous êtes à jour. » sous un centime d'écart.
 */
fun balanceSentence(balance: ExpenseBalance): String = when {
    balance.settled -> "Vous êtes à jour."
    balance.balance > 0 -> "Tu dois ${formatEuros(balance.balance)} à ton/ta partenaire"
    else -> "Ton/ta partenaire te doit ${formatEuros(abs(balance.balance))}"
}
