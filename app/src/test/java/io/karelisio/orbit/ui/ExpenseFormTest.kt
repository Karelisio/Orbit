package io.karelisio.orbit.ui

import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.logic.ExpenseLine
import io.karelisio.orbit.logic.computeBalance
import io.karelisio.orbit.logic.day
import io.karelisio.orbit.ui.budget.ExpenseForm
import io.karelisio.orbit.ui.budget.balanceSentence
import io.karelisio.orbit.ui.budget.expenseCategoryLabel
import io.karelisio.orbit.ui.budget.formatAmountInput
import io.karelisio.orbit.ui.budget.parseAmountFr
import io.karelisio.orbit.ui.budget.sanitizeAmountInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpenseFormTest {
    @Test
    fun amountIsParsedTheFrenchWay() {
        assertEquals(12.5, parseAmountFr("12,50")!!, 0.0)
        assertEquals(12.5, parseAmountFr("12.5")!!, 0.0)
        assertEquals(1234.5, parseAmountFr("1 234,5")!!, 0.0)
        assertEquals(1234.0, parseAmountFr("1 234")!!, 0.0)
        assertEquals(7.0, parseAmountFr(" 7, ")!!, 0.0)
        assertNull(parseAmountFr(""))
        assertNull(parseAmountFr("0"))
        assertNull(parseAmountFr("0,00"))
        assertNull(parseAmountFr("12,345"))
        assertNull(parseAmountFr("1,2,3"))
        assertNull(parseAmountFr("-4"))
        assertNull(parseAmountFr("abc"))
    }

    @Test
    fun typingKeepsOneCommaAndTwoDecimals() {
        assertEquals("12,", sanitizeAmountInput("12", "12."))
        assertEquals("12,5", sanitizeAmountInput("12,", "12,5"))
        assertEquals("12,50", sanitizeAmountInput("12,50", "12,505"))
        assertEquals("12,5", sanitizeAmountInput("12,5", "12,5,"))
        assertEquals("1234", sanitizeAmountInput("", "1 234"))
        assertEquals("", sanitizeAmountInput("3", ""))
        assertEquals("3", sanitizeAmountInput("3", "3a"))
    }

    @Test
    fun storedAmountBecomesInputText() {
        assertEquals("12", formatAmountInput(12.0))
        assertEquals("10", formatAmountInput(10.0))
        assertEquals("12,50", formatAmountInput(12.5))
        assertEquals("0,05", formatAmountInput(0.05))
    }

    @Test
    fun draftNeedsDescriptionAndValidAmount() {
        val form = ExpenseForm.new("me", day(2026, 12, 2))
        assertEquals(ExpenseForm.INVALID_FIELDS, form.copy(amount = "12").toDraft().exceptionOrNull()?.message)
        assertEquals(ExpenseForm.INVALID_FIELDS, form.copy(description = "Pain", amount = "0").toDraft().exceptionOrNull()?.message)
        val draft = form.copy(description = " Pain ", amount = "3,20", category = "courses").toDraft().getOrThrow()
        assertEquals("Pain", draft.description)
        assertEquals(3.2, draft.amount, 0.0)
        assertEquals("me", draft.paidBy)
        assertEquals("2026-12-02", draft.spentAt)
        assertEquals("courses", draft.category)
    }

    @Test
    fun formReadsAnExistingExpense() {
        val expense = OrbitExpense(
            id = "e", description = "Train", amount = 45.5, category = "inconnue", paidBy = "p",
            spentAt = "2026-11-28", createdAt = "x", updatedAt = "x"
        )
        val form = ExpenseForm.fromExpense(expense, day(2026, 12, 2))
        assertEquals("45,50", form.amount)
        assertEquals(ExpenseForm.DEFAULT_CATEGORY, form.category)
        assertEquals(day(2026, 11, 28), form.spentAt)
        assertEquals("p", form.paidBy)
        assertEquals(day(2026, 12, 2), ExpenseForm.fromExpense(expense.copy(spentAt = "?"), day(2026, 12, 2)).spentAt)
    }

    @Test
    fun balanceSentenceFromThisPhonesPointOfView() {
        val settled = computeBalance(listOf(ExpenseLine(10.0, "me"), ExpenseLine(10.0, "you")), "me", "you")
        assertEquals("Vous êtes à jour.", balanceSentence(settled))
        val iOwe = computeBalance(listOf(ExpenseLine(30.0, "you")), "me", "you")
        assertEquals("Tu dois 15,00 € à ton/ta partenaire", balanceSentence(iOwe))
        val owed = computeBalance(listOf(ExpenseLine(2468.0, "me")), "me", "you")
        assertEquals("Ton/ta partenaire te doit 1 234,00 €", balanceSentence(owed))
    }

    @Test
    fun categoryLabels() {
        assertEquals("Courses", expenseCategoryLabel("courses"))
        assertEquals("brut", expenseCategoryLabel("brut"))
    }
}
