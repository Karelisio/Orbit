package io.karelisio.orbit.ui.theme

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

// Logique pure des animations (testée sur JVM) : rien ici ne dépend de Compose.

// --- Cascade ---------------------------------------------------------------

/** Écart entre deux éléments d'une apparition en cascade. */
const val CASCADE_STEP_MS = 35L

/** Au-delà de ce rang, les éléments apparaissent en même temps que le dernier échelonné. */
const val CASCADE_MAX_STEPS = 10

/** Durée (approchée) de l'apparition d'un élément de la cascade. */
const val CASCADE_ITEM_MS = 420L

/**
 * Délai d'apparition de l'élément de rang [index] (0 = premier) : [step] ms
 * par rang, plafonné à [maxSteps] rangs pour qu'une longue liste ne fasse
 * pas attendre ses derniers éléments.
 */
fun cascadeDelayMillis(index: Int, step: Long = CASCADE_STEP_MS, maxSteps: Int = CASCADE_MAX_STEPS): Long =
    index.coerceIn(0, maxSteps) * step

/**
 * Durée pendant laquelle un élément composé pour la première fois joue
 * encore la cascade : passé ce délai (défilement, retour sur l'écran), il
 * apparaît directement.
 */
fun cascadeWindowMillis(step: Long = CASCADE_STEP_MS, maxSteps: Int = CASCADE_MAX_STEPS): Long =
    cascadeDelayMillis(maxSteps, step, maxSteps) + CASCADE_ITEM_MS

// --- Chiffres qui roulent --------------------------------------------------

/**
 * Chiffres d'un nombre, indexés depuis la droite (0 = unités) : la clé
 * d'animation d'un chiffre reste stable quand le nombre gagne un chiffre.
 */
fun digitsFromRight(count: Int): List<Pair<Int, Int>> {
    val text = count.coerceAtLeast(0).toString()
    return text.mapIndexed { i, c -> (text.length - 1 - i) to (c - '0') }
}

/** Tours complets en plus au premier affichage : les unités font un tour de plus que les autres chiffres. */
fun extraTurns(position: Int): Int = if (position == 0) 1 else 0

/** Position de roulement visée au premier affichage (départ à 0) pour [digit] au rang [position]. */
fun firstRollTarget(digit: Int, position: Int): Float = (digit + 10 * extraTurns(position)).toFloat()

/**
 * Prochaine position de roulement ≥ [current] qui affiche [digit] : un
 * chiffre roule toujours vers le haut, comme un compteur mécanique.
 */
fun nextRollTarget(current: Float, digit: Int): Float {
    val base = floor(current / 10f) * 10f + digit
    return if (base + 1e-3f >= current) base else base + 10f
}

/**
 * Image d'un chiffre en train de rouler à la position [value] : chiffre
 * courant, chiffre suivant (qui monte par en dessous) et fraction parcourue.
 */
data class RollFrame(val current: Int, val next: Int, val fraction: Float)

fun rollFrame(value: Float): RollFrame {
    val whole = floor(value)
    val current = Math.floorMod(whole.toInt(), 10)
    return RollFrame(current, (current + 1) % 10, value - whole)
}

// --- Astres du logo --------------------------------------------------------

/** Angle des astres sur l'icône : le petit en haut à droite (−30°), le grand à l'opposé. */
const val LOGO_STAR_ANGLE = -30f

/** Proportions de l'icône (unités du vecteur 108 × 108) : anneau, grand et petit astre. */
const val LOGO_RING_RADIUS = 24f
const val LOGO_BIG_STAR_RADIUS = 8f
const val LOGO_SMALL_STAR_RADIUS = 5.5f

/** Centres des deux astres, relatifs au centre de l'orbite. */
data class StarCenters(val bigX: Float, val bigY: Float, val smallX: Float, val smallY: Float)

/**
 * Centres des astres pour un angle [angleDegrees] (petit astre ; le grand est
 * à l'opposé) et un écart [separation] : 1 = posés sur l'anneau (icône),
 * 0 = rejoints (les deux disques se touchent au centre). Axe y vers le bas.
 */
fun starCenters(
    angleDegrees: Float,
    separation: Float,
    ringRadius: Float = LOGO_RING_RADIUS,
    bigRadius: Float = LOGO_BIG_STAR_RADIUS,
    smallRadius: Float = LOGO_SMALL_STAR_RADIUS,
): StarCenters {
    val joined = (bigRadius + smallRadius) / 2f
    val half = joined + (ringRadius - joined) * separation
    val rad = angleDegrees / 180.0 * PI
    val dx = (cos(rad) * half).toFloat()
    val dy = (sin(rad) * half).toFloat()
    return StarCenters(bigX = -dx, bigY = -dy, smallX = dx, smallY = dy)
}

// --- Jour sélectionné du calendrier ----------------------------------------

/** Colonne et rangée (en cases) de la case [index] d'une grille de [columns] colonnes. */
fun gridPosition(index: Int, columns: Int = 7): Pair<Float, Float> =
    (index % columns).toFloat() to (index / columns).toFloat()

/**
 * Centre en pixels d'une position de grille ([col], [row] en cases,
 * éventuellement fractionnaires pendant un déplacement) ; [yInCell] :
 * hauteur du centre de la forme dans sa case.
 */
fun gridCellCenter(col: Float, row: Float, cellWidth: Float, cellHeight: Float, yInCell: Float): Pair<Float, Float> =
    (col + 0.5f) * cellWidth to row * cellHeight + yInCell

/**
 * Part du trajet déjà parcourue par la forme du jour sélectionné, de
 * ([fromX], [fromY]) vers ([toX], [toY]), à la position ([x], [y]) : 0 au
 * départ, 1 à l'arrivée (bornée : le rebond du ressort ne la dépasse pas).
 */
fun travelFraction(fromX: Float, fromY: Float, x: Float, y: Float, toX: Float, toY: Float): Float {
    val total = hypot(toX - fromX, toY - fromY)
    if (total < 0.5f) return 1f
    return (1f - hypot(toX - x, toY - y) / total).coerceIn(0f, 1f)
}

/**
 * Avancement du morphing pendant le déplacement : 0 (forme de repos) au
 * départ et à l'arrivée, 1 (forme de voyage) à mi-chemin.
 */
fun selectionMorph(fraction: Float): Float = sin(PI * fraction.coerceIn(0f, 1f)).toFloat()

/**
 * Rotation de la forme pendant le trajet, en degrés : exactement un pas de
 * sa symétrie ([lobes] lobes) à l'arrivée, donc aucun saut visible.
 */
fun selectionRotation(fraction: Float, lobes: Int = 9): Float = fraction.coerceIn(0f, 1f) * 360f / lobes
