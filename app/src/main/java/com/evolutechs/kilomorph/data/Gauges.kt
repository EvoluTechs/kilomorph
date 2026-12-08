package com.evolutechs.kilomorph.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Une course : distance, dénivelé positif (m) et allure (secondes par km). */
data class RunMetrics(val km: Double, val elevation: Int, val paceSec: Int) {
    fun encode(): String = String.format(Locale.ROOT, "%.1f;%d;%d", km, elevation, paceSec)

    companion object {
        fun decode(s: String): RunMetrics? {
            val p = s.split(';')
            if (p.size != 3) return null
            return RunMetrics(p[0].toDoubleOrNull() ?: return null, p[1].toIntOrNull() ?: return null, p[2].toIntOrNull() ?: return null)
        }
    }
}

/** Records personnels (null = pas encore de course depuis la remise à zéro). */
data class Records(val km: Double? = null, val elevation: Int? = null, val paceSec: Int? = null) {
    fun with(r: RunMetrics) = Records(
        maxOf(km ?: 0.0, r.km),
        maxOf(elevation ?: 0, r.elevation),
        if (paceSec == null) r.paceSec else minOf(paceSec, r.paceSec),
    )

    companion object {
        /** Records enregistrés (préférences rec_*), null s'ils n'ont jamais été enregistrés. */
        fun read(p: android.content.SharedPreferences): Records? {
            if (!p.contains("rec_km")) return null
            return Records(
                p.getFloat("rec_km", 0f).toDouble().takeIf { it > 0 },
                p.getInt("rec_dplus", -1).takeIf { it >= 0 },
                p.getInt("rec_pace", -1).takeIf { it > 0 },
            )
        }

        fun write(e: android.content.SharedPreferences.Editor, r: Records): android.content.SharedPreferences.Editor =
            e.putFloat("rec_km", (r.km ?: 0.0).toFloat())
                .putInt("rec_dplus", r.elevation ?: -1)
                .putInt("rec_pace", r.paceSec ?: -1)
    }
}

/** Les trois jauges de forme du compagnon. */
enum class GaugeKind(val label: String, val what: String) {
    DISTANCE("Distance", "km parcourus"),
    DENIVELE("Dénivelé", "D+ de la sortie"),
    ALLURE("Allure", "min/km, plus vite = mieux"),
}

/** Valeurs des jauges, de 0 à 100 %. */
data class Gauges(val distance: Int, val elevation: Int, val pace: Int) {
    operator fun get(k: GaugeKind): Int = when (k) {
        GaugeKind.DISTANCE -> distance
        GaugeKind.DENIVELE -> elevation
        GaugeKind.ALLURE -> pace
    }

    val average: Int get() = (distance + elevation + pace) / 3

    companion object {
        val FULL = Gauges(100, 100, 100)
    }
}

/**
 * Règles des jauges : 100 % au départ et après la 1re course. Ensuite, chaque course est
 * comparée à la précédente : une jauge monte si la course fait mieux (plus de km, plus de
 * D+, allure plus rapide), baisse sinon, et ne bouge pas en cas d'égalité. L'écart en
 * points dépend de l'écart relatif (au moins 2, au plus 25), la jauge reste entre 0 et 100.
 */
object GaugeRules {
    const val MIN_STEP = 2
    const val MAX_STEP = 25
    private const val DISTANCE_FACTOR = 60.0   // +10 % de km : +6 points
    private const val ELEVATION_FACTOR = 40.0  // +50 % de D+ : +20 points
    private const val PACE_FACTOR = 250.0      // 4 % plus rapide : +10 points

    private fun points(rel: Double, factor: Double): Int {
        if (abs(rel) < 1e-9) return 0
        val p = (abs(rel) * factor).roundToInt().coerceIn(MIN_STEP, MAX_STEP)
        return if (rel > 0) p else -p
    }

    /** Variation de chaque jauge entre deux courses. */
    fun delta(previous: RunMetrics, run: RunMetrics): Gauges = Gauges(
        points((run.km - previous.km) / max(previous.km, 0.5), DISTANCE_FACTOR),
        points((run.elevation - previous.elevation).toDouble() / max(previous.elevation, 30), ELEVATION_FACTOR),
        points((previous.paceSec - run.paceSec).toDouble() / max(previous.paceSec, 120), PACE_FACTOR),
    )

    fun apply(g: Gauges, d: Gauges): Gauges = Gauges(
        (g.distance + d.distance).coerceIn(0, 100),
        (g.elevation + d.elevation).coerceIn(0, 100),
        (g.pace + d.pace).coerceIn(0, 100),
    )

    /** Jauges après chaque course de la liste (la première vaut toujours 100 %). */
    fun history(runs: List<RunMetrics>): List<Gauges> {
        val out = ArrayList<Gauges>(runs.size)
        var g = Gauges.FULL
        runs.forEachIndexed { i, r ->
            if (i > 0) g = apply(g, delta(runs[i - 1], r))
            out += g
        }
        return out
    }

    fun current(runs: List<RunMetrics>): Gauges = history(runs).lastOrNull() ?: Gauges.FULL
}
