package com.evolutechs.kilomorph.data

import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

/** Les quatre compagnons de départ (game design v1). */
enum class Species(
    val id: String,
    val label: String,
    val element: String,
    val accent: Color,
    val descriptions: List<String>,
) {
    BRAISE(
        "braise", "Braise", "Feu", Color(0xFFFFB08F),
        listOf(
            "Un œuf tiède aux couleurs du feu. Il bouge à chaque sortie.",
            "Une salamandre pataude, grosse tête et gros yeux.",
            "Premières épines et petits moignons d’ailes.",
            "Cou allongé, cornes, ailes repliées. Sa branche se dessine.",
            "Ailes déployées : il prend son envol.",
            "Veines de lave sur le poitrail, une vraie carrure de dragon.",
            "Yeux de braise et étincelles en orbite.",
        ),
    ),
    SYLVE(
        "sylve", "Sylve", "Forêt", Color(0xFF9FE3B0),
        listOf(
            "Un œuf moussu d’où pointe une jeune pousse.",
            "Un faon de mousse aux grands yeux, encore titubant.",
            "Une collerette de feuilles et des oreilles qui se dressent.",
            "Premiers bois couverts de feuilles. Sa branche se dessine.",
            "Ses bois fleurissent : il porte la forêt sur sa tête.",
            "Une ramure majestueuse, des baies au bout des bois.",
            "Grand cerf-arbre, sa ramure brille dans la nuit.",
        ),
    ),
    GALET(
        "galet", "Galet", "Pierre", Color(0xFFC9D3E3),
        listOf(
            "Un galet tiède, veiné de cristal.",
            "Un petit caillou sur pattes, têtu et curieux.",
            "Un premier cristal pousse sur sa carapace.",
            "Corne de pierre et queue en massue. Sa branche se dessine.",
            "Une carapace massive hérissée de cristaux.",
            "Une forêt de cristaux luisants sur le dos.",
            "Golem de montagne, éclats de cristal en orbite.",
        ),
    ),
    BRISE(
        "brise", "Brise", "Vent", Color(0xFF9ED8F5),
        listOf(
            "Un œuf léger comme un nuage, une plume au sommet.",
            "Un oisillon de nuage qui flotte déjà.",
            "De petites ailes de plumes, un corps qui s’étire.",
            "Corps ailé, aigrette au vent. Sa branche se dessine.",
            "Grandes ailes déployées : il chevauche les vents.",
            "Plumes dorées et longues moustaches d’orage.",
            "Phénix des tempêtes, éclats de lumière en orbite.",
        ),
    ),
    /** Compagnon de test : modèle 3D importé (GLB Pixabay, licence Pixabay), rigué par tools/glb-import. */
    CITROUILLE(
        "citrouille", "Citrouille", "Test", Color(0xFFFFB066),
        listOf(
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
            "Compagnon de test : un petit bonhomme citrouille et sa lanterne.",
        ),
    );

    companion object {
        fun fromId(id: String?): Species? = entries.firstOrNull { it.id == id }
    }
}

/** Courbe de niveaux et stades : km(n) = 1,2 × (n − 1)², 50 niveaux, 7 stades. */
object Progression {
    const val MAX_LEVEL = 50
    const val XP_PER_KM_RUN = 100
    const val XP_PER_KM_WALK = 50

    val stageNames = listOf("Œuf", "Éclosion", "Jeune", "Aguerri", "Champion", "Héros", "Légende")
    val stageLevels = listOf(1, 4, 7, 12, 19, 30, 47)

    fun kmForLevel(level: Int): Double = 1.2 * (level - 1) * (level - 1)

    fun levelForKm(km: Double): Int = min(MAX_LEVEL, floor(sqrt(km / 1.2)).toInt() + 1)

    fun stageForLevel(level: Int): Int = stageLevels.indexOfLast { level >= it } + 1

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
)

/** Données de démonstration, utilisées tant que Strava n'est pas relié. */
object Demo {
    const val totalKm = 218.4
    const val weekKm = 23.4
    const val streakWeeks = 5
    const val passTier = 9
    const val shards = 340

    val lastActivity = Activity("Sortie du matin", 8.2, "Run", "il y a 2 h")
    val recent = listOf(
        lastActivity,
        Activity("Footing du jeudi", 6.0, "Run", "jeudi"),
        Activity("Rando au lac", 9.2, "Hike", "mardi"),
        Activity("Tapis saisi à la main", 5.0, "Run", "lundi", manual = true),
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

    data class Tier(val n: Int, val free: String, val premium: String)

    val tiers = listOf(
        Tier(8, "20 éclats", "Bonnet"),
        Tier(9, "—", "Traînée"),
        Tier(10, "Cape", "Émote"),
        Tier(11, "—", "Aura bleue"),
        Tier(12, "—", "Masque"),
    )

    data class ShopItem(val species: Species, val stage: Int, val name: String, val price: Int)

    val shop = listOf(
        ShopItem(Species.BRISE, 5, "Écharpe", 120),
        ShopItem(Species.SYLVE, 6, "Couronne", 250),
        ShopItem(Species.GALET, 5, "Lunettes", 90),
        ShopItem(Species.BRAISE, 6, "Bandeau", 60),
    )
}
