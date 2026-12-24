package com.evolutechs.kilomorph.data

/** Élément de l'écran qu'une étape du guide met en lumière. */
enum class GuideSpot { LEVEL, CHALLENGES, GAUGES, SHARDS, JOURNEY }

/**
 * Guide de première visite : le compagnon présente l'essentiel, une étape par onglet, puis le Grand
 * Voyage. Proposé une seule fois, à la fin de l'accueil d'une nouvelle partie ; jamais après une
 * progression restaurée ni une mise à jour de l'app. Il se relance depuis le Profil.
 */
enum class Guide(val tab: Int, val spot: GuideSpot, val title: String) {
    LEVEL(0, GuideSpot.LEVEL, "Salut, on court ensemble !"),
    CHALLENGES(1, GuideSpot.CHALLENGES, "Relève des défis"),
    GAUGES(2, GuideSpot.GAUGES, "Garde-moi en forme"),
    SHOP(3, GuideSpot.SHARDS, "Dépense tes éclats"),
    JOURNEY(0, GuideSpot.JOURNEY, "Et on part loin");

    val last: Boolean get() = this == entries.last()

    fun text(shards: Int): String = when (this) {
        LEVEL -> "Chaque kilomètre que tu cours me rapporte de l’expérience. Mon niveau et tes km se lisent ici."
        CHALLENGES -> "Cours, puis reviens ici récupérer tes éclats. Solo pour toi, Amis pour retrouver tes proches, Saison pour une longue route de lots."
        GAUGES -> "Chaque course est comparée à la précédente. Plus de km, plus de dénivelé ou une meilleure allure, et mes jauges remontent."
        SHOP -> "Tu as ${Fmt.int(shards)} éclats. Touche un objet et je l’essaie tout de suite, avant que tu l’achètes."
        JOURNEY -> "Tes km nous font traverser ${Fmt.kmShort(Journey.LENGTH_KM)} km de paysages. Enregistre ta prochaine sortie avec Strava, je m’occupe du reste !"
    }

    companion object {
        /** Préférence : étape à montrer ; absente quand le guide n'est pas (ou plus) à faire. */
        const val STEP = "guide_step"

        /** Étape du guide dédiée à l'onglet [tab], s'il y en a une. */
        fun forTab(tab: Int): Guide? = entries.firstOrNull { it.tab == tab }
    }
}
