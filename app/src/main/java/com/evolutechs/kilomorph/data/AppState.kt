package com.evolutechs.kilomorph.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.evolutechs.kilomorph.BuildConfig

enum class StravaStatus { NONE, DEMO, AUTHORIZED }

/**
 * Une course à rejouer en balade 3D : distance, XP gagnés, km au total et sur la semaine
 * avant la course ; la course elle-même et la précédente (si connues) et les jauges avant et après.
 */
data class WalkRun(
    val km: Double, val xp: Int, val kmBefore: Double, val weekBefore: Double,
    val run: RunMetrics? = null, val previous: RunMetrics? = null,
    val gaugesBefore: Gauges = Gauges.FULL, val gaugesAfter: Gauges = Gauges.FULL,
)

const val DEMO_RUN_KM = 10.0

/** Ouvre la carte du Grand Voyage au lancement (vérifications sur émulateur). */
const val EXTRA_JOURNEY = "kilomorph.journey"
/** Ouvre un onglet (0 à 4) au lancement, et dans la boutique un rayon (vérifications sur émulateur). */
const val EXTRA_TAB = "kilomorph.tab"
const val EXTRA_SHOP = "kilomorph.shop"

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
    /** Courses simulées par le bouton du mode démo (km, D+, allure). */
    var demoRuns by mutableStateOf(loadDemoRuns())
        private set
    val demoExtraKm: Double get() = demoRuns.sumOf { it.km }

    // Cosmétiques : éclats (mode démo), objets achetés, objets portés par emplacement.
    var shards by mutableStateOf(prefs.getInt("shards", Cosmetics.DEMO_SHARDS))
        private set
    var owned by mutableStateOf(prefs.getStringSet("owned", emptySet())!!.toSet())
        private set
    var equipped by mutableStateOf(
        CosmeticSlot.entries.mapNotNull { sl -> prefs.getString("eq_" + sl.name, null)?.let { sl to it } }.toMap(),
    )
        private set

    /** Apparence portée, transmise aux scènes 3D. */
    val look: com.evolutechs.kilomorph.gl.Look
        get() = lookWith(null)

    /** Apparence avec un objet essayé en plus (aperçu de la boutique). */
    fun lookWith(trying: Cosmetic?): com.evolutechs.kilomorph.gl.Look {
        val e = if (trying != null) equipped + (trying.slot to trying.id) else equipped
        return com.evolutechs.kilomorph.gl.Look(e[CosmeticSlot.CHAPEAU], e[CosmeticSlot.ILE], e[CosmeticSlot.EMOTE])
    }

    /** Compagnons achetés dans la boutique (les 4 coureurs sont gratuits). */
    var ownedSpecies by mutableStateOf(
        prefs.getStringSet("owned_species", emptySet())!!.toSet().let { set ->
            // Versions précédentes : le compagnon déjà choisi reste acquis.
            val cur = species
            if (cur != null && !cur.free && cur.id !in set) (set + cur.id).also { prefs.edit().putStringSet("owned_species", it).apply() } else set
        },
    )
        private set

    fun ownsSpecies(s: Species): Boolean = s.free || s.id in ownedSpecies

    /** Achète un compagnon avec les éclats et le choisit ; false s'il n'y en a pas assez. */
    fun buySpecies(s: Species): Boolean {
        if (ownsSpecies(s)) { chooseSpecies(s); return true }
        if (shards < s.price) return false
        shards -= s.price
        ownedSpecies = ownedSpecies + s.id
        prefs.edit().putInt("shards", shards).putStringSet("owned_species", ownedSpecies).apply()
        chooseSpecies(s)
        return true
    }

    /** Objets possédés (achetés ou gagnés avec le Passe), par emplacement. */
    val inventory: List<Cosmetic> get() = Cosmetics.all.filter { owns(it) }

    /** Les objets du Passe sont débloqués d'office en mode démo (palier atteint). */
    fun owns(c: Cosmetic): Boolean = c.pass || c.id in owned

    /** Achète avec les éclats ; renvoie false s'il n'y en a pas assez. */
    fun buy(c: Cosmetic): Boolean {
        if (owns(c)) return true
        if (shards < c.price) return false
        shards -= c.price
        owned = owned + c.id
        prefs.edit().putInt("shards", shards).putStringSet("owned", owned).apply()
        equip(c)
        return true
    }

    fun equip(c: Cosmetic) {
        if (!owns(c)) return
        equipped = equipped + (c.slot to c.id)
        prefs.edit().putString("eq_" + c.slot.name, c.id).apply()
    }

    fun unequip(slot: CosmeticSlot) {
        equipped = equipped - slot
        prefs.edit().remove("eq_" + slot.name).apply()
    }

    /** Notifications « nouvelle course » voulues (réglage du Profil). */
    var notificationsOn by mutableStateOf(prefs.getBoolean("notif_on", true))
        private set

    fun setNotifications(on: Boolean) {
        notificationsOn = on
        prefs.edit().putBoolean("notif_on", on).apply()
    }

    /** Vrai une seule fois : demander l'accès aux notifications au premier lancement. */
    fun firstNotificationAsk(): Boolean {
        if (prefs.getBoolean("notif_asked", false)) return false
        prefs.edit().putBoolean("notif_asked", true).apply()
        return true
    }

    /**
     * Records personnels, gardés à part des courses : plus longue sortie, meilleur D+, meilleure
     * allure. Remis à zéro par le bouton du Profil ; les courses suivantes les reconstruisent.
     */
    var records by mutableStateOf(loadRecords())
        private set

    private fun loadRecords(): Records {
        if (prefs.contains("rec_km")) {
            return Records(
                prefs.getFloat("rec_km", 0f).toDouble().takeIf { it > 0 },
                prefs.getInt("rec_dplus", -1).takeIf { it >= 0 },
                prefs.getInt("rec_pace", -1).takeIf { it > 0 },
            )
        }
        // Première ouverture de cette version : records tirés des courses déjà enregistrées.
        return demoRuns.fold(Records()) { r, run -> r.with(run) }.also { saveRecords(it) }
    }

    private fun saveRecords(r: Records) {
        prefs.edit()
            .putFloat("rec_km", (r.km ?: 0.0).toFloat())
            .putInt("rec_dplus", r.elevation ?: -1)
            .putInt("rec_pace", r.paceSec ?: -1)
            .apply()
    }

    fun resetRecords() {
        records = Records()
        saveRecords(records)
    }

    /** Jauges de forme (km, D+, allure), recalculées à partir des courses. */
    val gauges: Gauges get() = GaugeRules.current(demoRuns)
    /** Décalage de test (vérifications sur émulateur) pour placer le compagnon dans un autre biome. */
    private val demoOffsetKm: Double = prefs.getString("demo_offset_km", null)?.toDoubleOrNull() ?: 0.0
    val totalKm: Double get() = Demo.totalKm + demoExtraKm + demoOffsetKm
    /** Position sur le Grand Voyage (10 000 km). */
    val journey: JourneySpot get() = Journey.spot(totalKm)
    /** Onglet à ouvrir (vérifications sur émulateur), puis remis à null. */
    var openTab by mutableStateOf<Int?>(null)
    /** Rayon de la boutique à ouvrir : nom d'un emplacement (CHAPEAU, ILE, EMOTE), sinon les compagnons. */
    var shopSlot: String? = null
    /** Carte du Grand Voyage ouverte. */
    var journeyOpen by mutableStateOf(false)
    val weekKm: Double get() = Demo.weekKm + demoExtraKm
    val lastActivity: Activity
        get() = demoRuns.lastOrNull()?.let { Activity("Course détectée (démo)", it.km, "Run", "à l’instant") } ?: Demo.lastActivity

    private fun loadDemoRuns(): List<RunMetrics> {
        prefs.getString("demo_runs3", null)?.let { saved ->
            return saved.split(',').filter { it.isNotBlank() }.mapNotNull { RunMetrics.decode(it) }
        }
        // Versions 0.3 à 0.9 : distances seules.
        val old = prefs.getString("demo_runs", null)?.split(',')?.mapNotNull { it.toDoubleOrNull() } ?: emptyList()
        return old.mapIndexed { i, km -> demoMetrics(i, km) }
    }

    /** Course de démo variée (D+ et allure), reproductible d'une installation à l'autre. */
    private fun demoMetrics(index: Int, km: Double? = null): RunMetrics {
        val r = kotlin.random.Random(index * 7919 + 13)
        val dist = km ?: (5.0 + r.nextInt(0, 101) / 10.0)
        return RunMetrics(dist, 20 + r.nextInt(0, 23) * 10, 270 + r.nextInt(0, 22) * 5)
    }

    /** Statistiques utilisées pour les badges (courses à pied seulement, hors saisies manuelles). */
    val stats: RunStats
        get() {
            val past = Demo.history.filter { !it.manual && (it.sport == "Run" || it.sport == "TrailRun") }.map { it.km }
            return RunStats(totalKm, past + demoRuns.map { it.km }, Demo.streakWeeks)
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
    fun detectDemoRun(context: Context) {
        val sp = species ?: return
        val run = demoMetrics(demoRuns.size)
        val had = Badges.unlocked(stats).map { it.id }.toSet()
        demoRuns = demoRuns + run
        records = records.with(run).also { saveRecords(it) }
        val fresh = Badges.unlocked(stats).filter { it.id !in had }
        newBadges = fresh
        prefs.edit()
            .putString("demo_runs3", demoRuns.joinToString(",") { it.encode() })
            .putString("new_badges", fresh.joinToString(",") { it.id })
            .apply()
        val xp = Activity("", run.km, "Run", "").xp
        if (!notificationsOn || !RunNotifier.notifyRun(context, sp, run.km, xp, fresh.firstOrNull()?.title)) walk = walkFor(run.km, xp)
    }

    /** Balade de la course qui vient d'être ajoutée (la dernière), avec ses jauges avant et après. */
    private fun walkFor(km: Double, xp: Int): WalkRun {
        val last = demoRuns.lastOrNull()
        val before = (totalKm - km).coerceAtLeast(0.0)
        val weekBefore = (weekKm - km).coerceAtLeast(0.0)
        if (last == null || kotlin.math.abs(last.km - km) > 0.05) return WalkRun(km, xp, before, weekBefore, gaugesBefore = gauges, gaugesAfter = gauges)
        val hist = GaugeRules.history(demoRuns)
        return WalkRun(
            km, xp, before, weekBefore, run = last, previous = demoRuns.getOrNull(demoRuns.size - 2),
            gaugesBefore = hist.getOrNull(hist.size - 2) ?: Gauges.FULL, gaugesAfter = hist.last(),
        )
    }

    fun closeWalk() {
        walk = null
    }
    val level: Int get() = Progression.levelForKm(totalKm)

    fun chooseSpecies(s: Species) {
        if (!ownsSpecies(s)) return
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
        shards = Cosmetics.DEMO_SHARDS
        owned = emptySet()
        ownedSpecies = emptySet()
        equipped = emptyMap()
        records = Records()
        notificationsOn = true
        prefs.edit().clear().apply()
    }

    /** Retour de l'autorisation Strava (kilomorph://kilomorph.app/strava?code=...). */
    fun handleIntent(intent: Intent?) {
        if (intent?.hasExtra(EXTRA_TAB) == true) {
            openTab = intent.getIntExtra(EXTRA_TAB, 0)
            shopSlot = intent.getStringExtra(EXTRA_SHOP)
            intent.removeExtra(EXTRA_TAB)
            return
        }
        if (intent?.getBooleanExtra(EXTRA_JOURNEY, false) == true) {
            intent.removeExtra(EXTRA_JOURNEY)
            journeyOpen = true
            return
        }
        if (intent?.hasExtra(RunNotifier.EXTRA_WALK_KM) == true) {
            val km = intent.getDoubleExtra(RunNotifier.EXTRA_WALK_KM, DEMO_RUN_KM)
            val xp = intent.getIntExtra(RunNotifier.EXTRA_WALK_XP, 0)
            intent.removeExtra(RunNotifier.EXTRA_WALK_KM)
            walk = walkFor(km, xp)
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
