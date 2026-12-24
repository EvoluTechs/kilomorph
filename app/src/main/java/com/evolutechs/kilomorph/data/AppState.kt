package com.evolutechs.kilomorph.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.evolutechs.kilomorph.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * NONE : Strava pas (ou plus) relié, l'accueil demande la connexion ; AUTHORIZED : compte Strava
 * relié (jetons sur le téléphone). DEMO : chiffres d'exemple, réservé aux vérifications sur
 * émulateur (version de test + préférence debug_demo) ; plus aucun bouton n'y mène.
 */
enum class StravaStatus { NONE, DEMO, AUTHORIZED }

/**
 * Une course à rejouer en balade 3D : distance, XP gagnés, km au total et sur la semaine
 * avant la course ; la course elle-même et la précédente (si connues) et les jauges avant et après.
 */
data class WalkRun(
    val km: Double, val xp: Int, val kmBefore: Double, val weekBefore: Double,
    val run: RunMetrics? = null, val previous: RunMetrics? = null,
    val gaugesBefore: Gauges = Gauges.FULL, val gaugesAfter: Gauges = Gauges.FULL,
    /** Défis (Solo et Saison) avant et après la course, pour le récapitulatif. */
    val challengesBefore: List<Challenge> = emptyList(), val challengesAfter: List<Challenge> = emptyList(),
    /** Balade rejouée à la demande (« Revoir ma dernière course »), pas une course qui vient d'arriver. */
    val replay: Boolean = false,
    /** Expédition que cette course a fait avancer : la balade se passe alors dans son biome. */
    val leg: ExpeditionLeg? = null,
)

const val DEMO_RUN_KM = 10.0

/** Empreinte SHA-256 de « kilomorph-god: » + code du GOD mode (le code n'est jamais écrit en clair). */
private const val GOD_HASH = "69a38acb4f31cb64a8eba0faf0fd4dbef9474e71831831c49faa88246f046f28"
/** Titre des courses générées par le GOD mode : jamais confondues avec une sortie Strava. */
const val GENERATED_TITLE = "Course générée (GOD mode)"

/** Une ligne du récap des sorties (Profil). [stravaId] permet le lien « Voir sur Strava ». */
data class RecentRun(
    val title: String,
    val whenLabel: String,
    val km: Double,
    val elevation: Int?,
    val paceSec: Int?,
    val xp: Int,
    /** Marche ou rando : comptée à moitié. */
    val half: Boolean,
    val stravaId: Long? = null,
    val manual: Boolean = false,
)

/** Ouvre la carte du Grand Voyage au lancement (vérifications sur émulateur). */
const val EXTRA_JOURNEY = "kilomorph.journey"
/** Ouvre un onglet (0 à 4) au lancement, et dans la boutique un rayon (vérifications sur émulateur). */
const val EXTRA_TAB = "kilomorph.tab"
const val EXTRA_SHOP = "kilomorph.shop"
/** Ouvre un écran au lancement : club, expeditions, studio ou bilan (vérifications sur émulateur). */
const val EXTRA_CLUB = "kilomorph.club"
/** Rejoue la dernière course au lancement (vérifications sur émulateur). */
const val EXTRA_REPLAY = "kilomorph.replay"

/** État de l'app, sauvegardé dans les préférences du téléphone. */
class AppState(context: Context) {
    private val app = context.applicationContext
    private val prefs = context.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    init {
        Strava.loadDebug(prefs)
    }

    var species by mutableStateOf(Species.fromId(prefs.getString("species", null)))
        private set
    var strava by mutableStateOf(loadStatus())
        private set

    /** Statut enregistré ; une ancienne autorisation sans jetons (versions 0.1 à 0.18) repasse en démo. */
    private fun loadStatus(): StravaStatus {
        val s = runCatching { StravaStatus.valueOf(prefs.getString("strava", "NONE")!!) }.getOrDefault(StravaStatus.NONE)
        return when {
            s == StravaStatus.AUTHORIZED && !StravaStore.connected(prefs) -> StravaStatus.NONE
            s == StravaStatus.DEMO && !(BuildConfig.DEBUG && prefs.getBoolean("debug_demo", false)) -> StravaStatus.NONE
            else -> s
        }
    }

    /** Vraies sorties Strava (vide en mode démo). */
    var stravaRuns by mutableStateOf(StravaStore.runs(prefs))
        private set
    /** Connexion ou synchronisation Strava en cours. */
    var stravaBusy by mutableStateOf(false)
        private set
    /** Dernier message à montrer sur la connexion Strava (erreur ou import). */
    var stravaMessage by mutableStateOf<String?>(
        if (prefs.getBoolean(StravaStore.LOST, false)) "L’accès à Strava a été retiré : reconnecte-toi." else null,
    )
    val stravaName: String get() = prefs.getString(StravaStore.NAME, "") ?: ""
    val stravaLastSync: Long get() = prefs.getLong(StravaStore.LAST_SYNC, 0)
    /** Vraies données Strava (sinon chiffres de démo). */
    val real: Boolean get() = strava == StravaStatus.AUTHORIZED

    /** Courses à pied comptées, dans l'ordre : vraies sorties Strava ou courses de démo. */
    val runs: List<RunMetrics>
        get() = if (real) stravaRuns.filter { it.counted && it.running }.map { it.metrics } + generatedRuns else demoRuns

    /**
     * GOD mode (code « promo » secret de l'administrateur) : tout est ouvert (Club, objets, trophées,
     * compagnons, Expéditions, paysages du studio), et « Générer une course » apparaît dans le Profil.
     * Rien n'est ajouté aux achats : en le quittant, on retrouve ce qu'on possède vraiment. Les
     * courses générées restent marquées comme générées.
     */
    var godMode by mutableStateOf(prefs.getBoolean("god_mode", false))
        private set
    /** Courses générées par le GOD mode (avec Strava relié). */
    private val generatedRuns: List<RunMetrics> get() = if (godMode) demoRuns else emptyList()

    /** Vrai si [code] est le code du GOD mode (seule son empreinte est dans l'app). */
    private fun isGodCode(code: String): Boolean {
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(("kilomorph-god:" + code.trim().uppercase()).toByteArray())
        return d.joinToString("") { "%02x".format(it) } == GOD_HASH
    }

    fun setGod(on: Boolean) {
        godMode = on
        prefs.edit().putBoolean("god_mode", on).apply()
        val s = species ?: return
        // Compagnon prêté par le GOD mode : on reprend le dernier qui est vraiment à soi.
        if (!on && !ownsSpecies(s)) chooseSpecies(Species.fromId(prefs.getString(Progress.OWN_SPECIES, null))?.takeIf { ownsSpecies(it) } ?: Species.COUREUSE_ROUTE)
    }
    var performanceMode by mutableStateOf(prefs.getBoolean("perf", false))
        private set
    var onboardingStep by mutableStateOf(if (species == null) 0 else 2)

    /** Étape du guide de première visite à montrer (null : pas de guide). */
    var guide by mutableStateOf(loadGuide())
        private set

    private fun loadGuide(): Guide? = Guide.entries.getOrNull(prefs.getInt(Guide.STEP, -1))

    /** Passe à l'étape [step], ou termine le guide (null). */
    fun showGuide(step: Guide?) {
        guide = step
        prefs.edit().apply { if (step == null) remove(Guide.STEP) else putInt(Guide.STEP, step.ordinal) }.apply()
    }

    /** L'étape 0 (choix du compagnon) reste ouverte jusqu'à « Continuer », même Strava déjà relié. */
    val onboarded: Boolean get() = species != null && strava != StravaStatus.NONE && onboardingStep > 0

    // Progression : données de démo en attendant le serveur et l'import Strava.
    /** Courses simulées par le bouton du mode démo (km, D+, allure). */
    var demoRuns by mutableStateOf(loadDemoRuns())
        private set
    /** Date (epoch) de chaque course simulée, dans l'ordre de demoRuns. */
    private var demoTimes: List<Long> = prefs.getString("demo_times", "")!!.split(',').mapNotNull { it.toLongOrNull() }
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
        get() = lookWith(emptyList())

    /** Apparence avec des objets essayés en plus (aperçu de la boutique). */
    fun lookWith(trying: Collection<Cosmetic>): com.evolutechs.kilomorph.gl.Look {
        // Objets portés du temps où le GOD mode débloquait tout : retirés s'ils ne sont pas possédés.
        val worn = equipped.filterValues { id -> Cosmetics.byId(id)?.let { owns(it) } ?: true }
        val e = worn + trying.map { it.slot to it.id }
        return com.evolutechs.kilomorph.gl.Look(e[CosmeticSlot.CHAPEAU], e[CosmeticSlot.ILE], e[CosmeticSlot.EMOTE], e[CosmeticSlot.FAMILIER], e[CosmeticSlot.DECO])
    }

    /** Compagnons achetés dans la boutique (les 4 coureurs sont gratuits). */
    var ownedSpecies by mutableStateOf(
        prefs.getStringSet("owned_species", emptySet())!!.toSet().let { set ->
            // Versions précédentes : le compagnon déjà choisi reste acquis.
            val cur = species
            if (!godMode && cur != null && !cur.free && cur.id !in set) (set + cur.id).also { prefs.edit().putStringSet("owned_species", it).apply() } else set
        },
    )
        private set

    private fun reallyOwns(s: Species): Boolean = s.free || s.id in ownedSpecies
    fun ownsSpecies(s: Species): Boolean = godMode || reallyOwns(s)

    /** Achète un compagnon avec les éclats et le choisit ; false s'il n'y en a pas assez. */
    fun buySpecies(s: Species): Boolean {
        if (ownsSpecies(s)) { chooseSpecies(s); return true }
        if (s.seasonal) return false
        if (shards < s.price) return false
        shards -= s.price
        ownedSpecies = ownedSpecies + s.id
        prefs.edit().putInt("shards", shards).putStringSet("owned_species", ownedSpecies).apply()
        chooseSpecies(s)
        return true
    }

    /** Objets possédés (achetés, ou gagnés avec le Club et les Expéditions) ; tous en GOD mode. */
    val inventory: List<Cosmetic> get() = Cosmetics.all.filter { owns(it) }

    fun owns(c: Cosmetic): Boolean = godMode || c.id in owned

    /** Achète avec les éclats ; renvoie false s'il n'y en a pas assez. */
    fun buy(c: Cosmetic): Boolean {
        if (owns(c)) return true
        if (c.pass || shards < c.price) return false
        shards -= c.price
        owned = owned + c.id
        prefs.edit().putInt("shards", shards).putStringSet("owned", owned).apply()
        equip(c)
        return true
    }

    /** Prix de ce qui n'est pas encore possédé dans [items]. */
    fun priceOf(items: Collection<Cosmetic>): Int = items.filter { !owns(it) }.sumOf { it.price }

    /** Achète tout ce qui manque dans [items] et porte l'ensemble ; false (rien d'acheté) s'il manque des éclats. */
    fun buyAll(items: Collection<Cosmetic>): Boolean {
        val cost = priceOf(items)
        if (shards < cost || items.any { it.pass && !owns(it) }) return false
        shards -= cost
        owned = owned + items.filter { !owns(it) }.map { it.id }
        prefs.edit().putInt("shards", shards).putStringSet("owned", owned).apply()
        items.forEach { equip(it) }
        return true
    }

    /** Jour (epoch) où le familier caché de la boutique a été trouvé pour la dernière fois. */
    var hiddenFoundDay by mutableStateOf(prefs.getLong("shop_hidden_found", -1L))
        private set

    fun findHidden(day: Long) {
        hiddenFoundDay = day
        prefs.edit().putLong("shop_hidden_found", day).apply()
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

    // Pseudo#code et amis (serveur Kilomorph ; compte = clé tirée à l'installation).
    /** Pseudo choisi (null : à demander). Le code #XXXX arrive du serveur. */
    var pseudo by mutableStateOf(prefs.getString(Players.PSEUDO, null))
        private set
    var playerTag by mutableStateOf(prefs.getString(Players.TAG_CODE, null))
        private set
    val handle: String? get() = pseudo?.let { p -> playerTag?.let { "$p#$it" } ?: p }
    var socialBusy by mutableStateOf(false)
        private set
    var socialMessage by mutableStateOf<String?>(null)
    var friends by mutableStateOf<List<Player>?>(null)
        private set
    var searchResults by mutableStateOf<List<Player>?>(null)
        private set
    private var searchJob: kotlinx.coroutines.Job? = null

    /** Choisit (ou change) le pseudo ; le serveur lui ajoute un code unique. */
    fun choosePseudo(p: String, onDone: ((Boolean) -> Unit)? = null) {
        val clean = p.trim()
        if (!Players.valid(clean)) {
            socialMessage = "Pseudo : 3 à 16 lettres ou chiffres (et _ - .)."
            onDone?.invoke(false)
            return
        }
        // Tout premier pseudo : nouvelle partie, le guide suivra l'accueil (sauf progression restaurée d'ici là).
        if (pseudo == null && species == null) showGuide(Guide.entries.first())
        val changed = clean != pseudo
        pseudo = clean
        if (changed) playerTag = null
        prefs.edit().putString(Players.PSEUDO, clean).apply { if (changed) remove(Players.TAG_CODE) }.putBoolean("player_dirty", true).apply()
        syncPlayer(onDone)
    }

    /** Envoie pseudo et compagnon au serveur s'ils n'y sont pas encore (installation hors réseau, ancienne version). */
    fun syncPlayer(onDone: ((Boolean) -> Unit)? = null) {
        val p = pseudo ?: return
        if (socialBusy || Strava.serverUrl.isBlank()) { onDone?.invoke(false); return }
        if (playerTag != null && !prefs.getBoolean("player_dirty", false)) { onDone?.invoke(true); return }
        socialBusy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { Players.save(app, p, species) }
            socialBusy = false
            val ok = r.value != null
            if (ok) {
                pseudo = r.value!!.pseudo
                playerTag = r.value.tag
                prefs.edit().putBoolean("player_dirty", false).apply()
                socialMessage = null
            } else {
                socialMessage = r.error
            }
            onDone?.invoke(ok)
        }
    }

    fun loadFriends() {
        if (playerTag == null) return
        scope.launch {
            val r = withContext(Dispatchers.IO) { Players.friends(app) }
            r.value?.let { friends = it } ?: run { socialMessage = r.error }
        }
    }

    /** Recherche par pseudo (2 caractères au moins), lancée 400 ms après la dernière frappe. */
    fun searchPlayers(q: String) {
        searchJob?.cancel()
        val t = q.trim()
        if (t.length < 2 || t.startsWith("#")) { searchResults = null; return }
        searchJob = scope.launch {
            kotlinx.coroutines.delay(400)
            val r = withContext(Dispatchers.IO) { Players.search(app, t) }
            if (r.value != null) { searchResults = r.value; socialMessage = null } else socialMessage = r.error
        }
    }

    fun setFriend(p: Player, add: Boolean) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { Players.setFriend(app, p, add) }
            if (r.value == null) { socialMessage = r.error; return@launch }
            searchResults = searchResults?.map { if (it.handle == p.handle) it.copy(friend = add) else it }
            friends = if (add) ((friends ?: emptyList()).filter { it.handle != p.handle } + p.copy(friend = true)).sortedBy { it.pseudo.lowercase() }
            else friends?.filter { it.handle != p.handle }
            socialMessage = if (add) "${p.handle} ajouté à tes amis." else "${p.handle} retiré de tes amis."
        }
    }

    // Codes promo et parrainage (validés par le serveur, compte = compte Strava).
    /** Parrainage du joueur (null tant que le serveur n'a pas répondu). */
    var referral by mutableStateOf<Referral?>(null)
        private set
    var bonusBusy by mutableStateOf(false)
        private set
    /** Dernier message sur les codes : texte et succès. */
    var bonusMessage by mutableStateOf<Pair<String, Boolean>?>(null)
    private var bonusChecked = 0L
    /** Codes utilisables : Strava relié et serveur Kilomorph connu. */
    val bonusReady: Boolean get() = real && Strava.serverUrl.isNotBlank()
    /** Code de parrainage gardé de la dernière réponse du serveur (affiché hors réseau). */
    val savedReferralCode: String? get() = prefs.getString(Bonus.REFERRAL, null)

    /**
     * Récupère le parrainage et les éclats en attente (filleul arrivé, code validé…). À chaque
     * retour dans l'app, au plus toutes les 10 minutes, ou à la demande.
     */
    fun refreshBonus(force: Boolean = false) {
        if (!bonusReady || bonusBusy) return
        if (!force && System.currentTimeMillis() - bonusChecked < 10 * 60_000) return
        bonusChecked = System.currentTimeMillis()
        bonusBusy = true
        scope.launch {
            val st = withContext(Dispatchers.IO) { Bonus.status(app) }
            val added = withContext(Dispatchers.IO) { Bonus.collect(app, st.rewards) }
            bonusBusy = false
            st.referral?.let { referral = it }
            shards = prefs.getInt("shards", Cosmetics.DEMO_SHARDS)
            if (added > 0) {
                val why = st.rewards.joinToString(" · ") { it.reason }
                bonusMessage = "+$added éclats reçus ! ($why)" to true
            } else if (force && st.error != null) {
                bonusMessage = st.error to false
            }
        }
    }

    /** Valide un code promo ou le code d'un parrain, puis crédite les éclats. */
    fun redeemCode(code: String) {
        val c = code.trim()
        if (c.isEmpty() || bonusBusy) return
        if (isGodCode(c)) {
            setGod(true)
            bonusMessage = "GOD mode activé : tout est débloqué. « Générer une course » est dans le Profil." to true
            return
        }
        if (!bonusReady) {
            bonusMessage = "Relie ton compte Strava pour utiliser un code." to false
            return
        }
        bonusBusy = true
        bonusMessage = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { Bonus.redeem(app, c) }
            if (!r.ok) {
                bonusBusy = false
                bonusMessage = r.message to false
                return@launch
            }
            val st = withContext(Dispatchers.IO) { Bonus.status(app) }
            withContext(Dispatchers.IO) { Bonus.collect(app, st.rewards) }
            bonusBusy = false
            st.referral?.let { referral = it }
            shards = prefs.getInt("shards", Cosmetics.DEMO_SHARDS)
            bonusMessage = r.message to true
        }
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

    private fun loadRecords(): Records =
        // Première ouverture de la version 0.18 : records tirés des courses déjà enregistrées.
        Records.read(prefs) ?: demoRuns.fold(Records()) { r, run -> r.with(run) }.also { saveRecords(it) }

    private fun saveRecords(r: Records) {
        Records.write(prefs.edit(), r).apply()
    }

    fun resetRecords() {
        records = Records()
        prefs.edit().putLong(Progress.RECORDS_FROM, System.currentTimeMillis() / 1000).apply()
        saveRecords(records)
    }

    /** Jauges de forme (km, D+, allure), recalculées à partir des courses. */
    val gauges: Gauges get() = GaugeRules.current(runs)
    /** Décalage de test (vérifications sur émulateur) pour placer le compagnon dans un autre biome. */
    private val demoOffsetKm: Double = prefs.getString("demo_offset_km", null)?.toDoubleOrNull() ?: 0.0
    val totalKm: Double
        get() = (if (real) stravaRuns.sumOf { it.gameKm } + generatedRuns.sumOf { it.km } else Demo.totalKm + demoExtraKm) + demoOffsetKm
    /** Position sur le Grand Voyage (10 000 km). */
    val journey: JourneySpot get() = Journey.spot(totalKm)
    /** Onglet à ouvrir (vérifications sur émulateur), puis remis à null. */
    var openTab by mutableStateOf<Int?>(null)
    /** L'onglet Défis doit s'ouvrir sur la route de saison. */
    var openSeason by mutableStateOf(false)
    /** Rayon de la boutique à ouvrir : nom d'un emplacement (CHAPEAU, ILE, EMOTE), sinon les compagnons. */
    var shopSlot: String? = null
    /** Écrans posés par-dessus les onglets : carte du Grand Voyage, Club, Expéditions, studio photo. */
    var journeyOpen by mutableStateOf(false)
    var clubOpen by mutableStateOf(false)
    var expeditionsOpen by mutableStateOf(false)
    var studioOpen by mutableStateOf(false)
    /** Bilan de la semaine à partager. */
    var weekRecapOpen by mutableStateOf(false)
    val overlayOpen: Boolean get() = welcome != null || journeyOpen || clubOpen || expeditionsOpen || studioOpen || weekRecapOpen
    val weekKm: Double
        get() = Weeks.mondayEpoch().let { m -> outings.filter { it.start >= m }.sumOf { it.km } }

    /**
     * Sorties comptées pour les défis : vraies sorties Strava, ou en mode démo 3 sorties d'exemple
     * plus les courses simulées (datées de leur simulation).
     */
    val outings: List<Outing>
        get() = if (real) {
            stravaRuns.filter { it.counted }.map { Outing(it.start, it.gameKm, it.elevation, it.movingSec, it.running) } +
                generatedRuns.mapIndexed { i, r ->
                    Outing(demoTimes.getOrNull(i) ?: System.currentTimeMillis() / 1000, r.km, r.elevation, (r.paceSec * r.km).toInt(), true)
                }
        } else {
            val now = System.currentTimeMillis() / 1000
            Demo.baseOutings(now) + demoRuns.mapIndexed { i, r ->
                val t = demoTimes.getOrNull(i) ?: now
                Outing(t, r.km, r.elevation, (r.paceSec * r.km).toInt(), true)
            }
        }


    /** Défis dont les éclats ont été récupérés (clé id:période). */
    var claimedChallenges by mutableStateOf(prefs.getStringSet("challenges_claimed", emptySet())!!.toSet())
        private set

    /**
     * Club actif : jamais dans la version du Play Store pour l'instant, l'abonnement n'est pas encore
     * ouvert. Le jour venu, le statut viendra de Google Play, vérifié par le serveur. Dans la version
     * de test, un bouton l'active pour l'essayer ([setTestClub]) ; le GOD mode l'ouvre partout.
     */
    val hasClub: Boolean get() = godMode || clubTrial
    private var clubTrial by mutableStateOf(BuildConfig.DEBUG && prefs.getBoolean("debug_pass", false))
    /** Le Club peut être essayé sans payer (version de test seulement, inutile en GOD mode). */
    val canTestClub: Boolean get() = BuildConfig.DEBUG && !godMode

    fun setTestClub(on: Boolean) {
        if (!canTestClub) return
        clubTrial = on
        prefs.edit().putBoolean("debug_pass", on).apply()
        useJokers()
    }

    /** Enregistre des clés (défis, lots du Club, Expéditions) et ce qu'elles rapportent. */
    private fun record(add: Set<String>, remove: Set<String> = emptySet(), gain: Int = 0, objects: Set<String> = emptySet()) {
        claimedChallenges = claimedChallenges - remove + add
        shards += gain
        owned = owned + objects
        prefs.edit().putInt("shards", shards).putStringSet("challenges_claimed", claimedChallenges).putStringSet("owned", owned).apply()
    }

    // Kilomorph Club : second lot des défis de saison, objets, éclats du mois, jokers.
    private val seasonKey: String get() = Challenges.season(java.time.LocalDate.now()).key
    /** Lots Club récupérés cette saison (ils débloquent les objets du Club). */
    val clubLots: Int get() = Club.lots(claimedChallenges, seasonKey)
    /** Défis de la route de saison. */
    val seasonRoad: List<Challenge>
        get() = Challenges.road(performanceMode, outings, claimedChallenges)

    // Compagnon de saison : gagné au bout de la route, sans payer. Il rejoint les compagnons possédés,
    // déjà sauvegardés sur le serveur (Progress.kt) : rien à y changer.
    /** Compagnon à gagner cette saison. */
    val seasonCompanion: Species get() = Challenges.season(java.time.LocalDate.now()).companion
    /** Compagnons de saison gagnés et pas encore accueillis : cette saison, et la précédente. */
    val companionsWaiting: List<Species>
        get() = listOfNotNull(Challenges.lastSeasonCompanion(outings), seasonCompanion.takeIf { seasonRoad.all { c -> c.done } }).filter { !ownsSpecies(it) }
    /** Compagnon qui vient d'être accueilli, à fêter en plein écran. */
    var welcome by mutableStateOf<Species?>(null)

    /** Accueille un compagnon de saison gagné : il est à toi pour toujours et devient ton compagnon. */
    fun welcomeCompanion(s: Species) {
        if (s !in companionsWaiting) return
        ownedSpecies = ownedSpecies + s.id
        prefs.edit().putStringSet("owned_species", ownedSpecies).apply()
        chooseSpecies(s)
        welcome = s
    }
    /** Défis réussis dont le lot Club attend (même sans le Club : c'est ce qu'on récupère en s'abonnant). */
    val clubLotsWaiting: List<Challenge> get() = seasonRoad.filter { it.done && !it.clubClaimed }
    val monthlyShardsReady: Boolean get() = hasClub && Club.monthKey() !in claimedChallenges

    /** Récupère le lot Club de chaque défi réussi de [list] ; renvoie les éclats et objets gagnés. */
    fun claimClubLots(list: List<Challenge>): Pair<Int, List<Cosmetic>> {
        val ready = list.filter { it.done && it.clubShards > 0 && Club.lotKey(it) !in claimedChallenges }
        if (!hasClub || ready.isEmpty()) return 0 to emptyList()
        val keys = ready.map { Club.lotKey(it) }.toSet()
        val lots = Club.lots(claimedChallenges + keys, seasonKey)
        val won = Club.objects.filter { it.first <= lots && it.second !in owned }.mapNotNull { Cosmetics.byId(it.second) }
        val gain = ready.sumOf { it.clubShards }
        record(keys, gain = gain, objects = won.map { it.id }.toSet())
        return gain to won
    }

    fun claimMonthlyShards(): Boolean {
        if (!monthlyShardsReady) return false
        record(setOf(Club.monthKey()), gain = Club.MONTHLY_SHARDS)
        return true
    }

    /** Pose les jokers de série : une semaine déjà pardonnée le reste, même après la fin du Club. */
    private fun useJokers() {
        if (!hasClub || !real) return
        val weeks = stravaRuns.filter { it.counted }.map { Weeks.weekIndex(it.start) }.toSet()
        val fresh = Club.newJokers(weeks, Club.jokerWeeks(claimedChallenges), Weeks.weekIndex(System.currentTimeMillis() / 1000))
        if (fresh.isNotEmpty()) record(fresh.map { Club.jokerKey(it) }.toSet())
    }

    // Expéditions.
    /** Expédition en cours (null : aucune). Compte les sorties qui commencent après son départ. */
    val expedition: ExpeditionRun?
        get() = Club.started(claimedChallenges)?.let { (e, at) -> ExpeditionRun(e, at, outings.filter { it.start >= at }.sumOf { it.km }) }

    fun expeditionDone(e: Expedition): Boolean = Club.doneKey(e) in claimedChallenges
    /** Date d'ouverture passée (le GOD mode n'attend pas). */
    fun isOpen(e: Expedition): Boolean = godMode || e.isOpen()
    fun canStart(e: Expedition): Boolean = isOpen(e) && (e.free || hasClub) && !expeditionDone(e)

    /** Part en Expédition ; celle en cours, s'il y en a une, est abandonnée. */
    fun startExpedition(e: Expedition) {
        if (canStart(e)) record(setOf(Club.startKey(e, System.currentTimeMillis() / 1000)), remove = claimedChallenges.filter { Club.isStart(it) }.toSet())
    }

    fun abandonExpedition() = record(emptySet(), remove = claimedChallenges.filter { Club.isStart(it) }.toSet())

    /** Arrivée : trophée (posé sur l'île) et éclats. Renvoie le trophée, null si ce n'est pas fini. */
    fun finishExpedition(): Cosmetic? {
        val x = expedition?.takeIf { it.done } ?: return null
        val trophy = Cosmetics.byId(x.expedition.trophy) ?: return null
        record(
            setOf(Club.doneKey(x.expedition)), remove = claimedChallenges.filter { Club.isStart(it) }.toSet(),
            gain = x.expedition.shards, objects = setOf(trophy.id),
        )
        equip(trophy)
        return trophy
    }

    /** Paysages du studio photo : ceux du Grand Voyage déjà atteints et des Expéditions finies ; tous avec le Club. */
    fun studioOpenFor(b: Biome): Boolean =
        hasClub || journey.lap > 1 || b.ordinal <= journey.biome.ordinal || Expedition.entries.any { it.biome == b && expeditionDone(it) }

    /** Bilan de la semaine qui commence le [monday]. */
    fun weekRecap(monday: java.time.LocalDate): WeekRecap = WeekRecap.of(
        monday, performanceMode, outings, claimedChallenges,
        if (real) generatedRuns.indices.map { demoTimes.getOrNull(it) ?: System.currentTimeMillis() / 1000 } else emptyList(),
    )

    /** Km écrits sur l'image du bilan (choix du joueur, gardé d'une semaine à l'autre). */
    var recapKm by mutableStateOf(prefs.getBoolean("recap_km", true))
        private set

    fun showRecapKm(on: Boolean) {
        recapKm = on
        prefs.edit().putBoolean("recap_km", on).apply()
    }

    fun challenges(tab: Int): List<Challenge> = Challenges.list(tab, performanceMode, outings, claimedChallenges)

    /** Défis Solo déjà récupérés (espace « Défi réalisé »). */
    fun achievedChallenges(): List<Challenges.Achieved> = Challenges.achieved(performanceMode, outings, claimedChallenges)

    /** Récupère les éclats d'un défi réussi, une seule fois par période. */
    fun claimChallenge(c: Challenge): Boolean {
        if (!c.done || c.key.isEmpty() || c.key in claimedChallenges) return false
        claimedChallenges = claimedChallenges + c.key
        shards += c.shards
        prefs.edit().putInt("shards", shards).putStringSet("challenges_claimed", claimedChallenges).apply()
        return true
    }

    /** Défis réussis dont les éclats attendent d'être récupérés, et compagnons de saison à accueillir. */
    val challengesToClaim: Int get() = Challenges.all(performanceMode, outings, claimedChallenges).count { it.done && !it.claimed } + companionsWaiting.size
    /**
     * Récap des dernières sorties comptées, de la plus récente à la plus ancienne : vraies sorties
     * Strava (avec leur nom) ou, en mode démo, les courses simulées puis l'historique d'exemple.
     */
    val recentRuns: List<RecentRun>
        get() {
            if (real) {
                val names = StravaStore.names(prefs)
                return stravaRuns.takeLast(30).reversed().map { r ->
                    RecentRun(
                        names[r.id]?.takeIf { it.isNotBlank() } ?: if (r.running) "Course" else "Marche",
                        Weeks.whenLabel(r.start), r.km, r.elevation, if (r.running) r.metrics.paceSec else null,
                        r.xp, !r.running, r.id,
                    )
                }
            }
            return demoRuns.reversed().map { RecentRun("Course de démo", "démo", it.km, it.elevation, it.paceSec, Activity("", it.km, "Run", "").xp, false) } +
                Demo.recent.map { RecentRun(it.title, it.whenLabel, it.km, null, null, it.xp, it.sport != "Run", manual = it.manual) }
        }

    /** Semaines d'affilée avec au moins une sortie (les semaines pardonnées par un joker ne la cassent pas). */
    val streakWeeks: Int
        get() = if (real) Weeks.streak(stravaRuns.filter { it.counted }.map { it.start }, Club.jokerWeeks(claimedChallenges)) else Demo.streakWeeks
    /** Série sans joker : un badge ne s'achète pas. */
    private val honestStreak: Int get() = Weeks.streak(stravaRuns.filter { it.counted }.map { it.start })
    /** Dernière sortie (null si aucune sortie Strava récente). */
    val lastActivity: Activity?
        get() = if (real) {
            val gen = generatedRuns.lastOrNull()
            val genAt = demoTimes.getOrNull(generatedRuns.size - 1) ?: 0L
            if (gen != null && genAt >= (stravaRuns.lastOrNull()?.start ?: 0L)) Activity(GENERATED_TITLE, gen.km, "Run", Weeks.whenLabel(genAt))
            else stravaRuns.lastOrNull()?.let {
                val title = prefs.getString(StravaStore.LAST_TITLE, null)?.takeIf { t -> t.isNotBlank() } ?: if (it.running) "Course" else "Marche"
                Activity(title, it.km, if (it.running) "Run" else it.sport, Weeks.whenLabel(it.start), it.manual)
            }
        } else {
            demoRuns.lastOrNull()?.let { Activity("Course détectée (démo)", it.km, "Run", "à l’instant") } ?: Demo.lastActivity
        }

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
            if (real) return RunStats(totalKm, stravaRuns.filter { it.counted && it.running }.map { it.km } + generatedRuns.map { it.km }, honestStreak)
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
        demoTimes = demoTimes.take(demoRuns.size) + System.currentTimeMillis() / 1000
        demoRuns = demoRuns + run
        records = records.with(run).also { saveRecords(it) }
        val fresh = Badges.unlocked(stats).filter { it.id !in had }
        newBadges = fresh
        prefs.edit()
            .putString("demo_runs3", demoRuns.joinToString(",") { it.encode() })
            .putString("demo_times", demoTimes.joinToString(","))
            .putString("new_badges", fresh.joinToString(",") { it.id })
            .apply()
        val xp = Activity("", run.km, "Run", "").xp
        if (!notificationsOn || !RunNotifier.notifyRun(context, sp, run.km, xp, fresh.firstOrNull()?.title)) walk = walkFor(run.km, xp)
    }

    /** Balade de la course qui vient d'être ajoutée (la dernière), avec ses jauges avant et après. */
    private fun walkFor(km: Double, xp: Int): WalkRun {
        val runs = runs
        val last = runs.lastOrNull()
        val before = (totalKm - km).coerceAtLeast(0.0)
        val weekBefore = (weekKm - km).coerceAtLeast(0.0)
        // Défis avant et après : sans la sortie la plus récente, puis avec.
        val all = outings.sortedBy { it.start }
        val cAfter = Challenges.all(performanceMode, all, claimedChallenges)
        val cBefore = Challenges.all(performanceMode, all.dropLast(1), claimedChallenges)
        // Course faite pendant une Expédition : la balade la montre dans son biome.
        val leg = expedition?.let { x ->
            all.lastOrNull()?.takeIf { it.start >= x.startedAt }?.let { ExpeditionLeg(x.expedition, (x.km - it.km).coerceAtLeast(0.0), it.km) }
        }
        if (last == null || kotlin.math.abs(last.km - km) > 0.05) {
            return WalkRun(km, xp, before, weekBefore, gaugesBefore = gauges, gaugesAfter = gauges, challengesBefore = cBefore, challengesAfter = cAfter, leg = leg)
        }
        val hist = GaugeRules.history(runs)
        return WalkRun(
            km, xp, before, weekBefore, run = last, previous = runs.getOrNull(runs.size - 2),
            gaugesBefore = hist.getOrNull(hist.size - 2) ?: Gauges.FULL, gaugesAfter = hist.last(),
            challengesBefore = cBefore, challengesAfter = cAfter, leg = leg,
        )
    }

    /** Dernière sortie à revoir en balade 3D (null s'il n'y en a pas). */
    val canReplay: Boolean get() = lastActivity != null && species != null

    /**
     * Rejoue la balade 3D de la dernière sortie (Strava, générée ou de démo), avec son récap :
     * jauges et défis avant et après. Les badges déjà annoncés ne reviennent pas.
     */
    fun replayLastRun() {
        val act = lastActivity ?: return
        if (species == null) return
        newBadges = emptyList()
        walk = walkFor(act.km, act.xp).copy(replay = true)
    }

    fun closeWalk() {
        walk = null
    }
    val level: Int get() = Progression.levelForKm(totalKm)

    fun chooseSpecies(s: Species) {
        if (!ownsSpecies(s)) return
        // La sauvegarde ne garde pas un compagnon prêté par le GOD mode.
        val own = if (reallyOwns(s)) s else species?.takeIf { reallyOwns(it) }
        if (own != null) prefs.edit().putString(Progress.OWN_SPECIES, own.id).apply()
        species = s
        prefs.edit().putString("species", s.id).putBoolean("player_dirty", true).apply()
        if (playerTag != null) syncPlayer()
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
        val session = if (real) StravaSync.Session(prefs) else null
        stravaRuns = emptyList()
        stravaMessage = null
        species = null
        strava = StravaStatus.NONE
        onboardingStep = 0
        demoRuns = emptyList()
        demoTimes = emptyList()
        claimedChallenges = emptySet()
        godMode = false
        clubTrial = false
        walk = null
        newBadges = emptyList()
        shards = Cosmetics.DEMO_SHARDS
        owned = emptySet()
        ownedSpecies = emptySet()
        equipped = emptyMap()
        hiddenFoundDay = -1L
        records = Records()
        notificationsOn = true
        referral = null
        bonusMessage = null
        // Le compte joueur (clé, pseudo#code) survit à « Recommencer ».
        val key = prefs.getString(Players.KEY, null)
        prefs.edit().clear().apply { if (key != null) putString(Players.KEY, key) }
            .apply { if (session != null) putLong(Progress.WIPE, session.athlete) }
            .putString(Players.PSEUDO, pseudo).putString(Players.TAG_CODE, playerTag).apply()
        showGuide(Guide.entries.first())
        if (session != null) {
            val ctx = app
            scope.launch(Dispatchers.IO) { StravaSync.close(ctx, session) }
        }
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
        intent?.getStringExtra(EXTRA_CLUB)?.let { screen ->
            intent.removeExtra(EXTRA_CLUB)
            clubOpen = screen == "club"
            expeditionsOpen = screen == "expeditions"
            studioOpen = screen == "studio"
            weekRecapOpen = screen == "bilan"
            return
        }
        if (intent?.getBooleanExtra(EXTRA_REPLAY, false) == true) {
            intent.removeExtra(EXTRA_REPLAY)
            replayLastRun()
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
            intent?.setData(null)
            val code = data.getQueryParameter("code")
            if (code == null) {
                stravaMessage = if (data.getQueryParameter("error") == "access_denied") "Connexion Strava annulée." else "Strava n’a pas répondu comme prévu."
                return
            }
            connectStrava(code, data.getQueryParameter("scope"))
        }
    }

    /** Relit ce que la synchronisation de fond a pu changer (sorties, records, statut). */
    fun reload() {
        strava = loadStatus()
        guide = loadGuide()
        val fresh = StravaStore.runs(prefs)
        // Nouvelles sorties arrivées en arrière-plan : l'ancien message (import…) n'a plus lieu d'être.
        if (fresh.size != stravaRuns.size && !stravaBusy) stravaMessage = null
        stravaRuns = fresh
        records = loadRecords()
        // Relecture complète en attente : badges annoncés seulement une fois toutes les sorties revenues.
        if (real && !prefs.getBoolean(StravaStore.FULL_IMPORT, false)) announceBadges(initial = false)
    }

    // Progression sauvegardée sur le serveur (Progress.kt), rattachée au compte Strava.
    private var progressJob: kotlinx.coroutines.Job? = null
    /** Référence gardée ici : les préférences ne retiennent pas leurs observateurs. */
    private val progressWatcher = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (real && Progress.watches(key)) {
            progressJob?.cancel()
            progressJob = scope.launch {
                kotlinx.coroutines.delay(3_000)
                launch(Dispatchers.IO) { Progress.upload(app) }
            }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(progressWatcher)
    }

    /** Relit ce qu'une progression restaurée a remplacé dans les préférences. */
    private fun reloadGame() {
        species = Species.fromId(prefs.getString("species", null))
        pseudo = prefs.getString(Players.PSEUDO, null)
        playerTag = prefs.getString(Players.TAG_CODE, null)
        shards = prefs.getInt("shards", Cosmetics.DEMO_SHARDS)
        owned = prefs.getStringSet("owned", emptySet())!!.toSet()
        ownedSpecies = prefs.getStringSet("owned_species", emptySet())!!.toSet()
        equipped = CosmeticSlot.entries.mapNotNull { sl -> prefs.getString("eq_" + sl.name, null)?.let { sl to it } }.toMap()
        claimedChallenges = prefs.getStringSet("challenges_claimed", emptySet())!!.toSet()
        performanceMode = prefs.getBoolean("perf", false)
        guide = loadGuide()
        friends = null
    }

    /**
     * Envoie la progression si elle a changé. Première fois depuis la connexion (ou la mise à jour
     * de l'app) : consulte d'abord la sauvegarde existante et la réunit avec ce téléphone.
     */
    fun syncProgress() {
        if (!real) return
        scope.launch {
            val restored = withContext(Dispatchers.IO) { Progress.link(app).also { Progress.upload(app) } }
            if (restored) {
                reloadGame()
                syncStrava(manual = true)
            }
        }
    }

    /**
     * Badges gagnés par de vraies sorties : annoncés à la fin de la balade suivante. À l'import
     * des 30 premiers jours, ceux déjà mérités sont notés sans annonce.
     */
    private fun announceBadges(initial: Boolean) {
        val unlocked = Badges.unlocked(stats).map { it.id }
        val known = prefs.getStringSet("badges_known", null)
        if (initial || known == null) {
            prefs.edit().putStringSet("badges_known", unlocked.toSet()).apply()
            return
        }
        val fresh = unlocked.filter { it !in known }
        if (fresh.isEmpty()) return
        newBadges = (newBadges + fresh.mapNotNull { Badges.byId(it) }).distinctBy { it.id }
        prefs.edit()
            .putStringSet("badges_known", known + fresh)
            .putString("new_badges", newBadges.joinToString(",") { it.id })
            .apply()
    }

    private fun connectStrava(code: String, scope: String?) {
        if (stravaBusy) return
        stravaBusy = true
        stravaMessage = "Connexion à Strava…"
        this.scope.launch {
            val r = withContext(Dispatchers.IO) { StravaSync.connect(app, code, scope) }
            stravaBusy = false
            // Même si l'import a échoué, une progression a pu être restaurée.
            if (r.restored) reloadGame()
            if (r.error != null) {
                stravaMessage = r.error
                return@launch
            }
            prefs.edit().remove(StravaStore.LOST).apply()
            updateStrava(StravaStatus.AUTHORIZED)
            stravaRuns = StravaStore.runs(prefs)
            records = loadRecords()
            if (species != null) onboardingStep = 2
            announceBadges(initial = true)
            refreshBonus(force = true)
            syncProgress()
            val n = r.added.size
            stravaMessage = if (r.restored) "Bon retour${pseudo?.let { " $it" } ?: ""} ! Ta progression est de retour."
            else if (pseudo == null) "Strava est relié. Pas encore de progression pour ce compte : choisis ton pseudo pour commencer."
            else when (n) {
                0 -> "Strava est relié ! Ta prochaine sortie fera avancer ${species?.label ?: "ton compagnon"}."
                1 -> "Strava est relié : 1 sortie importée."
                else -> "Strava est relié : $n sorties importées."
            }
        }
    }

    /**
     * Cherche les nouvelles sorties (au retour dans l'app, ou à la demande). Une nouvelle course
     * envoie la notification ; si les notifications sont coupées, la balade s'ouvre directement.
     */
    fun syncStrava(manual: Boolean = false) {
        if (!real || stravaBusy) return
        if (!manual && System.currentTimeMillis() - stravaLastSync < 10 * 60_000) return
        stravaBusy = true
        if (manual) stravaMessage = "Synchronisation…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { StravaSync.sync(app) }
            stravaBusy = false
            if (r.initial) {
                stravaRuns = StravaStore.runs(prefs)
                announceBadges(initial = true)
            }
            reload()
            // Après la synchronisation : une sortie pas encore lue ne doit pas coûter un joker.
            if (r.error == null) useJokers()
            stravaMessage = r.error ?: if (r.initial) "Ta progression sauvegardée est de retour." else if (manual) {
                if (r.added.isEmpty()) "Aucune nouvelle sortie." else "${r.added.size} nouvelle(s) sortie(s) !"
            } else null
            val newest = r.added.lastOrNull()
            if (newest != null && !r.initial && (!notificationsOn || RunNotifier.needsPermission(app))) walk = walkFor(newest.km, newest.xp)
            // Progression restaurée pendant cette vérification : toutes ses sorties sont à relire.
            if (r.error == null && !r.initial && prefs.getBoolean(StravaStore.FULL_IMPORT, false)) syncStrava(manual = true)
        }
    }

    /** Débranche Strava (accès révoqué chez Strava) et repasse en mode démo. */
    fun disconnectStrava() {
        stravaBusy = true
        scope.launch {
            withContext(Dispatchers.IO) { Progress.upload(app); StravaSync.disconnect(app) }
            stravaBusy = false
            stravaRuns = emptyList()
            referral = null
            prefs.edit().remove("badges_known").remove(Bonus.REFERRAL).apply()
            updateStrava(StravaStatus.NONE)
            stravaMessage = "Strava est débranché : reconnecte-toi pour continuer."
        }
    }
}

object Strava {
    const val REDIRECT_URI = "kilomorph://kilomorph.app/strava"
    /** Politique de confidentialité, à côté du serveur sur l'hébergement OVH. */
    const val PRIVACY_URL = "https://evolutechs.fr/kilomorph/confidentialite.html"
    val clientId: String get() = BuildConfig.STRAVA_CLIENT_ID
    /** Serveur Kilomorph (hébergement OVH) qui garde le Client Secret. */
    val serverUrl: String get() = debugServer ?: BuildConfig.SERVER_URL
    /** API Strava (remplaçable par un faux Strava dans les vérifications sur émulateur). */
    val apiBase: String get() = debugApi ?: "https://www.strava.com/api/v3"

    @Volatile private var debugServer: String? = null
    @Volatile private var debugApi: String? = null

    /** Versions de test seulement : adresses de remplacement lues dans les préférences. */
    fun loadDebug(p: android.content.SharedPreferences) {
        if (!BuildConfig.DEBUG) return
        debugServer = p.getString("debug_server", null)
        debugApi = p.getString("debug_strava_api", null)
    }
    val configured: Boolean get() = clientId.isNotBlank() && serverUrl.isNotBlank()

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
        "Envoie le Client ID à Claude. Le Client Secret reste privé : il va dans config.php sur le serveur OVH, jamais dans l’app.",
    )
}
