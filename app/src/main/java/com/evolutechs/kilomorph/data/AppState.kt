package com.evolutechs.kilomorph.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.evolutechs.kilomorph.BuildConfig

enum class StravaStatus { NONE, DEMO, AUTHORIZED }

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
    val totalKm: Double get() = Demo.totalKm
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
        prefs.edit().clear().apply()
    }

    /** Retour de l'autorisation Strava (kilomorph://kilomorph.app/strava?code=...). */
    fun handleIntent(intent: Intent?) {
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
