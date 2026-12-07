package com.evolutechs.kilomorph.data

/** Une ligne du récapitulatif d'après course. [up] : progrès notable (mis en valeur). */
data class RecapLine(val title: String, val detail: String, val up: Boolean)

/** Ce qu'une course a changé : niveau, jauges, défis. Les badges sont gérés à part. */
class RunRecap(run: WalkRun, perf: Boolean) {
    val kmAfter = run.kmBefore + run.km
    val levelBefore = Progression.levelForKm(run.kmBefore)
    val levelAfter = Progression.levelForKm(kmAfter)
    /** Écart avec la course précédente (avant plafonnement à 0-100 %), null pour la 1re course. */
    val gaugeDelta: Gauges? = if (run.run != null && run.previous != null) GaugeRules.delta(run.previous, run.run) else null
    val levelProgressBefore = if (levelAfter > levelBefore) 0f else Progression.levelProgress(run.kmBefore)
    val levelProgressAfter = Progression.levelProgress(kmAfter)
    val kmToNextLevel = Progression.kmForLevel(levelAfter + 1) - kmAfter

    val challenges: List<RecapLine>

    init {
        val wb = run.weekBefore
        val wa = run.weekBefore + run.km
        val lines = mutableListOf<RecapLine>()
        // Ligue : changement de place.
        val rb = Demo.leagueRank(wb)
        val ra = Demo.leagueRank(wa)
        fun place(r: Int) = if (r == 1) "1re" else "${r}e"
        val passed = Demo.league.filter { it.second > wb && it.second <= wa }.map { it.first }
        lines += if (ra < rb) {
            RecapLine(
                "Ligue ${Demo.LEAGUE_NAME} : ${place(rb)} → ${place(ra)} place",
                "Tu passes devant ${passed.joinToString(" et ")}." + if (ra == 1) " Tu mènes la ligue !" else "",
                true,
            )
        } else {
            val ahead = Demo.league.filter { it.second > wa }.minByOrNull { it.second }
            RecapLine(
                "Ligue ${Demo.LEAGUE_NAME} : ${place(ra)} place",
                ahead?.let { "Encore ${Fmt.km(it.second - wa)} pour passer devant ${it.first}." } ?: "Tu restes en tête.",
                false,
            )
        }
        // Défi de la semaine (30 km en mode Performance, sinon 2 sorties).
        if (perf) {
            val pb = (wb / 30.0 * 100).toInt().coerceAtMost(100)
            val pa = (wa / 30.0 * 100).toInt().coerceAtMost(100)
            lines += if (pb < 100 && pa >= 100) RecapLine("Défi de la semaine réussi : 30 km", "+60 éclats gagnés.", true)
            else RecapLine("Défi de la semaine : $pb % → $pa %", "${Fmt.km(wa)} sur 30.", pa > pb)
        } else {
            lines += RecapLine("Défi de la semaine réussi : 2 sorties", "+60 éclats gagnés.", true)
        }
        // Duel contre Malik.
        lines += if (wb <= Demo.MALIK_KM && wa > Demo.MALIK_KM) {
            RecapLine("Duel : tu passes devant Malik", "Toi ${Fmt.km(wa)} · Malik ${Fmt.km(Demo.MALIK_KM)}.", true)
        } else if (wa > Demo.MALIK_KM) {
            RecapLine("Duel contre Malik : tu creuses l’écart", "${Fmt.km(wa - Demo.MALIK_KM)} d’avance.", true)
        } else {
            RecapLine("Duel contre Malik", "Encore ${Fmt.km(Demo.MALIK_KM - wa)} pour passer devant.", false)
        }
        challenges = lines
    }
}
