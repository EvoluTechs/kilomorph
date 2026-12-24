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
        /** Compagnon à gagner au bout de la route. */
        val companion: Species get() = Species.ofSeason(from.monthValue)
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

    const val TODAY = "Aujourd’hui"
    const val WEEK = "Cette semaine"
    const val MONTH = "Ce mois-ci"
    const val SEASON = "Saison"
    const val EVENT = "Événements"

    /** Listes de défis de [list]. */
    const val SOLO = 0
    const val SEASON_FREE = 2
    const val SEASON_MORE = 3

    /** Second lot (Club) des 8 premiers défis de saison ; lot gratuit des autres. */
    private const val CLUB_SHARDS = 150
    private const val MORE_FREE_SHARDS = 100

    private fun hour(epoch: Long): Int = Instant.ofEpochSecond(epoch).atZone(zone).hour
    private fun s(n: Int, word: String = "sortie") = "$n $word${if (n > 1) "s" else ""}"
    private fun hours(sec: Int): String = (sec / 60).let { m -> if (m < 60) "$m min" else "${m / 60} h ${"%02d".format(m % 60)}" }
    private fun dateLabel(d: LocalDate) = "${if (d.dayOfMonth == 1) "1er" else d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, fr)}"

    /** Journée spéciale : une sortie ce jour-là (au moins [km] km si > 0). */
    private data class Event(val id: String, val title: String, val date: LocalDate, val km: Double = 0.0, val shards: Int = 50)

    /**
     * Défis d'un onglet : 0 Solo (aujourd'hui, semaine, mois), 2 Saison (saison et journées
     * spéciales du mois), 3 autres défis de saison (même route). Ceux de la route ont deux lots :
     * un gratuit, un pour le Club. L'onglet Amis n'a pas de défi calculé. Objectifs plus doux en Découverte.
     */
    fun list(tab: Int, perf: Boolean, outings: List<Outing>, claimed: Set<String>, now: LocalDate = LocalDate.now(zone)): List<Challenge> {
        val monday = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        val today = outings.filter { day(it.start) == now }
        val week = outings.filter { day(it.start) in monday..now }
        val lastWeek = outings.filter { day(it.start) in monday.minusDays(7)..monday.minusDays(1) }
        val month = outings.filter { day(it.start).let { d -> d.year == now.year && d.month == now.month } }
        val weekKey = "${now.get(IsoFields.WEEK_BASED_YEAR)}-W${now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        val monthKey = "${now.year}-${now.monthValue}"
        val monthName = now.month.getDisplayName(TextStyle.FULL, fr)
        val daysLeftWeek = ChronoUnit.DAYS.between(now, sunday).toInt()
        val weekEnds = if (daysLeftWeek == 0) "finit ce soir à minuit" else "finit dimanche 23 h 59"
        val monthEnds = now.withDayOfMonth(now.lengthOfMonth()).let { "jusqu’au ${dateLabel(it)}" }
        val out = mutableListOf<Challenge>()

        fun add(id: String, periodKey: String, period: String, kind: String, title: String, reward: Int, value: Double, goal: Double, meta: String) {
            val key = "$id:$periodKey"
            // Route de saison : le lot gratuit, et le second lot du Club.
            val shards = if (tab == SEASON_MORE) MORE_FREE_SHARDS else reward
            val club = when { tab == SEASON_MORE -> reward; tab == SEASON_FREE && period != EVENT -> CLUB_SHARDS; else -> 0 }
            out += Challenge(kind, title, "+$shards éclats", pct(value, goal), meta, id = id, key = key, shards = shards,
                done = value >= goal, claimed = key in claimed, period = period,
                clubShards = club, clubClaimed = club > 0 && "club:$key" in claimed)
        }
        /** Défi « une sortie qui remplit [ok] » : réussi dès qu'une sortie de la liste convient. */
        fun one(id: String, periodKey: String, period: String, kind: String, title: String, shards: Int, list: List<Outing>, ends: String, best: String?, ok: (Outing) -> Boolean) {
            val did = list.any(ok)
            add(id, periodKey, period, kind, title, shards, if (did) 1.0 else 0.0, 1.0,
                (if (did) "Réussi" else best ?: "Pas encore") + " · $ends")
        }

        when (tab) {
            0 -> {
                // Aujourd'hui.
                val d = now.toString()
                val todayKm = today.sumOf { it.km }
                add("jour3", d, TODAY, "Distance", "Sortie du jour : au moins 3 km", 20, todayKm, 3.0, "${Fmt.km(todayKm)} sur 3 km · finit ce soir à minuit")
                val dayMin = if (perf) 45 else 30
                val todayMin = today.sumOf { it.movingSec } / 60
                add("jourmin", d, TODAY, "Durée", "$dayMin min de sortie aujourd’hui", 20, todayMin.toDouble(), dayMin.toDouble(),
                    "$todayMin min sur $dayMin · finit ce soir à minuit")
                one("levetot", d, TODAY, "Horaire", "Lève-tôt : une sortie avant 8 h", 25, today, "finit ce soir à minuit", null) { hour(it.start) < 8 }
                one("etoiles", d, TODAY, "Horaire", "Sous les étoiles : une sortie après 20 h", 25, today, "finit ce soir à minuit", null) { hour(it.start) >= 20 }
                if (perf) {
                    val dp = today.sumOf { it.elevation }
                    add("jourdplus", d, TODAY, "Dénivelé", "Grimpette du jour : 100 m de D+", 25, dp.toDouble(), 100.0, "$dp m sur 100 m · finit ce soir à minuit")
                } else {
                    add("jourbouge", d, TODAY, "Régularité", "Bouger aujourd’hui : une sortie, peu importe la distance", 10,
                        today.size.toDouble(), 1.0, if (today.isEmpty()) "Pas encore de sortie aujourd’hui" else "Fait !")
                }

                // Cette semaine.
                if (perf) {
                    val km = week.sumOf { it.km }
                    add("sem30", weekKey, WEEK, "Distance", "30 km cette semaine", 60, km, 30.0, "${Fmt.km(km)} sur 30 km · $weekEnds")
                    val dplus = week.sumOf { it.elevation }.toDouble()
                    add("semdplus", weekKey, WEEK, "Dénivelé", "300 m de D+ cette semaine", 40, dplus, 300.0, "${Fmt.int(dplus.toInt())} m sur 300 m · $weekEnds")
                    val best = week.filter { it.km >= 5.0 }.mapNotNull { it.paceSec }.minOrNull()
                    add("allure", weekKey, WEEK, "Allure", "5 km ou plus sous 5:30 /km", 50, if (best != null && best <= 330) 1.0 else 0.0, 1.0,
                        (best?.let { "Meilleure allure sur 5 km et plus : ${Fmt.pace(it)}" } ?: "Pas encore de sortie de 5 km cette semaine") + " · $weekEnds")
                    val fast = week.filter { it.km >= 3.0 }.mapNotNull { it.paceSec }.minOrNull()
                    one("rapide", weekKey, WEEK, "Allure", "Fusée : 3 km ou plus sous 5:00 /km", 60, week, weekEnds,
                        fast?.let { "Meilleure allure sur 3 km et plus : ${Fmt.pace(it)}" }) { o -> o.km >= 3.0 && (o.paceSec ?: Int.MAX_VALUE) <= 300 }
                } else {
                    val n = week.count { it.km >= 2.0 }
                    add("sem2", weekKey, WEEK, "Régularité", "2 sorties de 2 km cette semaine", 60, n.toDouble(), 2.0,
                        "${n.coerceAtMost(2)} sortie${if (n > 1) "s" else ""} sur 2 · $weekEnds")
                    val min = week.sumOf { it.movingSec } / 60
                    add("sem60min", weekKey, WEEK, "Durée", "1 h de sortie cette semaine", 40, min.toDouble(), 60.0, "$min min sur 60 · $weekEnds")
                }
                val days = week.map { day(it.start) }.distinct().size
                val goalDays = if (perf) 4 else 3
                add("semjours", weekKey, WEEK, "Régularité", "Régulier : sortir $goalDays jours différents", 50, days.toDouble(), goalDays.toDouble(),
                    "${days.coerceAtMost(goalDays)} jour${if (days > 1) "s" else ""} sur $goalDays · $weekEnds")
                val longKm = if (perf) 15.0 else 5.0
                val longest = week.maxOfOrNull { it.km } ?: 0.0
                add("semlongue", weekKey, WEEK, "Endurance", "Sortie longue : ${Fmt.int(longKm.toInt())} km d’une traite", 50, longest, longKm,
                    "Plus longue sortie : ${Fmt.km(longest)} · $weekEnds")
                val climbGoal = if (perf) 200 else 50
                val climb = week.maxOfOrNull { it.elevation } ?: 0
                add("semgrimpeur", weekKey, WEEK, "Dénivelé", "Grimpeur : $climbGoal m de D+ sur une seule sortie", if (perf) 50 else 30,
                    climb.toDouble(), climbGoal.toDouble(), "Meilleur D+ sur une sortie : $climb m · $weekEnds")
                val sat = week.any { day(it.start).dayOfWeek == DayOfWeek.SATURDAY }
                val sun = week.any { day(it.start).dayOfWeek == DayOfWeek.SUNDAY }
                add("semweekend", weekKey, WEEK, "Régularité", "Week-end actif : une sortie samedi et une dimanche", 40,
                    (if (sat) 1.0 else 0.0) + (if (sun) 1.0 else 0.0), 2.0,
                    listOf("samedi" to sat, "dimanche" to sun).joinToString(" · ") { (n, ok) -> "$n ${if (ok) "✓" else "—"}" })
                val lastKm = lastWeek.sumOf { it.km }
                val weekKm = week.sumOf { it.km }
                if (lastKm > 0) {
                    add("semmieux", weekKey, WEEK, "Progression", "Mieux que la semaine dernière : plus de ${Fmt.km(lastKm)}", 45,
                        if (weekKm > lastKm) 1.0 else weekKm / lastKm, 1.0, "${Fmt.km(weekKm)} sur ${Fmt.km(lastKm)} · $weekEnds")
                } else {
                    add("semreprise", weekKey, WEEK, "Progression", "Reprise : une sortie après une semaine sans", 45,
                        week.size.toDouble().coerceAtMost(1.0), 1.0, if (week.isEmpty()) "Aucune sortie la semaine dernière : c’est le moment" else "Repris !")
                }

                // Ce mois-ci.
                val mkm = month.sumOf { it.km }
                if (perf) add("mois120", monthKey, MONTH, "Distance", "120 km en $monthName", 150, mkm, 120.0, "${Fmt.km(mkm)} sur 120 km · $monthEnds")
                else add("mois40", monthKey, MONTH, "Distance", "40 km en $monthName", 150, mkm, 40.0, "${Fmt.km(mkm)} sur 40 km · $monthEnds")
                val mn = month.size
                val mnGoal = if (perf) 12 else 6
                add("moissorties", monthKey, MONTH, "Régularité", "$mnGoal sorties en $monthName", 120, mn.toDouble(), mnGoal.toDouble(),
                    "${s(mn.coerceAtMost(mnGoal))} sur $mnGoal · $monthEnds")
                val mdp = month.sumOf { it.elevation }
                val mdpGoal = if (perf) 1500 else 300
                add("moisdplus", monthKey, MONTH, "Dénivelé", "${Fmt.int(mdpGoal)} m de D+ en $monthName", 120, mdp.toDouble(), mdpGoal.toDouble(),
                    "${Fmt.int(mdp)} m sur ${Fmt.int(mdpGoal)} m · $monthEnds")
                val msec = month.sumOf { it.movingSec }
                val mh = if (perf) 10 else 4
                add("moisheures", monthKey, MONTH, "Durée", "$mh h de sortie en $monthName", 120, msec / 3600.0, mh.toDouble(), "${hours(msec)} sur $mh h · $monthEnds")
                val semi = if (perf) 21.0 else 10.0
                val mlong = month.maxOfOrNull { it.km } ?: 0.0
                add("moislongue", monthKey, MONTH, "Endurance", if (perf) "Semi du mois : 21 km d’une traite" else "10 km d’une traite", 150, mlong, semi,
                    "Plus longue sortie : ${Fmt.km(mlong)} · $monthEnds")
                val wd = month.map { day(it.start).dayOfWeek }.distinct().size
                val wdGoal = if (perf) 7 else 4
                add("moisjours", monthKey, MONTH, "Variété",
                    if (perf) "Toute la semaine : sortir un lundi, un mardi… jusqu’au dimanche" else "4 jours de la semaine différents (lundi, mardi…)",
                    100, wd.toDouble(), wdGoal.toDouble(),
                    "${wd.coerceAtMost(wdGoal)} jour${if (wd > 1) "s" else ""} sur $wdGoal : " +
                        DayOfWeek.entries.joinToString("") { dw -> if (month.any { day(it.start).dayOfWeek == dw }) dw.getDisplayName(TextStyle.NARROW, fr) else "·" })
                val mw = month.map { day(it.start).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }.distinct().size
                add("moissemaines", monthKey, MONTH, "Régularité", "Chaque semaine : sortir 4 semaines différentes du mois", 100, mw.toDouble(), 4.0,
                    "${mw.coerceAtMost(4)} semaine${if (mw > 1) "s" else ""} sur 4 · $monthEnds")
                val early = month.count { hour(it.start) < 8 }
                val earlyGoal = if (perf) 5 else 2
                add("moisleve", monthKey, MONTH, "Horaire", "Matinal : ${s(earlyGoal)} avant 8 h", 80, early.toDouble(), earlyGoal.toDouble(),
                    "${s(early.coerceAtMost(earlyGoal))} sur $earlyGoal · $monthEnds")
            }
            2 -> {
                val se = season(now)
                val inSeason = outings.filter { day(it.start) in se.from..se.to }
                val km = inSeason.sumOf { it.km }
                val goal = if (perf) 300.0 else 150.0
                val weekN = (ChronoUnit.DAYS.between(se.from, now) / 7 + 1).toInt()
                val until = "jusqu’au ${dateLabel(se.to)}"
                val sp = "Saison ${se.name} · semaine $weekN sur ${se.weeks}"
                add("saison", se.key, sp, "Distance", "${Fmt.int(goal.toInt())} km cette saison", 300, km, goal,
                    "${Fmt.km(km)} sur ${Fmt.int(goal.toInt())} km · $until")
                val runs = inSeason.count { it.km >= 2.0 }
                val g = if (perf) 30.0 else 15.0
                add("saisonsorties", se.key, sp, "Régularité", "${g.toInt()} sorties cette saison", 150, runs.toDouble(), g, "${s(runs)} sur ${g.toInt()} · $until")
                val dp = inSeason.sumOf { it.elevation }
                val dpGoal = if (perf) 4000 else 1000
                add("saisondplus", se.key, sp, "Dénivelé", "${Fmt.int(dpGoal)} m de D+ cette saison", 250, dp.toDouble(), dpGoal.toDouble(),
                    "${Fmt.int(dp)} m sur ${Fmt.int(dpGoal)} m · $until")
                val sec = inSeason.sumOf { it.movingSec }
                val h = if (perf) 40 else 15
                add("saisonheures", se.key, sp, "Durée", "$h h de sortie cette saison", 250, sec / 3600.0, h.toDouble(), "${hours(sec)} sur $h h · $until")
                val lk = if (perf) 30.0 else 12.0
                val longest = inSeason.maxOfOrNull { it.km } ?: 0.0
                add("saisonlongue", se.key, sp, "Endurance", "Grande sortie : ${Fmt.int(lk.toInt())} km d’une traite", 300, longest, lk,
                    "Plus longue sortie : ${Fmt.km(longest)} · $until")
                val wk = inSeason.map { day(it.start).let { d -> d.get(IsoFields.WEEK_BASED_YEAR) * 100 + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) } }.distinct().size
                val wkGoal = if (perf) 10 else 6
                add("saisonfidele", se.key, sp, "Régularité", "Fidèle : $wkGoal semaines avec au moins une sortie", 250, wk.toDouble(), wkGoal.toDouble(),
                    "$wk semaine${if (wk > 1) "s" else ""} sur $wkGoal · $until")
                val early = inSeason.count { hour(it.start) < 8 }
                val eGoal = if (perf) 10 else 5
                add("saisonleve", se.key, sp, "Horaire", "Lève-tôt de saison : ${s(eGoal)} avant 8 h", 200, early.toDouble(), eGoal.toDouble(),
                    "${s(early.coerceAtMost(eGoal))} sur $eGoal · $until")
                val wkend = inSeason.count { day(it.start).dayOfWeek.let { w -> w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY } }
                val weGoal = if (perf) 12 else 6
                add("saisonweekend", se.key, sp, "Régularité", "Roi du week-end : ${s(weGoal)} le samedi ou le dimanche", 200, wkend.toDouble(), weGoal.toDouble(),
                    "${s(wkend.coerceAtMost(weGoal))} sur $weGoal · $until")
                if (perf) {
                    val best = inSeason.filter { it.km >= 10.0 }.mapNotNull { it.paceSec }.minOrNull()
                    one("saisonallure", se.key, sp, "Allure", "Chrono de saison : 10 km ou plus sous 5:15 /km", 250, inSeason, until,
                        best?.let { "Meilleure allure sur 10 km et plus : ${Fmt.pace(it)}" }) { o -> o.km >= 10.0 && (o.paceSec ?: Int.MAX_VALUE) <= 315 }
                }
                events(now).forEach { e ->
                    val kmThatDay = outings.filter { day(it.start) == e.date }.sumOf { it.km }
                    val did = if (e.km > 0) kmThatDay >= e.km else kmThatDay > 0
                    val date = dateLabel(e.date)
                    val need = if (e.km > 0) "${Fmt.int(e.km.toInt())} km ce jour-là" else "une sortie ce jour-là suffit"
                    val meta = when {
                        did -> "Réussi le $date"
                        now.isAfter(e.date) -> "C’était le $date"
                        now == e.date -> "C’est aujourd’hui : $need" + if (e.km > 0) " (${Fmt.km(kmThatDay)} pour l’instant)" else ""
                        now.plusDays(1) == e.date -> "C’est demain : $need"
                        else -> "Dans ${ChronoUnit.DAYS.between(now, e.date)} jours : $need"
                    }
                    add(e.id, e.date.toString(), EVENT, "Événement", e.title, e.shards, if (did) 1.0 else 0.0, 1.0, meta)
                }
            }
            3 -> {
                val se = season(now)
                val inSeason = outings.filter { day(it.start) in se.from..se.to }
                val until = "jusqu’au ${dateLabel(se.to)}"
                /** Lundi de la semaine d'une sortie. */
                fun mondayOf(o: Outing) = day(o.start).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                /** Défi « [goal] fois » : une unité par sortie, semaine… comptée. */
                fun times(id: String, kind: String, title: String, shards: Int, n: Int, goal: Int, unit: String = "sortie") =
                    add(id, se.key, SEASON, kind, title, shards, n.toDouble(), goal.toDouble(), "${s(n.coerceAtMost(goal), unit)} sur $goal · $until")

                val weekendGoal = if (perf) 30 else 15
                val weekend = inSeason.filter { day(it.start).dayOfWeek >= DayOfWeek.SATURDAY }
                    .groupBy { mondayOf(it) }.values.maxOfOrNull { l -> l.sumOf { it.km } } ?: 0.0
                add("passeweekend", se.key, SEASON, "Distance", "Week-end XXL : $weekendGoal km sur un même week-end", 350, weekend, weekendGoal.toDouble(),
                    "${Fmt.km(weekend)} sur $weekendGoal km · $until")
                val dayGoal = if (perf) 5 else 4
                val bestDays = inSeason.groupBy { mondayOf(it) }.values.maxOfOrNull { l -> l.map { day(it.start) }.distinct().size } ?: 0
                times("passesemaine", "Régularité", "Semaine pleine : sortir $dayGoal jours dans la même semaine", 300, bestDays, dayGoal, "jour")
                val climb = if (perf) 400 else 150
                val climbs = if (perf) 5 else 3
                times("passemontagne", "Dénivelé", "Montagnard : $climbs sorties à $climb m de D+ ou plus", 350, inSeason.count { it.elevation >= climb }, climbs)
                val longMin = if (perf) 150 else 90
                val best = inSeason.maxOfOrNull { it.movingSec } ?: 0
                add("passelongcours", se.key, SEASON, "Durée", "Au long cours : une sortie de ${hours(longMin * 60)}", 300, best / 60.0, longMin.toDouble(),
                    "${hours(best)} sur ${hours(longMin * 60)} · $until")
                val bigKm = if (perf) 15 else 8
                times("passegrandes", "Endurance", "Cinq grandes sorties : 5 fois $bigKm km ou plus", 400, inSeason.count { it.km >= bigKm }, 5)
                // Plus longue suite de semaines avec au moins une sortie.
                val mondays = inSeason.map { mondayOf(it) }.toSet()
                val streak = mondays.filter { it.minusWeeks(1) !in mondays }
                    .maxOfOrNull { first -> generateSequence(first) { it.plusWeeks(1) }.takeWhile { it in mondays }.count() } ?: 0
                times("passesanspause", "Régularité", "Sans pause : ${if (perf) 8 else 4} semaines d’affilée", 400, streak, if (perf) 8 else 4, "semaine")
                val nightGoal = if (perf) 10 else 5
                times("passenuit", "Horaire", "Oiseau de nuit : $nightGoal sorties après 20 h", 300, inSeason.count { hour(it.start) >= 20 }, nightGoal)
                val monthGoal = if (perf) 150 else 60
                val bestMonth = inSeason.groupBy { day(it.start).monthValue }.values.maxOfOrNull { l -> l.sumOf { it.km } } ?: 0.0
                add("passemois", se.key, SEASON, "Distance", "Grand mois : $monthGoal km dans le même mois", 400, bestMonth, monthGoal.toDouble(),
                    "${Fmt.km(bestMonth)} sur $monthGoal km · $until")
                if (perf) {
                    val pace = inSeason.filter { it.km >= 21.0 }.mapNotNull { it.paceSec }.minOrNull()
                    one("passesemi", se.key, SEASON, "Allure", "Semi rapide : 21 km ou plus sous 5:45 /km", 400, inSeason, until,
                        pace?.let { "Meilleure allure sur 21 km et plus : ${Fmt.pace(it)}" }) { o -> o.km >= 21.0 && (o.paceSec ?: Int.MAX_VALUE) <= 345 }
                }
            }
        }
        return out
    }

    /** Défis de la route de saison (sans les journées spéciales), à la date [now]. */
    fun road(perf: Boolean, outings: List<Outing>, claimed: Set<String>, now: LocalDate = LocalDate.now(zone)): List<Challenge> =
        list(SEASON_FREE, perf, outings, claimed, now).filter { it.period != EVENT } + list(SEASON_MORE, perf, outings, claimed, now)

    /**
     * Compagnon de la saison précédente, si sa route a été finie (dans l'un des deux modes) : il reste
     * à accueillir pendant toute la saison suivante, même si la dernière sortie est arrivée le dernier soir.
     */
    fun lastSeasonCompanion(outings: List<Outing>, now: LocalDate = LocalDate.now(zone)): Species? {
        val end = season(now).from.minusDays(1)
        val before = season(end)
        if (outings.none { day(it.start) in before.from..before.to }) return null
        return before.companion.takeIf { listOf(false, true).any { perf -> road(perf, outings, emptySet(), end).all { it.done } } }
    }

    /** Journées spéciales du mois en cours. */
    private fun events(now: LocalDate): List<Event> {
        val y = now.year
        fun d(m: Int, day: Int) = LocalDate.of(y, m, day)
        return when (now.monthValue) {
            1 -> listOf(Event("nouvelan", "Première sortie de l’année : 1er janvier", d(1, 1), shards = 60),
                Event("galette", "Sortie de l’Épiphanie : 5 km le 6 janvier", d(1, 6), 5.0))
            2 -> listOf(Event("amoureux", "Course des amoureux : 14 février", d(2, 14)),
                Event("finfevrier", "Fin février : 5 km le dernier jour du mois", d(2, 1).withDayOfMonth(d(2, 1).lengthOfMonth()), 5.0))
            3 -> listOf(Event("printemps", "Premier jour du printemps : 20 mars", d(3, 20)))
            4 -> listOf(Event("poisson", "Poisson d’avril : une sortie le 1er avril", d(4, 1)),
                Event("terre", "Jour de la Terre : 5 km le 22 avril", d(4, 22), 5.0))
            5 -> listOf(Event("muguet", "Sortie du muguet : 1er mai", d(5, 1)),
                Event("course", "Journée mondiale de la course : 10 km", d(5, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.WEDNESDAY)), 10.0, 80))
            6 -> listOf(Event("ete", "Jour le plus long : 21 juin", d(6, 21)),
                Event("musique", "Fête de la musique : 5 km le 21 juin", d(6, 21), 5.0, 60))
            7 -> listOf(Event("feux", "Feu d’artifice : une sortie le 14 juillet", d(7, 14)))
            8 -> listOf(Event("aout", "Plein été : 8 km le 15 août", d(8, 15), 8.0, 60))
            9 -> listOf(Event("rentree", "Sortie de la rentrée : 1er septembre", d(9, 1)),
                Event("automne", "Premier jour de l’automne : 22 septembre", d(9, 22)))
            10 -> listOf(Event("halloween", "Course d’Halloween : 31 octobre", d(10, 31), shards = 60))
            11 -> listOf(Event("novembre", "Sortie du 11 novembre : 11 km", d(11, 11), 11.0, 80))
            12 -> listOf(Event("nuit", "Nuit la plus longue : 21 décembre", d(12, 21)),
                Event("noel", "Sortie de Noël : 5 km le 25 décembre", d(12, 25), 5.0, 60),
                Event("reveillon", "Dernière sortie de l’année : 31 décembre", d(12, 31), shards = 60))
            else -> emptyList()
        }
    }

    /** Défis Solo et Saison, pour le récapitulatif d'après course. */
    fun all(perf: Boolean, outings: List<Outing>, claimed: Set<String>): List<Challenge> =
        list(SOLO, perf, outings, claimed) + list(SEASON_FREE, perf, outings, claimed) + list(SEASON_MORE, perf, outings, claimed)

    /** Un défi Solo dont les éclats ont été récupérés, avec le libellé de sa période. */
    data class Achieved(val challenge: Challenge, val period: String, val current: Boolean)

    /** Au-delà, les défis du jour ne sont plus sauvegardés sur le serveur (Progress.kt). */
    private const val DAYS_KEPT = 40L

    /**
     * Défis Solo récupérés, du plus récent au plus ancien : la période en cours, puis les passées.
     * Seules les clés « id:période » sont enregistrées ; le titre est retrouvé en recalculant les
     * défis au dernier jour de leur période.
     */
    fun achieved(perf: Boolean, outings: List<Outing>, claimed: Set<String>, now: LocalDate = LocalDate.now(zone)): List<Achieved> {
        data class Span(val from: LocalDate, val to: LocalDate, val label: String)

        fun span(period: String): Span? = runCatching {
            val week = Regex("""(\d+)-W(\d+)""").matchEntire(period)
            val month = Regex("""(\d+)-(\d{1,2})""").matchEntire(period)
            when {
                week != null -> {
                    // Le 4 janvier est toujours dans la semaine 1.
                    val monday = LocalDate.of(week.groupValues[1].toInt(), 1, 4)
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(week.groupValues[2].toLong() - 1)
                    val sunday = monday.plusDays(6)
                    Span(monday, sunday, if (now in monday..sunday) WEEK else "Semaine du ${dateLabel(monday)}")
                }
                month != null -> {
                    val first = LocalDate.of(month.groupValues[1].toInt(), month.groupValues[2].toInt(), 1)
                    val last = first.plusMonths(1).minusDays(1)
                    val name = first.month.getDisplayName(TextStyle.FULL, fr).replaceFirstChar { it.titlecase(fr) }
                    Span(first, last, if (now in first..last) MONTH else "$name ${first.year}")
                }
                else -> LocalDate.parse(period).let { d -> Span(d, d, if (d == now) TODAY else "Le ${dateLabel(d)}") }
            }
        }.getOrNull()

        return claimed.filter { !it.startsWith("saison") && !it.startsWith("passe") && !Club.owns(it) }
            .groupBy({ it.substringAfterLast(':') }, { it })
            .mapNotNull { (period, keys) -> span(period)?.let { it to keys.toSet() } }
            .filter { (sp, _) -> sp.to >= now.minusDays(if (sp.from == sp.to) DAYS_KEPT else 366L) }
            .sortedWith(compareByDescending<Pair<Span, Set<String>>> { it.first.to }.thenByDescending { it.first.from })
            .flatMap { (sp, keys) ->
                // La semaine d'avant sert au défi « Mieux que la semaine dernière ».
                val near = outings.filter { day(it.start) in sp.from.minusDays(7)..sp.to }
                // Le mode a pu changer depuis : à défaut, on cherche le défi dans l'autre mode.
                (list(SOLO, perf, near, claimed, sp.to) + list(SOLO, !perf, near, claimed, sp.to))
                    .filter { it.key in keys }.sortedByDescending { it.done }.distinctBy { it.key }
                    .map { c ->
                        val current = now in sp.from..sp.to
                        // « aujourd’hui » ou « cette semaine » serait faux sous une période passée.
                        val title = if (current) c.title else c.title.replace(" aujourd’hui", "").replace(" cette semaine", "")
                        Achieved(c.copy(title = title), sp.label, current)
                    }
            }
            .let { all -> all.filter { it.current }.sortedBy { listOf(TODAY, WEEK, MONTH).indexOf(it.period) } + all.filter { !it.current } }
    }
}
