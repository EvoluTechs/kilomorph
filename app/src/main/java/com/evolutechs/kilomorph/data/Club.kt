package com.evolutechs.kilomorph.data

import java.time.LocalDate

/**
 * Kilomorph Club (abonnement) : ce qu'il contient, ses objets et ses clés d'enregistrement.
 *
 * Règle à garder : on fait payer du contenu de jeu, jamais l'accès aux sorties Strava, aux
 * statistiques, à l'historique ni aux défis (politique d'API Strava, § 5.8). Tous les défis sont
 * ouverts à tous ; le Club ajoute un second lot.
 *
 * Tout ce que le Club et les Expéditions enregistrent tient dans l'ensemble « challenges_claimed »,
 * déjà sauvegardé sur le serveur (Progress.kt) : pas de mise à jour du serveur à faire.
 */
object Club {
    const val NAME = "Kilomorph Club"
    const val MONTHLY = "4,99 €"
    const val YEARLY = "34,99 €"
    const val MONTHLY_SHARDS = 300
    /** Semaines manquées pardonnées par mois. */
    const val JOKERS_PER_MONTH = 2

    /** Objets du Club : gagnés en récupérant ce nombre de lots Club dans la saison, puis gardés pour toujours. */
    val objects: List<Pair<Int, String>> = listOf(2 to "hat_noel", 5 to "ile_volcan", 8 to "hat_couronne_givre", 12 to "ile_aurore")

    private const val LOT = "club:"
    private const val MONTH = "clubmois:"
    private const val EXP_ON = "expon:"
    private const val EXP_DONE = "expdone:"
    private const val JOKER = "joker:s"

    /** Clés qui ne sont pas des défis. */
    fun owns(key: String): Boolean = listOf(LOT, MONTH, EXP_ON, EXP_DONE, JOKER).any { key.startsWith(it) }

    fun lotKey(c: Challenge) = LOT + c.key
    fun monthKey(d: LocalDate = LocalDate.now()) = "$MONTH${d.year}-${d.monthValue}"
    /** Lots Club récupérés pendant la saison [seasonKey]. */
    fun lots(claimed: Set<String>, seasonKey: String): Int = claimed.count { it.startsWith(LOT) && it.endsWith(":$seasonKey") }

    // L'identifiant vient en dernier : Progress.kt lit une année dans ce qui suit le dernier « : ».
    fun startKey(e: Expedition, at: Long) = "$EXP_ON$at:${e.id}"
    fun doneKey(e: Expedition) = EXP_DONE + e.id
    fun isStart(key: String) = key.startsWith(EXP_ON)

    /** Dernière Expédition commencée et pas encore terminée : elle et son départ. */
    fun started(claimed: Set<String>): Pair<Expedition, Long>? = claimed.filter { isStart(it) }.mapNotNull { k ->
        val parts = k.removePrefix(EXP_ON).split(':')
        val e = Expedition.byId(parts.getOrNull(1)) ?: return@mapNotNull null
        val at = parts[0].toLongOrNull() ?: return@mapNotNull null
        if (doneKey(e) in claimed) null else e to at
    }.maxByOrNull { it.second }

    // Joker de série.
    fun jokerWeeks(claimed: Set<String>): Set<Long> = claimed.mapNotNull { if (it.startsWith(JOKER)) it.removePrefix(JOKER).toLongOrNull() else null }.toSet()
    fun jokerKey(week: Long) = JOKER + week

    /**
     * Semaines manquées à pardonner maintenant : entre deux semaines courues, dans les 8 dernières
     * semaines, au plus [JOKERS_PER_MONTH] par mois. Un trou trop long pour être comblé en entier
     * n'use aucun joker. Semaines numérotées par [Weeks.weekIndex].
     */
    fun newJokers(runWeeks: Set<Long>, used: Set<Long>, thisWeek: Long): Set<Long> {
        val out = mutableSetOf<Long>()
        fun month(w: Long) = Weeks.monday(w).let { it.year * 12 + it.monthValue }
        var w = thisWeek - 1
        while (w >= thisWeek - 8) {
            if (w in runWeeks || w in used) { w--; continue }
            // Trou de [from] à [w] : comblé seulement si une semaine courue le précède.
            var from = w
            while (from - 1 !in runWeeks && from - 1 !in used && from > thisWeek - 9) from--
            if (from - 1 !in runWeeks && from - 1 !in used) break
            val gap = (from..w).toSet()
            val fits = (used + out + gap).groupBy { month(it) }.all { (m, l) -> l.size <= JOKERS_PER_MONTH || gap.none { month(it) == m } }
            if (!fits) break
            out += gap
            w = from - 1
        }
        return out
    }
}
