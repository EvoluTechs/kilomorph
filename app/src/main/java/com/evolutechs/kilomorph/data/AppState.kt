package com.evolutechs.kilomorph.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.evolutechs.kilomorph.BuildConfig

enum class StravaStatus { NONE, DEMO, AUTHORIZED }

/** Une course à rejouer en balade 3D : distance, XP gagnés, km au total et sur la semaine avant la course. */
data class WalkRun(val km: Double, val xp: Int, val kmBefore: Double, val weekBefore: Double)

const val DEMO_RUN_KM = 10.0

/** État de l'app, sauvegardé dans les préférences du téléphone. */
class AppState(context: Context) {
    private val prefs = context.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)

    var species by mutableStateOf(Species.fromId(prefs.getString("species", null)))
        private set
    var strava by mutableStateOf(
        runCatching { StravaStatus.valueOf(prefs.getString("strava", "NONE")!!) }.getOrDefault(StravaStatus.NONE)
    )
        private set
    var performanceMode by mutableStateOf(prefs.getBoolean("perf", false))
        private set
    var onboardingStep by mutableStateOf(if (species == null) 0 else 2)

    val onboarded: Boolean get() = species != null && strava != StravaStatus.NONE

    // Progression : données de démo en attendant le serveur et l'import Strava.
    /** Courses simulées par les boutons du mode démo (distances en km). */
    var demoRuns by mutableStateOf(loadDemoRuns())
        private set
    val demoExtraKm: Double get() = demoRuns.sum()
    val totalKm: Double get() = Demo.totalKm + demoExtraKm
    val weekKm: Double get() = Demo.weekKm + demoExtraKm
    val lastActivity: Activity
        get() = demoRuns.lastOrNull()?.let { Activity("Course détectée (démo)", it, "Run", "à l’instant") } ?: Demo.lastActivity

    private fun loadDemoRuns(): List<Double> {
        val saved = prefs.getString("demo_runs", null)
        if (saved != null) return saved.split(',').mapNotNull { it.toDoubleOrNull() }
        val old = prefs.getFloat("demo_extra_km", 0f).toDouble() // versions 0.3 à 0.5
        return List((old / DEMO_RUN_KM).toInt()) { DEMO_RUN_KM }
    }

    /** Km à courir pour atteindre le prochain stade d'évolution (null au dernier stade). */
    val kmToNextStage: Double?
        get() {
            val next = Progression.stageLevels.firstOrNull { it > level } ?: return null
            return Progression.kmForLevel(next) - totalKm
        }

    /** Statistiques utilisées pour les badges (courses à pied seulement, hors saisies manuelles). */
    val stats: RunStats
        get() {
            val past = Demo.history.filter { !it.manual && (it.sport == "Run" || it.sport == "TrailRun") }.map { it.km }
            return RunStats(totalKm, past + demoRuns, Demo.streakWeeks)
        }

    /** Badges obtenus avec la dernière course, à annoncer à la fin de la balade. */
    var newBadges by mutableStateOf(
        prefs.getString("new_badges", "")!!.split(',').mapNotNull { Badges.byId(it) },
    )
        private set

    fun clearNewBadges() {
        newBadges = emptyList()
        prefs.edit().remove("new_badges").apply()
    }

    /** Balade 3D à afficher (après l'appui sur la notification d'une nouvelle course). */
    var walk by mutableStateOf<WalkRun?>(null)

    /**
     * Mode démo : simule une nouvelle course de 10 km détectée sur Strava.
     * Ajoute les km, puis envoie la notification ; si le téléphone bloque les
     * notifications, ouvre directement la balade.
     */
    fun detectDemoRun(context: Context, km: Double = DEMO_RUN_KM) {
        val sp = species ?: return
        val before = totalKm
        val weekBefore = weekKm
        val had = Badges.unlocked(stats).map { it.id }.toSet()
        demoRuns = demoRuns + km
        val fresh = Badges.unlocked(stats).filter { it.id !in had }
        newBadges = fresh
        prefs.edit()
            .putString("demo_runs", demoRuns.joinToString(",") { String.format(java.util.Locale.ROOT, "%.1f", it) })
            .putString("new_badges", fresh.joinToString(",") { it.id })
            .apply()
        val xp = Activity("", km, "Run", "").xp
        if (!RunNotifier.notifyRun(context, sp, km, xp, fresh.firstOrNull()?.title)) walk = WalkRun(km, xp, before, weekBefore)
    }

    /** Mode démo : une course juste assez longue pour faire évoluer le compagnon. */
    fun detectDemoEvolution(context: Context) {
        val need = kmToNextStage ?: return
        detectDemoRun(context, kotlin.math.ceil((need + 0.5) * 10.0) / 10.0)
    }

    fun closeWalk() {
        walk = null
    }
    val level: Int get() = Progression.levelForKm(totalKm)
    val stage: Int get() = Progression.stageForLevel(level)

    fun chooseSpecies(s: Species) {
        species = s
        prefs.edit().putString("species", s.id).apply()
    }

    fun updateStrava(status: StravaStatus) {
        strava = status
        prefs.edit().putString("strava", status.name).apply()
    }

    fun togglePerformance() {
        performanceMode = !performanceMode
        prefs.edit().putBoolean("perf", performanceMode).apply()
    }

    fun restart() {
        species = null
        strava = StravaStatus.NONE
        onboardingStep = 0
        demoRuns = emptyList()
        walk = null
        newBadges = emptyList()
        prefs.edit().clear().apply()
    }

    /** Retour de l'autorisation Strava (kilomorph://kilomorph.app/strava?code=...). */
    fun handleIntent(intent: Intent?) {
        if (intent?.hasExtra(RunNotifier.EXTRA_WALK_KM) == true) {
            val km = intent.getDoubleExtra(RunNotifier.EXTRA_WALK_KM, DEMO_RUN_KM)
            val xp = intent.getIntExtra(RunNotifier.EXTRA_WALK_XP, 0)
            intent.removeExtra(RunNotifier.EXTRA_WALK_KM)
            walk = WalkRun(km, xp, (totalKm - km).coerceAtLeast(0.0), (weekKm - km).coerceAtLeast(0.0))
            return
        }
        val data = intent?.data ?: return
        if (data.scheme == "kilomorph" && data.path == "/strava") {
            val code = data.getQueryParameter("code")
            if (code != null) {
                // L'échange du code contre un jeton se fera côté serveur (le secret
                // client ne doit jamais être dans l'app). On garde le code en attendant.
                prefs.edit().putString("strava_code", code).apply()
                updateStrava(StravaStatus.AUTHORIZED)
            }
        }
    }
}

object Strava {
    const val REDIRECT_URI = "kilomorph://kilomorph.app/strava"
    val clientId: String get() = BuildConfig.STRAVA_CLIENT_ID
    val configured: Boolean get() = clientId.isNotBlank()

    fun authorizeUri(): Uri = Uri.parse("https://www.strava.com/oauth/mobile/authorize").buildUpon()
        .appendQueryParameter("client_id", clientId)
        .appendQueryParameter("redirect_uri", REDIRECT_URI)
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("approval_prompt", "auto")
        .appendQueryParameter("scope", "read,activity:read_all")
        .build()

    val setupSteps = listOf(
        "Ouvre strava.com/settings/api avec le compte Strava d’EvoluTechs (abonnement Strava requis).",
        "Crée l’application : nom Kilomorph, catégorie « Training », site kilomorph.app.",
        "Domaine de rappel (Authorization Callback Domain) : kilomorph.app",
        "Envoie le Client ID à Claude. Le Client Secret reste privé : il ira sur le serveur, jamais dans l’app.",
    )
}
