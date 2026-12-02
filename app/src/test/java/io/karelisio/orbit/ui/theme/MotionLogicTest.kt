package io.karelisio.orbit.ui.theme

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionLogicTest {
    private val eps = 1e-3f

    @Test
    fun cascadeDelaysGrowPerIndexThenCap() {
        assertEquals(0L, cascadeDelayMillis(0))
        assertEquals(CASCADE_STEP_MS, cascadeDelayMillis(1))
        assertEquals(5 * CASCADE_STEP_MS, cascadeDelayMillis(5))
        assertEquals(cascadeDelayMillis(CASCADE_MAX_STEPS), cascadeDelayMillis(CASCADE_MAX_STEPS + 40))
        assertEquals(0L, cascadeDelayMillis(-3))
    }

    @Test
    fun cascadeWindowCoversTheLastItemWithinASecond() {
        assertTrue(cascadeWindowMillis() > cascadeDelayMillis(CASCADE_MAX_STEPS))
        assertTrue(cascadeWindowMillis() <= 1_000L)
    }

    @Test
    fun digitsAreKeyedFromTheRight() {
        assertEquals(listOf(0 to 7), digitsFromRight(7))
        assertEquals(listOf(1 to 1, 0 to 0), digitsFromRight(10))
        assertEquals(listOf(2 to 1, 1 to 0, 0 to 5), digitsFromRight(105))
        // 9 → 10 : les unités gardent la clé 0.
        assertEquals(digitsFromRight(9).single().first, digitsFromRight(10).last().first)
    }

    @Test
    fun firstRollGivesTheUnitsAnExtraTurn() {
        assertEquals(17f, firstRollTarget(7, position = 0), eps)
        assertEquals(3f, firstRollTarget(3, position = 1), eps)
        assertEquals(0f, firstRollTarget(0, position = 2), eps)
    }

    @Test
    fun digitsAlwaysRollUpward() {
        assertEquals(15f, nextRollTarget(13f, 5), eps)
        // 9 → 0 : on passe à la dizaine suivante, jamais en arrière.
        assertEquals(20f, nextRollTarget(19f, 0), eps)
        assertEquals(22f, nextRollTarget(17f, 2), eps)
        // Déjà sur le bon chiffre : on ne bouge pas.
        assertEquals(14f, nextRollTarget(14f, 4), eps)
    }

    @Test
    fun rollFrameSplitsCurrentNextAndFraction() {
        assertEquals(RollFrame(3, 4, 0f), rollFrame(3f))
        val frame = rollFrame(19.25f)
        assertEquals(9, frame.current)
        assertEquals(0, frame.next)
        assertEquals(0.25f, frame.fraction, eps)
    }

    @Test
    fun starsOnTheRingMatchTheLauncherIcon() {
        // ic_launcher_foreground : petit astre (74,78 ; 42), grand (33,22 ; 66), centre (54 ; 54).
        val stars = starCenters(LOGO_STAR_ANGLE, separation = 1f)
        assertEquals(20.78f, stars.smallX, 0.01f)
        assertEquals(-12f, stars.smallY, 0.01f)
        assertEquals(-20.78f, stars.bigX, 0.01f)
        assertEquals(12f, stars.bigY, 0.01f)
    }

    @Test
    fun joinedStarsTouch() {
        val stars = starCenters(123f, separation = 0f)
        val distance = hypot(stars.smallX - stars.bigX, stars.smallY - stars.bigY)
        assertEquals(LOGO_BIG_STAR_RADIUS + LOGO_SMALL_STAR_RADIUS, distance, 0.01f)
        val ring = starCenters(123f, separation = 1f)
        assertEquals(2 * LOGO_RING_RADIUS, hypot(ring.smallX - ring.bigX, ring.smallY - ring.bigY), 0.01f)
    }

    @Test
    fun gridPositionAndCenters() {
        assertEquals(0f to 0f, gridPosition(0))
        assertEquals(6f to 0f, gridPosition(6))
        assertEquals(0f to 1f, gridPosition(7))
        assertEquals(3f to 5f, gridPosition(38))
        val (x, y) = gridCellCenter(2f, 1f, cellWidth = 40f, cellHeight = 56f, yInCell = 23f)
        assertEquals(100f, x, eps)
        assertEquals(79f, y, eps)
        // Position intermédiaire pendant un glissement : interpolation linéaire des centres.
        val (mx, my) = gridCellCenter(2.5f, 1.5f, cellWidth = 40f, cellHeight = 56f, yInCell = 23f)
        assertEquals(120f, mx, eps)
        assertEquals(107f, my, eps)
    }

    @Test
    fun travelFractionGoesFromZeroToOneAndIsBounded() {
        assertEquals(0f, travelFraction(0f, 0f, 0f, 0f, 4f, 0f), eps)
        assertEquals(0.5f, travelFraction(0f, 0f, 2f, 0f, 4f, 0f), eps)
        assertEquals(1f, travelFraction(0f, 0f, 4f, 0f, 4f, 0f), eps)
        // Rebond du ressort au-delà de la cible : reste à 1… presque.
        assertTrue(travelFraction(0f, 0f, 4.2f, 0f, 4f, 0f) in 0.9f..1f)
        // Aucun trajet : déjà arrivé.
        assertEquals(1f, travelFraction(3f, 2f, 3f, 2f, 3f, 2f), eps)
    }

    @Test
    fun morphPeaksMidwayAndRestsAtBothEnds() {
        assertEquals(0f, selectionMorph(0f), eps)
        assertEquals(1f, selectionMorph(0.5f), eps)
        assertEquals(0f, selectionMorph(1f), eps)
        assertEquals(0f, selectionMorph(-1f), eps)
        assertTrue(selectionMorph(0.25f) in 0.6f..0.8f)
    }

    @Test
    fun rotationEndsOnASymmetryStep() {
        assertEquals(0f, selectionRotation(0f), eps)
        assertEquals(40f, selectionRotation(1f, lobes = 9), eps)
        assertEquals(40f, selectionRotation(3f, lobes = 9), eps)
    }
}
