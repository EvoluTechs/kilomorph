package com.evolutechs.kilomorph.data

import androidx.compose.ui.graphics.Color
import kotlin.math.min

/** Rang d'un badge : couleur de la médaille. */
enum class BadgeTier(val label: String, val light: Color, val dark: Color) {
    BRONZE("Bronze", Color(0xFFE3A06B), Color(0xFF8A4E2B)),
    ARGENT("Argent", Color(0xFFE4EBF0), Color(0xFF7D8B96)),
    OR("Or", Color(0xFFFFE07A), Color(0xFFB07A12)),
    LEGENDE("Légende", Color(0xFFE6FF7A), Color(0xFF4E7A10)),
}

/** Ce que l'on sait des sorties de l'utilisateur pour attribuer les badges. */
data class RunStats(
    val totalKm: Double,
    /** Distances des courses à pied (hors saisies manuelles, qui ne comptent pas). */
    val runs: List<Double>,
    val streakWeeks: Int,
)

/**
 * Badge de progression. [progress] renvoie (valeur actuelle, objectif) pour la jauge.
 */
class Badge(
    val id: String,
    val title: String,
    val rule: String,
    val symbol: String,
    val tier: BadgeTier,
    /** Unité de la jauge : « km », « sem. » ou rien (nombre de courses). */
    val unit: String,
    private val measure: (RunStats) -> Pair<Double, Double>,
) {
    fun progress(s: RunStats): Pair<Double, Double> = measure(s)
    fun unlocked(s: RunStats): Boolean = measure(s).let { it.first >= it.second }
    fun fraction(s: RunStats): Float = measure(s).let { min(1.0, it.first / it.second).toFloat() }
}

object Badges {
    // Seuils un peu sous les distances officielles (21,1 et 42,2 km) : le GPS de la
    // montre mesure souvent quelques dizaines de mètres de moins sur une course officielle.
    const val SEMI_KM = 21.0
    const val MARATHON_KM = 42.0

    private fun total(km: Double) = { s: RunStats -> s.totalKm to km }
    private fun single(km: Double) = { s: RunStats -> (s.runs.maxOrNull() ?: 0.0) to km }
    private fun count(minKm: Double, n: Int) = { s: RunStats -> s.runs.count { it >= minKm - 0.05 }.toDouble() to n.toDouble() }

    val all = listOf(
        Badge("premier_pas", "Premier pas", "Ta première course synchronisée", "1", BadgeTier.BRONZE, "", count(0.0, 1)),
        Badge("5km", "Ça commence fort", "5 km au total", "5", BadgeTier.BRONZE, "km", total(5.0)),
        Badge("10km", "Et 10 km de faits", "10 km au total", "10", BadgeTier.BRONZE, "km", total(10.0)),
        Badge("10km_course", "Le 10 km, check !", "10 km en une seule course", "10", BadgeTier.ARGENT, "km", single(10.0)),
        Badge("50km", "Le cap des 50", "50 km au total", "50", BadgeTier.ARGENT, "km", total(50.0)),
        Badge("regulier", "Réglé comme une horloge", "Au moins une course par semaine, 4 semaines de suite", "4", BadgeTier.ARGENT, "sem.") { s ->
            s.streakWeeks.toDouble() to 4.0
        },
        Badge("100km", "Centurion", "100 km au total", "100", BadgeTier.ARGENT, "km", total(100.0)),
        Badge("semi", "Le semi, c’est fait !", "Un semi-marathon (21 km) en une seule course", "21", BadgeTier.OR, "km", single(SEMI_KM)),
        Badge("250km", "Quart de mille", "250 km au total", "250", BadgeTier.OR, "km", total(250.0)),
        Badge("marathon", "Premier marathon", "Un marathon (42 km) en une seule course", "42", BadgeTier.OR, "km", single(MARATHON_KM)),
        Badge("3_marathons", "Marathon facile", "3 marathons courus", "3×42", BadgeTier.LEGENDE, "", count(MARATHON_KM, 3)),
        Badge("1000km", "Mille bornes", "1 000 km au total", "1000", BadgeTier.LEGENDE, "km", total(1000.0)),
    )

    fun unlocked(s: RunStats): List<Badge> = all.filter { it.unlocked(s) }

    /**
     * Les [n] derniers badges gagnés, du plus récent au plus ancien : on rejoue les courses dans
     * l'ordre pour savoir à quelle course chaque badge a été débloqué.
     */
    fun recent(s: RunStats, n: Int = 3): List<Badge> {
        val runs = s.runs
        fun at(k: Int): RunStats = RunStats(s.totalKm - runs.drop(k).sum(), runs.take(k), s.streakWeeks)
        val firstAt = HashMap<String, Int>()
        for (k in 0..runs.size) {
            val st = at(k)
            all.forEach { b -> if (b.id !in firstAt && b.unlocked(st)) firstAt[b.id] = k }
        }
        return all.withIndex()
            .filter { it.value.id in firstAt }
            .sortedWith(compareByDescending<IndexedValue<Badge>> { firstAt[it.value.id] }.thenByDescending { it.index })
            .take(n)
            .map { it.value }
    }

    fun byId(id: String): Badge? = all.firstOrNull { it.id == id }
}
