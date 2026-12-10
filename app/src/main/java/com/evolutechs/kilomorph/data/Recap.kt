package com.evolutechs.kilomorph.data

/** Une ligne du récapitulatif d'après course. [up] : progrès notable (mis en valeur). */
data class RecapLine(val title: String, val detail: String, val up: Boolean)

/** Ce qu'une course a changé : niveau, jauges, défis. Les badges sont gérés à part. */
class RunRecap(run: WalkRun, @Suppress("UNUSED_PARAMETER") perf: Boolean) {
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
        // Défis : réussis grâce à cette course, sinon ceux qui ont avancé (3 lignes au plus).
        val before = run.challengesBefore.associateBy { it.key }
        val lines = mutableListOf<RecapLine>()
        for (c in run.challengesAfter) {
            val b = before[c.key]
            when {
                c.done && b?.done != true ->
                    lines += RecapLine("Défi réussi : ${c.title}", "+${c.shards} éclats à récupérer dans l’onglet Défis.", true)
                b != null && c.pct > b.pct && !c.done ->
                    lines += RecapLine("${c.kind} : ${c.title}", "${b.pct} % → ${c.pct} % · ${c.meta}", true)
            }
        }
        if (lines.isEmpty()) {
            run.challengesAfter.firstOrNull { !it.done }?.let { lines += RecapLine("${it.kind} : ${it.title}", it.meta, false) }
        }
        challenges = lines.sortedByDescending { it.title.startsWith("Défi réussi") }.take(4)
    }
}
