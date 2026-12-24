package com.evolutechs.kilomorph.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Bilan d'une semaine (lundi à dimanche), pour l'image à partager : km, sorties, jours actifs et
 * défis Solo du jour et de la semaine réussis.
 */
data class WeekRecap(
    val monday: LocalDate,
    val km: Double,
    val outings: Int,
    /** Jours avec au moins une sortie, du lundi au dimanche. */
    val days: List<Boolean>,
    val challenges: Int,
    /** Noms courts des défis de la semaine réussis, du mieux payé au moins bien payé. */
    val names: List<String>,
    /** Une marche ou une rando est comptée (à moitié, comme partout dans l'app). */
    val walks: Boolean,
    /** Des courses du GOD mode sont comptées : l'image doit le dire. */
    val generated: Boolean,
) {
    val empty: Boolean get() = outings == 0

    /** « du 21 au 27 décembre », « du 28 décembre au 3 janvier ». */
    val label: String
        get() {
            val end = monday.plusDays(6)
            val from = if (monday.month == end.month) number(monday) else "${number(monday)} ${month(monday)}"
            return "du $from au ${number(end)} ${month(end)}"
        }

    /** Noms à écrire sur l'image ; sans les km, ceux qui contiennent un chiffre disparaissent aussi. */
    fun shownNames(withKm: Boolean): List<String> = if (withKm) names else names.filter { n -> n.none { it.isDigit() } }

    companion object {
        /**
         * Les km peuvent figurer sur l'image, et le joueur peut les masquer. Strava réserve les
         * données d'un athlète à lui-même et ne dit rien d'une image qu'il partage de sa main : si
         * Strava le refuse, passer à false retire les km et le bouton.
         */
        const val KM_ALLOWED = true

        private fun number(d: LocalDate) = if (d.dayOfMonth == 1) "1er" else "${d.dayOfMonth}"
        private fun month(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL, Locale.FRANCE)

        fun mondayOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        /** [generatedAt] : dates (epoch) des courses générées par le GOD mode. */
        fun of(
            monday: LocalDate, perf: Boolean, outings: List<Outing>, claimed: Set<String>,
            generatedAt: List<Long> = emptyList(), today: LocalDate = LocalDate.now(),
        ): WeekRecap {
            fun day(epoch: Long) = Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault()).toLocalDate()
            val end = minOf(monday.plusDays(6), today)
            val week = outings.filter { day(it.start) in monday..end }
            val active = week.map { day(it.start) }.toSet()
            // Les défis sont recalculés comme au dernier jour de la semaine, et jour par jour.
            val weekly = Challenges.list(Challenges.SOLO, perf, outings, claimed, end)
                .filter { it.period == Challenges.WEEK && it.done }.sortedByDescending { it.shards }
            val daily = active.sumOf { d ->
                Challenges.list(Challenges.SOLO, perf, outings, claimed, d).count { it.period == Challenges.TODAY && it.done }
            }
            return WeekRecap(
                monday, week.sumOf { it.km }, week.size, (0L..6L).map { monday.plusDays(it) in active },
                weekly.size + daily, weekly.map { it.title.replace(" cette semaine", "").substringBefore(" :") },
                week.any { !it.running }, generatedAt.any { day(it) in monday..end },
            )
        }
    }
}
