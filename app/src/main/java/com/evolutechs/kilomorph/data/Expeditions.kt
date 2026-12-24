package com.evolutechs.kilomorph.data

import java.time.LocalDate

/**
 * Une Expédition : voyage court dans un biome lointain, en plus du Grand Voyage. Les mêmes km font
 * avancer les deux. [chapters] : le carnet de voyage, 4 pages ouvertes au départ, au tiers, aux deux
 * tiers et à l'arrivée. [trophy] : déco d'île gagnée à l'arrivée (tools/trophies/trophies.py).
 */
enum class Expedition(
    val id: String,
    val title: String,
    val biome: Biome,
    val km: Double,
    val trophy: String,
    val shards: Int,
    /** Offerte à tous ; les autres partent avec le Club. */
    val free: Boolean,
    /** Date d'ouverture : une nouvelle Expédition chaque mois. */
    val opens: LocalDate,
    val pitch: String,
    val chapters: List<Pair<String, String>>,
) {
    DESERT(
        "desert", "Le marathon des mirages", Biome.DESERT, 42.0, "trophee_desert", 150, true, LocalDate.of(2026, 12, 1),
        "Un marathon en plusieurs sorties, sur la piste d’une oasis qui recule.",
        listOf(
            "La première dune" to "Le sable garde nos empreintes le temps de trois foulées. Au loin, une oasis scintille. Je parie qu’on y sera pour le goûter.",
            "L’oasis qui recule" to "Plus on avance, plus elle s’éloigne. J’ai demandé mon chemin à un cactus. Il n’a rien dit, mais il pointait vers l’est.",
            "La nuit des étoiles" to "Le désert est glacé la nuit. Les étoiles dessinent une flèche, exactement dans notre direction. Je n’ose plus parler de hasard.",
            "L’eau, la vraie" to "Elle existe ! L’oasis n’était pas un mirage, elle attendait juste quelqu’un d’assez têtu. Quarante-deux kilomètres de têtu, pour être précis.",
        ),
    ),
    VOLCAN(
        "volcan", "Au cœur du volcan", Biome.VOLCAN, 42.0, "trophee_volcan", 200, false, LocalDate.of(2026, 12, 1),
        "Descends dans les Terres de Feu avant que la montagne se réveille.",
        listOf(
            "La roche tiède" to "Le sol est chaud sous mes pieds. Rien d’inquiétant, paraît-il. La montagne ronfle, et tant qu’elle ronfle, elle dort.",
            "Le pont de basalte" to "Une rivière de lave, un pont large comme deux foulées. J’ai regardé droit devant. Toi aussi, je l’ai vu.",
            "Le ronflement s’arrête" to "Silence. Plus un grondement. Je crois qu’on l’a réveillée. On accélère un peu ?",
            "Le cratère" to "Au sommet, la montagne nous a regardés, puis elle a soufflé trois étincelles. Je les ai gardées. Je crois que c’était un bravo.",
        ),
    ),
    JUNGLE(
        "jungle", "La canopée perdue", Biome.JUNGLE, 100.0, "trophee_jungle", 350, false, LocalDate.of(2026, 12, 1),
        "Cent kilomètres sous les feuilles, à la recherche du totem qui rit.",
        listOf(
            "Sous les feuilles" to "Ici, le ciel est vert. Quelqu’un a laissé une marque sur un tronc : un visage qui sourit. On le suit.",
            "Le deuxième sourire" to "Encore un visage, plus grand. Et un rire, loin devant. Les oiseaux se sont tus pour écouter nos pas.",
            "La pluie chaude" to "Il pleut si fort que le chemin est devenu ruisseau. On court dedans. Le rire est tout proche maintenant.",
            "Le totem" to "C’était lui, avec ses deux visages empilés. Il riait parce que personne n’était venu depuis cent ans. On lui a promis de revenir.",
        ),
    ),
    CANYON(
        "canyon", "Les échos du canyon", Biome.CANYON, 100.0, "trophee_canyon", 350, false, LocalDate.of(2027, 1, 1),
        "Un canyon qui répète tout, sauf une phrase.",
        listOf(
            "Bonjour, jour, jour" to "J’ai crié bonjour, le canyon a répondu trois fois. Il a une bonne mémoire et beaucoup de temps libre.",
            "La phrase manquante" to "J’ai crié « on n’y arrivera jamais ». Rien. Pas un écho. Le canyon refuse de répéter les bêtises.",
            "Le lit de la rivière" to "La rivière a mis des millions d’années à creuser ce passage. Elle aussi avançait un petit bout à la fois.",
            "L’arche rouge" to "Sous l’arche, j’ai crié « on l’a fait ». Cette fois, l’écho a duré jusqu’au soir.",
        ),
    ),
    TOUNDRA(
        "toundra", "La traversée blanche", Biome.TOUNDRA, 100.0, "trophee_toundra", 350, false, LocalDate.of(2027, 2, 1),
        "Cent kilomètres de neige pour retrouver une lumière verte.",
        listOf(
            "La neige qui craque" to "Chaque pas fait le bruit d’un biscuit. J’ai froid au nez, mais je n’échangerais ma place avec personne.",
            "Le lac gelé" to "On a traversé sans parler. Sous la glace, quelque chose nous suivait. Un gros poisson curieux, j’espère.",
            "Le grand blanc" to "Plus d’horizon, plus de haut ni de bas. Heureusement, nos traces derrière nous formaient une ligne presque droite.",
            "L’aurore" to "Le ciel s’est allumé en vert, d’un coup. La lumière dansait au rythme de notre respiration. On est restés longtemps.",
        ),
    ),
    CIMES(
        "cimes", "L’ascension céleste", Biome.CIMES, 250.0, "trophee_cimes", 700, false, LocalDate.of(2027, 3, 1),
        "Deux cent cinquante kilomètres pour décrocher une étoile. Au sens propre.",
        listOf(
            "Le premier nuage" to "On peut marcher dessus. C’est mou, un peu frais, et ça sent la pluie. J’ai rebondi deux fois, par curiosité.",
            "Les îles suspendues" to "D’en bas, on dirait des cailloux. D’ici, chacune a son arbre, son ruisseau et son vent à elle.",
            "Là où l’air est mince" to "On va moins vite, et ce n’est pas grave. Ici, même les oiseaux font des pauses.",
            "L’étoile" to "Elle était juste là, à portée de main, tiède. Elle a dit qu’elle attendait un coureur pour descendre un peu. Alors on la ramène à la maison.",
        ),
    );

    fun isOpen(today: LocalDate = LocalDate.now()): Boolean = today >= opens

    companion object {
        fun byId(id: String?): Expedition? = entries.firstOrNull { it.id == id }
        /** km où s'ouvre la page [i] du carnet. */
        fun pageKm(e: Expedition, i: Int): Double = e.km * i / 3.0
    }
}

/** Expédition en cours : partie à [startedAt] (secondes epoch), [km] parcourus depuis. */
data class ExpeditionRun(val expedition: Expedition, val startedAt: Long, val km: Double) {
    val done: Boolean get() = km >= expedition.km - 1e-6
    val fraction: Float get() = (km / expedition.km).toFloat().coerceIn(0f, 1f)
    val left: Double get() = (expedition.km - km).coerceAtLeast(0.0)
    /** Pages du carnet déjà ouvertes (1 au départ, 4 à l'arrivée). */
    val pages: Int get() = pagesAt(expedition, km)

    companion object {
        fun pagesAt(e: Expedition, km: Double): Int = (0..3).count { km >= Expedition.pageKm(e, it) - 1e-6 }
    }
}

/** Étape d'une Expédition franchie par une course : km dans l'Expédition avant la course, km ajoutés. */
data class ExpeditionLeg(val expedition: Expedition, val kmBefore: Double, val km: Double) {
    val kmAfter: Double get() = kmBefore + km
    val finished: Boolean get() = kmBefore < expedition.km && kmAfter >= expedition.km - 1e-6
    /** Pages du carnet ouvertes pendant cette course. */
    val newPages: IntRange get() = ExpeditionRun.pagesAt(expedition, kmBefore) until ExpeditionRun.pagesAt(expedition, kmAfter)
}
