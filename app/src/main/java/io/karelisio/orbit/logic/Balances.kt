package io.karelisio.orbit.logic

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

// Budget partagé (portage de src/lib/balances.ts) : tout en centimes entiers.

/** Ce qu'il faut d'une dépense pour les soldes (amount, paid_by, category). */
data class ExpenseLine(val amount: Double, val paidBy: String, val category: String = "autre")

/** Montant en centimes entiers (arrondi comme Math.round). */
fun toCents(amount: Double): Long = Math.round(amount * 100)

/** Variante pour un montant saisi en texte (« 12.34 ») ; texte invalide -> 0. */
fun toCents(amount: String): Long = toCents(amount.trim().toDoubleOrNull() ?: 0.0)

private const val GROUP_SEPARATOR = ' ' // espace fine insécable, comme Intl fr-FR
private const val CURRENCY_SEPARATOR = ' ' // espace insécable avant « € »

/**
 * « 1 234,50 € » : même rendu que Intl.NumberFormat("fr-FR", EUR) — groupes
 * séparés par U+202F, U+00A0 avant l'euro, arrondi au plus proche (moitié
 * loin de zéro) sur la plus courte écriture décimale, « -0,00 € » pour -0.
 */
fun formatEuros(amount: Double): String {
    val negative = amount < 0 || (amount == 0.0 && 1.0 / amount < 0)
    val rounded = BigDecimal.valueOf(abs(amount)).setScale(2, RoundingMode.HALF_UP).toPlainString()
    val (integer, decimals) = rounded.split('.')
    val grouped = integer.reversed().chunked(3).joinToString(GROUP_SEPARATOR.toString()).reversed()
    return (if (negative) "-" else "") + grouped + "," + decimals + CURRENCY_SEPARATOR + "€"
}

data class ExpenseBalance(
    val totalsByPayer: Map<String, Double>,
    val total: Double,
    /** Ce que userA doit à userB, en euros (négatif : userB doit à userA). Peut tomber sur un demi-centime. */
    val balance: Double,
    /** Écart de moins d'un centime : « Vous êtes à jour ». */
    val settled: Boolean,
)

/** Partage à parts égales : celui qui a le moins payé doit la moitié de la différence. */
fun computeBalance(expenses: List<ExpenseLine>, userAId: String, userBId: String): ExpenseBalance {
    val centsByPayer = linkedMapOf(userAId to 0L, userBId to 0L)
    var totalCents = 0L
    for (expense in expenses) {
        val cents = toCents(expense.amount)
        totalCents += cents
        centsByPayer[expense.paidBy]?.let { centsByPayer[expense.paidBy] = it + cents }
    }
    val a = centsByPayer.getValue(userAId)
    val b = centsByPayer.getValue(userBId)
    val balanceCents = (b - a) / 2.0
    return ExpenseBalance(
        totalsByPayer = linkedMapOf(userAId to a / 100.0, userBId to b / 100.0),
        total = totalCents / 100.0,
        balance = balanceCents / 100.0,
        settled = abs(balanceCents) < 1,
    )
}

/** Total par catégorie, en euros (additionné en centimes). */
fun sumByCategory(expenses: List<ExpenseLine>): Map<String, Double> {
    val cents = linkedMapOf<String, Long>()
    for (expense in expenses) {
        cents[expense.category] = (cents[expense.category] ?: 0L) + toCents(expense.amount)
    }
    return cents.mapValues { it.value / 100.0 }
}
