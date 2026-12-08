package com.evolutechs.kilomorph.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Une sortie comptée pour les défis : début (secondes epoch), km de jeu (marche et rando à
 * moitié), D+, temps en mouvement, course à pied ou non.
 */
data class Outing(val start: Long, val km: Double, val elevation: Int, val movingSec: Int, val running: Boolean) {
    /** Allure en secondes par km (courses seulement). */
    val paceSec: Int? get() = if (running && km > 0 && movingSec > 0) (movingSec / km).toInt() else null
}

/**
 * Défis calculés sur les vraies sorties (Strava, ou les courses du mode démo). Chaque défi a une
 * période (jour, semaine, mois, saison, événement) ; une fois réussi, ses éclats se récupèrent
 * une seule fois par période ([key]).
 */
object Challenges {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val fr = Locale.FRANCE

    private fun day(epoch: Long): LocalDate = Instant.ofEpochSecond(epoch).atZone(zone).toLocalDate()
    private fun pct(v: Double, goal: Double) = (v / goal * 100).toInt().coerceIn(0, 100)

    /** Saison en cours : hiver (déc.-fév.), printemps, été, automne ; début et fin inclus. */
    data class Season(val name: String, val from: LocalDate, val to: LocalDate) {
        val key: String get() = "${from.year}-${from.monthValue}"
        val weeks: Int get() = (ChronoUnit.DAYS.between(from, to) / 7 + 1).toInt()
    }

    fun season(today: LocalDate): Season {
        val m = today.monthValue
        val startMonth = when (m) { 12, 1, 2 -> 12; 3, 4, 5 -> 3; 6, 7, 8 -> 6; else -> 9 }
        val startYear = if (m <= 2) today.year - 1 else today.year
        val from = LocalDate.of(startYear, startMonth, 1)
        val name = when (startMonth) { 12 -> "Hiver"; 3 -> "Printemps"; 6 -> "Été"; else -> "Automne" }
        return Season(name, from, from.plusMonths(3).minusDays(1))
    }

    /** Défis d'un onglet : 0 Solo (jour, semaine, mois), 2 Saison. L'onglet Amis n'a pas de défi calculé. */
    fun list(tab: Int, perf: Boolean, outings: List<Outing>, claimed: Set<String>, now: LocalDate = LocalDate.now(zone)): List<Challenge> {
        val monday = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        val today = outings.filter { day(it.start) == now }
        val week = outings.filter { day(it.start) in monday..now }
        val month = outings.filter { day(it.start).let { d -> d.year == now.year && d.month == now.month } }
        val weekKey = "${now.get(IsoFields.WEEK_BASED_YEAR)}-W${now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        val monthName = now.month.getDisplayName(TextStyle.FULL, fr)
        val daysLeftWeek = ChronoUnit.DAYS.between(now, sunday).toInt()
        val weekEnds = if (daysLeftWeek == 0) "finit ce soir à minuit" else "finit dimanche 23 h 59"
        val out = mutableListOf<Challenge>()

        fun add(id: String, period: String, kind: String, title: String, shards: Int, value: Double, goal: Double, meta: String) {
            val key = "$id:$period"
            out += Challenge(kind, title, "+$shards éclats", pct(value, goal), meta, id = id, key = key, shards = shards,
                done = value >= goal, claimed = key in claimed)
        }

        when (tab) {
            0 -> {
                val todayKm = today.sumOf { it.km }
                add("jour3", now.toString(), "Quotidien", "Sortie du jour : au moins 3 km", 20, todayKm, 3.0,
                    "${Fmt.km(todayKm)} sur 3 km · finit ce soir à minuit")
                if (perf) {
                    val km = week.sumOf { it.km }
                    add("sem30", weekKey, "Hebdo", "30 km cette semaine", 60, km, 30.0, "${Fmt.km(km)} sur 30 km · $weekEnds")
                    val dplus = week.sumOf { it.elevation }.toDouble()
                    add("semdplus", weekKey, "Hebdo", "300 m de D+ cette semaine", 40, dplus, 300.0, "${Fmt.int(dplus.toInt())} m sur 300 m · $weekEnds")
                    val best = week.filter { it.km >= 5.0 }.mapNotNull { it.paceSec }.minOrNull()
                    add("allure", weekKey, "Allure", "5 km ou plus sous 5:30 /km", 50, if (best != null && best <= 330) 1.0 else 0.0, 1.0,
                        (best?.let { "Meilleure allure sur 5 km et plus : ${Fmt.pace(it)}" } ?: "Pas encore de sortie de 5 km cette semaine") + " · $weekEnds")
                    val mkm = month.sumOf { it.km }
                    add("mois120", "${now.year}-${now.monthValue}", "Mensuel", "120 km en $monthName", 150, mkm, 120.0, "${Fmt.km(mkm)} sur 120 km")
                } else {
                    val n = week.count { it.km >= 2.0 }
                    add("sem2", weekKey, "Hebdo", "2 sorties de 2 km cette semaine", 60, n.toDouble(), 2.0,
                        "${n.coerceAtMost(2)} sortie${if (n > 1) "s" else ""} sur 2 · $weekEnds")
                    val min = week.sumOf { it.movingSec } / 60
                    add("sem60min", weekKey, "Hebdo", "1 h de sortie cette semaine", 40, min.toDouble(), 60.0, "$min min sur 60 · $weekEnds")
                    val mkm = month.sumOf { it.km }
                    add("mois40", "${now.year}-${now.monthValue}", "Mensuel", "40 km en $monthName", 150, mkm, 40.0, "${Fmt.km(mkm)} sur 40 km")
                }
            }
            2 -> {
                val s = season(now)
                val inSeason = outings.filter { day(it.start) in s.from..s.to }
                val km = inSeason.sumOf { it.km }
                val goal = if (perf) 300.0 else 150.0
                val week = (ChronoUnit.DAYS.between(s.from, now) / 7 + 1).toInt()
                add("saison", s.key, "Saison ${s.name} · semaine $week sur ${s.weeks}", "${Fmt.int(goal.toInt())} km cette saison", 300, km, goal,
                    "${Fmt.km(km)} sur ${Fmt.int(goal.toInt())} km · jusqu’au ${s.to.dayOfMonth} ${s.to.month.getDisplayName(TextStyle.FULL, fr)}")
                val runs = inSeason.count { it.km >= 2.0 }
                val g = if (perf) 30.0 else 15.0
                add("saisonsorties", s.key, "Saison ${s.name}", "${g.toInt()} sorties cette saison", 150, runs.toDouble(), g, "$runs sortie${if (runs > 1) "s" else ""} sur ${g.toInt()}")
                event(now)?.let { (id, title, date) ->
                    val did = outings.any { day(it.start) == date }
                    val meta = when {
                        did -> "Sortie faite le ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, fr)}"
                        now.isAfter(date) -> "C’était le ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, fr)}"
                        now == date -> "C’est aujourd’hui : une sortie suffit"
                        else -> "Dans ${ChronoUnit.DAYS.between(now, date)} jours : une sortie ce jour-là suffit"
                    }
                    add(id, date.toString(), "Événement", title, 50, if (did) 1.0 else 0.0, 1.0, meta)
                }
            }
        }
        return out
    }

    /** Événement du mois (journée spéciale), s'il y en a un. */
    private fun event(now: LocalDate): Triple<String, String, LocalDate>? = when (now.monthValue) {
        12 -> Triple("nuit", "Nuit la plus longue : 21 décembre", LocalDate.of(now.year, 12, 21))
        1 -> Triple("nouvelan", "Première sortie de l’année : 1er janvier", LocalDate.of(now.year, 1, 1))
        3 -> Triple("printemps", "Premier jour du printemps : 20 mars", LocalDate.of(now.year, 3, 20))
        6 -> Triple("ete", "Jour le plus long : 21 juin", LocalDate.of(now.year, 6, 21))
        9 -> Triple("automne", "Premier jour de l’automne : 22 septembre", LocalDate.of(now.year, 9, 22))
        else -> null
    }

    /** Défis Solo et Saison, pour le récapitulatif d'après course. */
    fun all(perf: Boolean, outings: List<Outing>, claimed: Set<String>): List<Challenge> =
        list(0, perf, outings, claimed) + list(2, perf, outings, claimed)
}
