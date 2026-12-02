package io.karelisio.orbit.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BalancesTest {
    private fun expense(amount: Double, paidBy: String) = ExpenseLine(amount, paidBy, "autre")

    @Test
    fun partnerPaidEverything_iOweHalf() {
        val b = computeBalance(listOf(expense(100.0, "partner")), "me", "partner")
        assertEquals(100.0, b.total, 0.0)
        assertEquals(50.0, b.balance, 0.0) // positif = userA (moi) doit à userB
    }

    @Test
    fun iPaidEverything_partnerOwesHalf() {
        val b = computeBalance(listOf(expense(80.0, "me")), "me", "partner")
        assertEquals(-40.0, b.balance, 0.0)
    }

    @Test
    fun equalShares_settled() {
        val b = computeBalance(listOf(expense(50.0, "me"), expense(50.0, "partner")), "me", "partner")
        assertEquals(0.0, b.balance, 0.0)
        assertTrue(b.settled)
    }

    @Test
    fun exactCents() {
        val b = computeBalance(
            listOf(expense(10.1, "me"), expense(20.2, "me"), expense(30.3, "partner")),
            "me",
            "partner",
        )
        assertEquals(0.0, b.balance, 0.0)
        assertTrue(b.settled)
        assertEquals(60.6, b.total, 0.0)
        assertFalse("rappel : les flottants ne tombent pas juste", 0.1 + 0.2 == 0.3)
    }

    @Test
    fun underOneCentSettled_otherwiseExactAmount() {
        assertTrue(computeBalance(listOf(expense(0.01, "partner")), "me", "partner").settled)
        val b = computeBalance(listOf(expense(0.03, "partner")), "me", "partner")
        assertFalse(b.settled)
        assertEquals(0.015, b.balance, 0.0)
        val c = computeBalance(listOf(expense(19.99, "partner"), expense(5.01, "me")), "me", "partner")
        assertEquals(7.49, c.balance, 0.0)
    }

    @Test
    fun centsAndFrenchFormat() {
        assertEquals(1010L, toCents(10.1))
        assertEquals(1234L, toCents("12.34"))
        // Mêmes caractères que Intl fr-FR : U+202F entre les milliers, U+00A0 avant « € ».
        assertEquals("1\u202F234,50\u00A0€", formatEuros(1234.5))
        assertEquals("0,50\u00A0€", formatEuros(0.5))
        val space = { text: String -> text.replace(Regex("\\s|\u202F|\u00A0"), " ") }
        assertEquals("1 234,50 €", space(formatEuros(1234.5)))
        assertEquals("0,50 €", space(formatEuros(0.5)))
    }

    @Test
    fun formatMatchesIntlEdgeCases() {
        // Valeurs relevées avec Intl.NumberFormat("fr-FR", EUR) sous Node 22.
        assertEquals("-0,00\u00A0€", formatEuros(-0.0))
        assertEquals("-1\u202F234,50\u00A0€", formatEuros(-1234.5))
        assertEquals("0,02\u00A0€", formatEuros(0.015))
        assertEquals("1,01\u00A0€", formatEuros(1.005))
        assertEquals("-0,01\u00A0€", formatEuros(-0.005))
        assertEquals("7,50\u00A0€", formatEuros(7.495))
        assertEquals("1\u202F234\u202F567,89\u00A0€", formatEuros(1234567.891))
    }

    @Test
    fun sumByCategoryInCents() {
        val sums = sumByCategory(
            listOf(ExpenseLine(10.1, "me", "courses"), ExpenseLine(20.2, "partner", "courses"), ExpenseLine(5.0, "me", "sorties")),
        )
        assertEquals(mapOf("courses" to 30.3, "sorties" to 5.0), sums)
    }
}
