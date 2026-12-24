package com.evolutechs.kilomorph.data

import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Les compagnons : ceux de saison sont des dessins originaux (tools/seasons) ; les autres, des modèles 3D importés (GLB Pixabay, licence Pixabay : usage commercial
 * et modifications autorisés), riggés et animés par tools/glb-import. Pas d'évolution :
 * chaque compagnon garde la même apparence, sa forme suit les trois jauges.
 */
enum class Species(
    val id: String,
    val label: String,
    val element: String,
    val accent: Color,
    val description: String,
    /** Prix en éclats dans la boutique ; 0 = compagnon gratuit (choix de départ). */
    val price: Int = 0,
    /** Mois où commence la saison qui le fait gagner (12, 3, 6 ou 9) ; 0 : pas un compagnon de saison. */
    val season: Int = 0,
) {
    // Les 4 coureurs gratuits (personnages Quaternius CC0, tenues route et trail).
    COUREUSE_ROUTE("coureuse_route", "Coureuse route", "Route", Color(0xFFC6F432), "Débardeur, dossard et bandeau : elle vise le chrono."),
    COUREUSE_TRAIL("coureuse_trail", "Coureuse trail", "Trail", Color(0xFFE8743B), "Gilet d’hydratation et flasques : elle avale les sentiers."),
    COUREUR_ROUTE("coureur_route", "Coureur route", "Route", Color(0xFF5EA8FF), "T-shirt léger, dossard et baskets fluo : prêt pour le 10 km."),
    COUREUR_TRAIL("coureur_trail", "Coureur trail", "Trail", Color(0xFFE86A2C), "Sac d’hydratation et manchons : rien ne l’arrête."),
    // Compagnons de la boutique.
    CITROUILLE("citrouille", "Citrouille", "Halloween", Color(0xFFFFB066), "Un petit bonhomme citrouille, sa lanterne à la main.", 600),
    RATON("raton", "Raton", "Pantouflard", Color(0xFFFF8A5C), "Un raton laveur en peignoir, jamais sans son café.", 600),
    SQUELETTE("squelette", "Squelette", "Câline", Color(0xFFFFD166), "Une petite squelette coquette qui serre son ami fantôme.", 700),
    ROBOT("robot", "Robot", "Mécanique", Color(0xFFF2C14E), "Un petit robot à antennes, curieux de tout.", 600),
    TAUREAU("taureau", "Taureau", "Costaud", Color(0xFFD9935A), "Un taureau trapu au regard bougon, increvable.", 800),
    ESPRIT("esprit", "Esprit des bois", "Forêt", Color(0xFF9FE3B0), "Un esprit de la forêt tout rond, qui se dandine.", 700),
    POUPEE("poupee", "Poupée de toile", "Lanterne", Color(0xFFC9B79C), "Une poupée de toile encapuchonnée, qui trottine.", 700),
    FANTOME("fantome", "Fantôme", "Spectre", Color(0xFF8FE38A), "Un spectre griffu qui file au ras du sol.", 800),
    FAUCHEUSE("faucheuse", "Faucheuse", "Mystère", Color(0xFF4FC3C7), "Une petite faucheuse qui flotte, sa tasse à la main.", 900),
    DRAGONNET("dragonnet", "Dragonnet", "Nuage", Color(0xFFFF8FA3), "Un bébé dragon qui voyage sur son nuage.", 900),
    // Compagnons de saison : jamais vendus, ils se gagnent au bout de la route de leur saison.
    BOREAL("boreal", "Boréal", "Hiver", Color(0xFF7FE3D0), "Un renard polaire dont la queue s’allume comme une aurore.", season = 12),
    PETALE("petale", "Pétale", "Printemps", Color(0xFFFF9DB8), "Une lapine aux oreilles en pétales, une corolle autour du cou.", season = 3),
    SOLAL("solal", "Solal", "Été", Color(0xFFFFB43C), "Un lionceau à la crinière de soleil, qui réchauffe la foulée.", season = 6),
    NOISETTE("noisette", "Noisette", "Automne", Color(0xFFF07A3C), "Un écureuil à la queue en feuille d’érable, son gland à la main.", season = 9);

    val seasonal: Boolean get() = season != 0
    val free: Boolean get() = price == 0 && !seasonal
    /** Où se gagne un compagnon de saison. */
    val source: String get() = when (season) { 12 -> "Route d’hiver"; 3 -> "Route de printemps"; 6 -> "Route d’été"; 9 -> "Route d’automne"; else -> "" }

    companion object {
        fun fromId(id: String?): Species? = entries.firstOrNull { it.id == id }
        fun ofSeason(startMonth: Int): Species = entries.first { it.season == startMonth }
    }
}

/** Courbe de niveaux : km(n) = 1,2 × (n − 1)², 50 niveaux. */
object Progression {
    const val MAX_LEVEL = 50
    const val XP_PER_KM_RUN = 100
    const val XP_PER_KM_WALK = 50

    fun kmForLevel(level: Int): Double = 1.2 * (level - 1) * (level - 1)

    fun levelForKm(km: Double): Int = min(MAX_LEVEL, floor(sqrt(km / 1.2)).toInt() + 1)

    /** Part (0..1) du niveau courant déjà parcourue. */
    fun levelProgress(km: Double): Float {
        val lvl = levelForKm(km)
        if (lvl >= MAX_LEVEL) return 1f
        val a = kmForLevel(lvl)
        val b = kmForLevel(lvl + 1)
        return ((km - a) / (b - a)).toFloat().coerceIn(0f, 1f)
    }
}

/** Formats français : 218,4 km ; 1 009 km. */
object Fmt {
    fun km(v: Double): String =
        if (v >= 1000) String.format(Locale.FRANCE, "%,d km", v.toLong())
        else String.format(Locale.FRANCE, "%.1f km", v)

    fun kmShort(v: Double): String =
        if (v >= 1000) String.format(Locale.FRANCE, "%,d", v.toLong())
        else if (v == floor(v)) String.format(Locale.FRANCE, "%d", v.toLong())
        else String.format(Locale.FRANCE, "%.1f", v)

    fun int(v: Int): String = String.format(Locale.FRANCE, "%,d", v)

    /** Allure : 5:30 /km. */
    fun pace(secPerKm: Int): String = String.format(Locale.FRANCE, "%d:%02d /km", secPerKm / 60, secPerKm % 60)
}

data class Activity(
    val title: String,
    val km: Double,
    val sport: String,
    val whenLabel: String,
    val manual: Boolean = false,
) {
    val xp: Int
        get() = when {
            manual -> 0
            sport == "Run" || sport == "TrailRun" -> (km * Progression.XP_PER_KM_RUN).toInt()
            sport == "Walk" || sport == "Hike" -> (km * Progression.XP_PER_KM_WALK).toInt()
            else -> 0
        }
}

data class Challenge(
    val kind: String,
    val title: String,
    val reward: String,
    val pct: Int,
    val meta: String,
    /** Défis calculés (Challenges.kt) : identifiant, clé de période, éclats, réussi, récupéré. */
    val id: String = "",
    val key: String = "",
    val shards: Int = 0,
    val done: Boolean = false,
    val claimed: Boolean = false,
    /** Période affichée en intertitre dans l'onglet Défis (Aujourd’hui, Cette semaine…). */
    val period: String = "",
    /** Second lot des défis de saison, réservé au Club (0 : pas de second lot), et s'il est récupéré. */
    val clubShards: Int = 0,
    val clubClaimed: Boolean = false,
)

/** Données de démonstration, utilisées tant que Strava n'est pas relié. */
object Demo {
    const val totalKm = 218.4
    const val weekKm = 23.4
    const val streakWeeks = 5
    const val shards = 340

    val lastActivity = Activity("Sortie du matin", 8.2, "Run", "il y a 2 h")
    val recent = listOf(
        lastActivity,
        Activity("Footing du jeudi", 6.0, "Run", "jeudi"),
        Activity("Rando au lac", 9.2, "Hike", "mardi"),
        Activity("Tapis saisi à la main", 5.0, "Run", "lundi", manual = true),
    )

    /** Sorties d'exemple du mode démo pour les défis : aujourd'hui, hier, avant-hier. */
    fun baseOutings(now: Long): List<Outing> = listOf(
        Outing(now - 2 * 86_400 - 3_600, 9.2 * 0.5, 410, 9_900, false),
        Outing(now - 86_400 - 3_600, 6.0, 40, 2_010, true),
        Outing(now - 7_200, 8.2, 60, 2_700, true),
    )

    /** Historique de démo (courses passées) pour les badges. */
    val history = recent + listOf(
        Activity("Footing du dimanche", 9.4, "Run", "il y a 2 semaines"),
        Activity("Fractionné", 7.5, "Run", "il y a 2 semaines"),
        Activity("Tour du parc", 5.2, "Run", "il y a 3 semaines"),
    )

    /** Ligue privée « Les Lève-tôt » : km de la semaine des 11 autres membres. */
    val league = listOf(
        "Inès" to 41.0, "Tom" to 35.2, "Léa" to 30.1, "Malik" to 19.8, "Sam" to 17.5, "Jade" to 15.0,
        "Hugo" to 12.4, "Nina" to 10.0, "Paul" to 8.1, "Zoé" to 6.5, "Max" to 4.0,
    )
    const val LEAGUE_NAME = "Les Lève-tôt"
    const val MALIK_KM = 19.8
    const val INES_PCT = 64

    fun leagueRank(weekKm: Double): Int = 1 + league.count { it.second > weekKm }
    fun leagueSize(): Int = league.size + 1

    private fun pct(v: Double, goal: Double) = (v / goal * 100).toInt().coerceIn(0, 100)

    fun challenges(tab: Int, perf: Boolean, weekKm: Double = Demo.weekKm): List<Challenge> {
        val wk = Fmt.km(weekKm)
        return when (tab) {
            0 -> listOf(
                if (perf) Challenge("Hebdo", "30 km cette semaine", "+60 éclats", pct(weekKm, 30.0), "$wk sur 30 · finit dimanche 23 h 59")
                else Challenge("Hebdo", "2 sorties de 2 km cette semaine", "+60 éclats", 50, "1 sortie sur 2 · finit dimanche 23 h 59"),
                if (perf) Challenge("Mensuel", "120 km en décembre", "Bandeau Givre", pct(weekKm, 120.0), "$wk sur 120")
                else Challenge("Mensuel", "40 km en décembre", "Bandeau Givre", pct(weekKm, 40.0), "$wk sur 40"),
                Challenge("Quotidien", "Sortie du jour : au moins 3 km", "+20 éclats", 0, "Finit ce soir à minuit"),
            )
            1 -> listOf(
                Challenge("Duel", "Toi contre Malik, en km", "+80 éclats", (weekKm / (weekKm + MALIK_KM) * 100).toInt(), "Toi $wk · Malik ${Fmt.km(MALIK_KM)} · encore 1 jour"),
                Challenge(
                    if (perf) "Ligue · division 20 à 50 km" else "Ligue privée",
                    "$LEAGUE_NAME, ${leagueRank(weekKm)}${if (leagueRank(weekKm) == 1) "er" else "e"} sur ${leagueSize()}",
                    "Badge du mois",
                    ((leagueSize() - leagueRank(weekKm)) * 100 / (leagueSize() - 1)),
                    "Classement mensuel en km, jamais en XP",
                ),
                Challenge("Duel équitable", "Toi contre Inès, en % de l’objectif", "+50 éclats", pct(weekKm, 30.0), "Toi ${pct(weekKm, 30.0)} % · Inès $INES_PCT %"),
            )
            else -> listOf(
                Challenge("Saison Hiver · semaine 3 sur 8", "Route des Braises vers la Forêt", "Skin saisonnier", 30, "92 km sur 300 · version légère : 150 km"),
                Challenge("Événement", "Nuit la plus longue : 21 décembre", "Lanterne", 0, "Une sortie le 21 décembre suffit"),
                Challenge("Collectif", "Tous les coureurs : 1 million de km", "Fond d’écran Aurore", 44, "440 000 km sur 1 000 000"),
            )
        }
    }
}
