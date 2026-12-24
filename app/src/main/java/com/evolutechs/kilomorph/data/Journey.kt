package com.evolutechs.kilomorph.data

import androidx.compose.ui.graphics.Color
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Le Grand Voyage : un chemin de 10 000 km que le compagnon parcourt avec les km cumulés.
 * Il traverse 10 biomes, de plus en plus longs (les premiers défilent vite pour les débutants).
 * Chaque biome a son paysage 3D pour la balade (assets models/trail_<id>.kmm, générés par
 * tools/companion-render/trail.js) et son ciel. Une fois les 10 000 km bouclés, un nouveau
 * tour commence.
 */
enum class Biome(
    val id: String,
    val label: String,
    val startKm: Double,
    val tagline: String,
    /** Couleur du biome sur la carte. */
    val color: Color,
    /** Ciel de la balade : haut, milieu, horizon (l'horizon sert aussi au brouillard). */
    val sky: List<Color>,
) {
    PRAIRIE("prairie", "Prairie des Premiers Pas", 0.0, "Collines vertes, fleurs et un lac tranquille.",
        Color(0xFF7DB457), listOf(Color(0xFF6FB2DC), Color(0xFFBFDDEA), Color(0xFFD3E7EE))),
    BRUMES("brumes", "Forêt des Brumes", 50.0, "Grands sapins, champignons et lucioles.",
        Color(0xFF2F6B4A), listOf(Color(0xFF7F99A8), Color(0xFFB9C8CF), Color(0xFFCAD5D9))),
    LACS("lacs", "Lacs d'Azur", 150.0, "Un chapelet de lacs, des bouleaux et des roseaux.",
        Color(0xFF3FA7D6), listOf(Color(0xFF4FA3E0), Color(0xFFAFD8F0), Color(0xFFD5ECF5))),
    AUTOMNE("automne", "Collines d'Automne", 350.0, "Arbres roux et feuilles mortes sous les pas.",
        Color(0xFFE2632C), listOf(Color(0xFF8DA9C9), Color(0xFFE8CFB0), Color(0xFFF0DCC0))),
    DESERT("desert", "Désert des Mirages", 700.0, "Dunes, cactus et une oasis inattendue.",
        Color(0xFFE3C27E), listOf(Color(0xFF5DA8E0), Color(0xFFCFE3EA), Color(0xFFF2E4C8))),
    CANYON("canyon", "Canyon Rouge", 1300.0, "Falaises en gradins et une rivière au fond.",
        Color(0xFFC0663F), listOf(Color(0xFF5E9BD6), Color(0xFFE6C2A0), Color(0xFFF0D2B4))),
    JUNGLE("jungle", "Jungle d'Émeraude", 2200.0, "Palmiers, fougères et fleurs éclatantes.",
        Color(0xFF2A8C40), listOf(Color(0xFF6DB8C8), Color(0xFFB8DCCB), Color(0xFFCDE6D6))),
    TOUNDRA("toundra", "Toundra Givrée", 3400.0, "Neige, lacs gelés et sapins blanchis.",
        Color(0xFFBFE3F2), listOf(Color(0xFF8DB4D6), Color(0xFFDCE8F0), Color(0xFFEEF3F7))),
    VOLCAN("volcan", "Terres de Feu", 5000.0, "Roche noire, lave et cristaux brûlants.",
        Color(0xFFFF5A1F), listOf(Color(0xFF3A2A33), Color(0xFF8A5A4A), Color(0xFFB07A5E))),
    CIMES("cimes", "Cimes Célestes", 7000.0, "Îles flottantes et cristaux au sommet du monde.",
        Color(0xFFC9A6FF), listOf(Color(0xFF6C7FD8), Color(0xFFC3C8F0), Color(0xFFE0E2F6)));

    val endKm: Double get() = entries.getOrNull(ordinal + 1)?.startKm ?: Journey.LENGTH_KM
    val lengthKm: Double get() = endKm - startKm
    val next: Biome? get() = entries.getOrNull(ordinal + 1)
    /** Préfixe des paysages de balade : trail_<biome>_<étape>.kmm et trail_<biome>_sky.kmm. */
    val trailId: String get() = "trail_$id"

    companion object {
        fun fromId(id: String?): Biome? = entries.firstOrNull { it.id == id }
    }
}

/** Position sur le Grand Voyage pour un total de km. */
data class JourneySpot(
    /** Tour en cours (1 au premier passage). */
    val lap: Int,
    /** km parcourus dans le tour en cours (0..10 000). */
    val km: Double,
    val biome: Biome,
) {
    /** Part du biome déjà parcourue (0..1). */
    val inBiome: Float get() = ((km - biome.startKm) / biome.lengthKm).toFloat().coerceIn(0f, 1f)
    /** Part du voyage entier (0..1). */
    val overall: Float get() = (km / Journey.LENGTH_KM).toFloat().coerceIn(0f, 1f)
    val toNextBiome: Double get() = biome.endKm - km
}

object Journey {
    const val LENGTH_KM = 10_000.0

    fun spot(totalKm: Double): JourneySpot {
        val t = totalKm.coerceAtLeast(0.0)
        val lap = floor(t / LENGTH_KM).toInt() + 1
        val km = t - (lap - 1) * LENGTH_KM
        val biome = Biome.entries.last { km >= it.startKm }
        return JourneySpot(lap, km, biome)
    }

    /** Biomes atteints pendant une course (de kmBefore à kmAfter), sans celui de départ. */
    fun entered(kmBefore: Double, kmAfter: Double): List<Biome> {
        if (kmAfter <= kmBefore) return emptyList()
        val out = mutableListOf<Biome>()
        val firstLap = floor(kmBefore / LENGTH_KM).toInt()
        val lastLap = floor(kmAfter / LENGTH_KM).toInt()
        for (lap in firstLap..lastLap) for (b in Biome.entries) {
            val at = lap * LENGTH_KM + b.startKm
            if (at > kmBefore && at <= kmAfter) out += b
        }
        return out
    }
}

/**
 * Portion du chemin d'un biome montrée par la balade d'une course. Chaque biome est un chemin
 * continu fait de [STAGES] étapes de 10 km qui se raccordent (la dernière revient sur la première) :
 * une course reprend là où la précédente s'est arrêtée. La balade montre au plus les 10 derniers
 * km de la course, depuis l'entrée du biome si la course y est entrée en route.
 */
data class TrailWindow(val biome: Biome, val fromKm: Double, val toKm: Double) {
    /** km parcourus dans le biome, au début et à la fin de la balade. */
    val walkedKm: Double get() = toKm - fromKm

    /** Étapes à afficher (index qui se suivent, même au-delà de [STAGES]). */
    val firstStage: Int get() = floor((fromKm - 2.5) / STAGE_KM).toInt()
    val lastStage: Int get() = floor((toKm + 6.0) / STAGE_KM).toInt()

    /** Fichier de paysage de l'étape d'index [j] (périodique). */
    fun stageModel(j: Int): String = "${biome.trailId}_${Math.floorMod(j, STAGES)}"

    /** z (repère de la première étape affichée) d'un point du chemin, en km dans le biome. */
    fun z(km: Double): Float = (-(km - firstStage * STAGE_KM) * Z_PER_KM).toFloat()

    /** Bornes à afficher : chaque km rond traversé pendant la balade (pas à l'arrivée). */
    val markerKms: List<Int> get() = (ceil(fromKm + 0.05).toInt()..floor(toKm - 0.05).toInt()).toList()

    companion object {
        /** Balade d'une course faite pendant une Expédition : dans le biome et aux km de l'Expédition. */
        fun of(leg: ExpeditionLeg): TrailWindow =
            TrailWindow(leg.expedition.biome, (leg.kmAfter - minOf(leg.km, STAGE_KM)).coerceAtLeast(0.0), leg.kmAfter)

        const val STAGES = 4
        const val STAGE_KM = 10.0
        /** Longueur d'une étape dans les modèles (STAGE_LZ de tools/companion-render/trail.js). */
        const val STAGE_LZ = 132f
        const val Z_PER_KM = STAGE_LZ / STAGE_KM

        fun of(kmBefore: Double, km: Double): TrailWindow {
            val spot = Journey.spot(kmBefore + km)
            val to = (spot.km - spot.biome.startKm).coerceAtLeast(0.0)
            val from = (to - minOf(km, STAGE_KM)).coerceAtLeast(0.0)
            return TrailWindow(spot.biome, from, to)
        }
    }
}
