package com.evolutechs.kilomorph.widget

import android.content.Context
import com.evolutechs.kilomorph.BuildConfig
import com.evolutechs.kilomorph.data.Challenge
import com.evolutechs.kilomorph.data.Challenges
import com.evolutechs.kilomorph.data.CosmeticSlot
import com.evolutechs.kilomorph.data.Cosmetics
import com.evolutechs.kilomorph.data.Demo
import com.evolutechs.kilomorph.data.GaugeRules
import com.evolutechs.kilomorph.data.Outing
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.data.RunMetrics
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.data.StravaStore
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.gl.Look
import com.evolutechs.kilomorph.ui.components.moodFor

/** Textes et avancement montrés par le widget ; [pct] null : pas de barre. */
data class WidgetText(val label: String, val title: String, val pct: Int?, val meta: String)

/**
 * Ce que le widget montre de la partie, relu dans les préférences : il est mis à jour sans que
 * l'app soit ouverte, donc sans [com.evolutechs.kilomorph.data.AppState] (mêmes règles que lui).
 */
class WidgetGame(
    val species: Species,
    val look: Look,
    val mood: Expression,
    /** Niveau du compagnon ; null tant que la partie n'est pas commencée. */
    val level: Int?,
    val text: WidgetText,
    /** Des données Strava sont affichées : le logo « Powered by Strava » les accompagne. */
    val strava: Boolean,
) {
    companion object {
        fun read(ctx: Context): WidgetGame {
            val p = ctx.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)
            val species = Species.fromId(p.getString("species", null))
            val god = p.getBoolean("god_mode", false)
            val owned = p.getStringSet("owned", emptySet())!!.toSet()
            fun worn(slot: CosmeticSlot): String? =
                p.getString("eq_" + slot.name, null)?.takeIf { id -> god || id in owned || Cosmetics.byId(id) == null }
            val look = Look(worn(CosmeticSlot.CHAPEAU), worn(CosmeticSlot.ILE), null, worn(CosmeticSlot.FAMILIER), worn(CosmeticSlot.DECO))

            val status = p.getString("strava", null)
            val real = status == "AUTHORIZED" && StravaStore.connected(p)
            val demo = status == "DEMO" && BuildConfig.DEBUG && p.getBoolean("debug_demo", false)
            if (species == null || !(real || demo)) {
                val text = if (species == null) WidgetText("Kilomorph", "Choisis ton compagnon", null, "Touche pour commencer")
                else WidgetText("Kilomorph", "Relie Strava pour avancer", null, "Touche pour te connecter")
                return WidgetGame(species ?: Species.COUREUSE_ROUTE, look, Expression.JOIE, null, text, strava = false)
            }

            val now = System.currentTimeMillis() / 1000
            val strava = if (real) StravaStore.runs(p).filter { it.counted } else emptyList()
            // Courses générées (GOD mode) ou de démonstration.
            val made = if (demo || god) p.getString("demo_runs3", "")!!.split(',').mapNotNull { RunMetrics.decode(it) } else emptyList()
            val times = p.getString("demo_times", "")!!.split(',').mapNotNull { it.toLongOrNull() }
            val outings = (if (real) strava.map { Outing(it.start, it.gameKm, it.elevation, it.movingSec, it.running) } else Demo.baseOutings(now)) +
                made.mapIndexed { i, r -> Outing(times.getOrNull(i) ?: now, r.km, r.elevation, (r.paceSec * r.km).toInt(), true) }
            val totalKm = (if (real) strava.sumOf { it.gameKm } else Demo.totalKm) + made.sumOf { it.km } +
                (p.getString("demo_offset_km", null)?.toDoubleOrNull() ?: 0.0)
            val gauges = GaugeRules.current(strava.filter { it.running }.map { it.metrics } + made)
            val claimed = p.getStringSet("challenges_claimed", emptySet())!!.toSet()
            val solo = Challenges.list(Challenges.SOLO, p.getBoolean("perf", false), outings, claimed)
            return WidgetGame(species, look, moodFor(gauges), Progression.levelForKm(totalKm), textFor(solo), strava = real)
        }

        /**
         * Le défi de la semaine, celui de l'accueil. Une fois ses éclats récupérés, le défi de la semaine
         * puis du mois le plus avancé qui reste à réussir ou à récupérer.
         */
        private fun textFor(solo: List<Challenge>): WidgetText {
            val week = solo.filter { it.period == Challenges.WEEK }
            val month = solo.filter { it.period == Challenges.MONTH }
            fun best(list: List<Challenge>) = list.filter { !it.claimed }.maxByOrNull { it.pct }
            val c = week.firstOrNull()?.takeIf { !it.claimed } ?: best(week) ?: best(month)
                ?: return WidgetText("Bravo !", "Tous tes défis sont réussis", 100, "Rendez-vous le mois prochain")
            val weekly = c.period == Challenges.WEEK
            // « cette semaine » est déjà dans l'intitulé.
            val title = if (weekly) c.title.replace(" cette semaine", "") else c.title
            if (c.done) return WidgetText("Défi réussi !", title, 100, "${c.reward} à récupérer")
            // L'échéance reste dans l'app : ici, seulement où on en est.
            val parts = c.meta.split(" · ")
            val meta = parts.dropLastWhile { parts.size > 1 && (it.startsWith("finit ") || it.startsWith("jusqu’au ")) }.joinToString(" · ")
            return WidgetText(if (weekly) "Défi de la semaine" else "Défi du mois", title, c.pct, meta)
        }
    }
}
