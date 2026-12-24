package com.evolutechs.kilomorph.data

import androidx.compose.ui.graphics.Color

/** Emplacements de cosmétiques : un seul objet porté par emplacement. */
enum class CosmeticSlot(val label: String, val hint: String) {
    CHAPEAU("Chapeaux", "Sur la tête de ton compagnon, partout dans l’app."),
    FAMILIER("Familiers", "Un petit compagnon qui vit sur ton île et te suit pendant tes balades."),
    DECO("Déco d’île", "Un objet posé sur l’île de ton compagnon."),
    ILE("Îles", "L’île flottante où vit ton compagnon."),
    EMOTE("Célébrations", "Sa façon de fêter l’arrivée d’une course."),
}

enum class Rarity(val label: String, val color: Color) {
    COMMUN("Commun", Color(0xFFA7BCC4)),
    RARE("Rare", Color(0xFF6CCBF2)),
    EPIQUE("Épique", Color(0xFFC08CFF)),
    LEGENDAIRE("Légendaire", Color(0xFFFFC94A)),
}

/**
 * Un cosmétique : purement visuel, il ne donne aucun avantage (règle du game design).
 * [pass] : ne s'achète pas, se gagne avec le Club (Club.objects) ou, si [trophy], au bout d'une Expédition.
 */
data class Cosmetic(
    val id: String,
    val slot: CosmeticSlot,
    val name: String,
    val rarity: Rarity,
    val price: Int,
    val swatch: Color,
    val pass: Boolean = false,
    /** Modèle 3D tiré d'un GLB (assets/models/shop/<id>.kmm, voir gl/ShopModels.kt). */
    val model: Boolean = false,
    /** Hauteur dans la scène (familier, déco) ou taille maximale (chapeau GLB), en hauteurs de compagnon. */
    val size: Float = 0f,
    /** Familier qui vole (plane au-dessus de l'île au lieu de sautiller). */
    val fly: Boolean = false,
    /** Trophée d'Expédition (Expeditions.kt). */
    val trophy: Boolean = false,
) {
    /** D'où vient un objet qui ne s'achète pas. */
    val source: String get() = if (trophy) "Expédition" else "Club"
}

object Cosmetics {
    private fun c(id: String, slot: CosmeticSlot, name: String, r: Rarity, price: Int, swatch: Long, pass: Boolean = false) =
        Cosmetic(id, slot, name, r, price, Color(swatch), pass)

    /** Objet tiré d'un modèle GLB Quaternius (CC0), voir tools/glb-import/shop-items.tsv. */
    private fun g(id: String, slot: CosmeticSlot, name: String, r: Rarity, price: Int, size: Float, fly: Boolean = false) =
        Cosmetic(id, slot, name, r, price, r.color, model = true, size = size, fly = fly)

    /** Trophée d'Expédition (tools/trophies/trophies.py). */
    private fun t(id: String, name: String, r: Rarity) =
        Cosmetic(id, CosmeticSlot.DECO, name, r, 0, r.color, pass = true, model = true, size = 0.42f, trophy = true)

    private val F = CosmeticSlot.FAMILIER
    private val D = CosmeticSlot.DECO
    private val H = CosmeticSlot.CHAPEAU
    private val C = Rarity.COMMUN
    private val R = Rarity.RARE
    private val E = Rarity.EPIQUE
    private val L = Rarity.LEGENDAIRE

    val all = listOf(
        // Chapeaux.
        c("hat_fete_rose", CosmeticSlot.CHAPEAU, "Chapeau de fête rose", Rarity.COMMUN, 60, 0xFFFF6FB0),
        c("hat_fete_bleu", CosmeticSlot.CHAPEAU, "Chapeau de fête bleu", Rarity.COMMUN, 60, 0xFF5EC8FF),
        c("hat_bonnet_rouge", CosmeticSlot.CHAPEAU, "Bonnet à pompon", Rarity.COMMUN, 80, 0xFFD8343A),
        c("hat_bonnet_vert", CosmeticSlot.CHAPEAU, "Bonnet du trail", Rarity.COMMUN, 80, 0xFF3FA34D),
        c("hat_fleurs", CosmeticSlot.CHAPEAU, "Couronne de fleurs", Rarity.RARE, 150, 0xFFFF7FB0),
        c("hat_helice", CosmeticSlot.CHAPEAU, "Casquette à hélice", Rarity.RARE, 160, 0xFFE0303A),
        c("hat_haut_forme", CosmeticSlot.CHAPEAU, "Haut-de-forme", Rarity.RARE, 180, 0xFF222428),
        c("hat_haut_forme_violet", CosmeticSlot.CHAPEAU, "Haut-de-forme du magicien", Rarity.EPIQUE, 260, 0xFF5B2C83),
        c("hat_sorciere", CosmeticSlot.CHAPEAU, "Chapeau de sorcière", Rarity.EPIQUE, 280, 0xFF4A2C73),
        c("hat_cornes", CosmeticSlot.CHAPEAU, "Cornes de diablotin", Rarity.EPIQUE, 240, 0xFFD8343A),
        c("hat_viking", CosmeticSlot.CHAPEAU, "Casque viking", Rarity.EPIQUE, 300, 0xFF8D96A0),
        c("hat_couronne", CosmeticSlot.CHAPEAU, "Couronne royale", Rarity.LEGENDAIRE, 500, 0xFFF2C230),
        c("hat_couronne_givre", CosmeticSlot.CHAPEAU, "Couronne de givre", Rarity.LEGENDAIRE, 0, 0xFFBFE8FF, pass = true),
        c("hat_aureole", CosmeticSlot.CHAPEAU, "Auréole", Rarity.LEGENDAIRE, 450, 0xFFFFE27A),
        c("hat_noel", CosmeticSlot.CHAPEAU, "Bonnet de Noël", Rarity.RARE, 0, 0xFFD8343A, pass = true),
        c("hat_casquette_rouge", H, "Casquette rouge", C, 70, 0xFFD8343A),
        c("hat_casquette_bleue", H, "Casquette du club", C, 70, 0xFF2F7DE1),
        c("hat_beret", H, "Béret", C, 90, 0xFFC0304A),
        c("hat_paille", H, "Canotier", C, 100, 0xFFE8CF8A),
        c("hat_chantier", H, "Casque de chantier", C, 110, 0xFFF6C41D),
        c("hat_toque", H, "Toque de chef", R, 150, 0xFFF7F7F2),
        c("hat_lapin", H, "Oreilles de lapin", R, 170, 0xFFFFA7C4),
        c("hat_cowboy", H, "Chapeau de cowboy", R, 190, 0xFF8A5A2B),
        c("hat_sombrero", H, "Sombrero", E, 240, 0xFFE8C46A),
        c("hat_pirate", H, "Bicorne de pirate", E, 260, 0xFF1E1E24),
        g("hat_bougie", H, "Bougie d’anniversaire", C, 90, 0.75f),
        g("hat_casserole", H, "Casserole", C, 110, 0.6f),
        g("hat_plante", H, "Plante en pot", C, 120, 0.9f),
        g("hat_glace", H, "Boule de glace", R, 150, 0.8f),
        g("hat_champignon", H, "Champignon", R, 170, 0.8f),
        g("hat_donut", H, "Donut", R, 160, 0.75f),
        g("hat_citrouille", H, "Citrouille", E, 230, 0.75f),
        g("hat_poussin", H, "Poussin perché", E, 260, 0.7f),
        // Familiers.
        g("pet_poussin", F, "Poussin", C, 150, 0.16f),
        g("pet_poule", F, "Poule", C, 160, 0.22f),
        g("pet_cochon", F, "Cochon", C, 180, 0.2f),
        g("pet_crabe", F, "Crabe", C, 180, 0.12f),
        g("pet_abeille", F, "Abeille", C, 180, 0.1f, fly = true),
        g("pet_chat", F, "Chat", C, 200, 0.2f),
        g("pet_chien", F, "Chien", C, 200, 0.22f),
        g("pet_mouton", F, "Mouton", C, 200, 0.24f),
        g("pet_serpent", F, "Serpent", R, 220, 0.14f),
        g("pet_slime", F, "Slime", R, 240, 0.16f),
        g("pet_raton", F, "Raton laveur", R, 240, 0.22f),
        g("pet_vache", F, "Vache", R, 260, 0.26f),
        g("pet_ane", F, "Âne", R, 260, 0.3f),
        g("pet_manchot", F, "Manchot", R, 260, 0.24f),
        g("pet_chauvesouris", F, "Chauve-souris", R, 280, 0.14f, fly = true),
        g("pet_alpaga", F, "Alpaga", R, 300, 0.32f),
        g("pet_husky", F, "Husky", R, 300, 0.28f),
        g("pet_zebre", F, "Zèbre", R, 300, 0.32f),
        g("pet_loup", F, "Loup", E, 360, 0.3f),
        g("pet_fantome", F, "Petit fantôme", E, 360, 0.2f, fly = true),
        g("pet_cheval", F, "Cheval", E, 380, 0.36f),
        g("pet_cheval_blanc", F, "Cheval blanc", L, 480, 0.36f),
        g("pet_baleine", F, "Baleine volante", L, 520, 0.14f, fly = true),
        g("pet_araignee", F, "Araignée", R, 220, 0.1f),
        g("pet_poisson_globe", F, "Poisson-globe volant", E, 340, 0.14f, fly = true),
        g("pet_guepe", F, "Guêpe", C, 180, 0.12f, fly = true),
        g("pet_cerf", F, "Cerf", E, 380, 0.38f),
        g("pet_alien", F, "Petit alien", E, 400, 0.24f),
        g("pet_tricera", F, "Tricératops", E, 450, 0.26f),
        g("pet_stego", F, "Stégosaure", E, 450, 0.26f),
        g("pet_trex", F, "T-rex", L, 550, 0.34f),
        g("pet_yeti", F, "Yéti", L, 500, 0.32f),
        g("pet_dragon", F, "Dragonnet", L, 600, 0.2f, fly = true),
        g("pet_dragon_or", F, "Boule-dragon dorée", L, 650, 0.22f, fly = true),
        g("pet_biche", F, "Bestiole cornue", R, 260, 0.26f),
        // Déco d'île.
        g("deco_colis", D, "Colis", C, 60, 0.16f),
        g("deco_caisse", D, "Caisse", C, 70, 0.2f),
        g("deco_tonneau", D, "Tonneau", C, 80, 0.24f),
        g("deco_cone", D, "Cône de chantier", C, 80, 0.2f),
        g("deco_poubelle", D, "Poubelle", C, 80, 0.24f),
        g("deco_panneau_stop", D, "Panneau stop", C, 90, 0.42f),
        g("deco_banc", D, "Banc", C, 100, 0.24f),
        g("deco_feu", D, "Feu de camp", C, 110, 0.2f),
        g("deco_coffre", D, "Coffre en bois", C, 120, 0.22f),
        g("deco_canne", D, "Canne à pêche", C, 120, 0.4f),
        g("deco_cloche", D, "Cloche", C, 120, 0.28f),
        g("deco_velo", D, "Vélo", R, 160, 0.3f),
        g("deco_lampe", D, "Lampadaire", R, 150, 0.48f),
        g("deco_reverbere", D, "Réverbère", R, 170, 0.55f),
        g("deco_chaudron", D, "Chaudron", R, 160, 0.24f),
        g("deco_chandelier", D, "Chandelier", R, 170, 0.38f),
        g("deco_charrette", D, "Charrette", R, 180, 0.28f),
        g("deco_cheminee", D, "Cheminée", R, 200, 0.4f),
        g("deco_barque", D, "Barque", R, 180, 0.18f),
        g("deco_etal", D, "Étal du marché", R, 220, 0.42f),
        g("deco_puits", D, "Puits", R, 220, 0.42f),
        g("deco_pioche", D, "Pioche d’or", R, 220, 0.34f),
        g("deco_pelle", D, "Pelle de diamant", E, 280, 0.38f),
        g("deco_epee", D, "Épée d’or", E, 300, 0.42f),
        g("deco_champignon", D, "Champignon géant", R, 200, 0.4f),
        g("deco_cerisier", D, "Cerisier en fleurs", E, 300, 0.6f),
        g("deco_donut", D, "Donut géant", R, 180, 0.2f),
        g("deco_pizza", D, "Part de pizza géante", R, 180, 0.16f),
        g("deco_burger", D, "Burger géant", R, 200, 0.26f),
        g("deco_glace", D, "Glace à l’eau géante", R, 180, 0.4f),
        g("deco_crane", D, "Crâne moussu", R, 200, 0.24f),
        g("deco_os", D, "Ossements", C, 120, 0.14f),
        g("deco_voilier", D, "Voilier", E, 280, 0.46f),
        g("deco_drakkar", D, "Drakkar", E, 320, 0.36f),
        g("deco_kiosque", D, "Kiosque", E, 300, 0.55f),
        g("deco_grange", D, "Petite grange", E, 300, 0.45f),
        g("deco_silo", D, "Silo", E, 280, 0.6f),
        g("deco_chateau_eau", D, "Château d’eau", E, 320, 0.62f),
        g("deco_voiture", D, "Voiture de sport", E, 350, 0.18f),
        g("deco_taxi", D, "Taxi", R, 260, 0.22f),
        g("deco_bus", D, "Bus scolaire", E, 330, 0.28f),
        g("deco_tresor", D, "Coffre au trésor", L, 450, 0.26f),
        g("deco_vaisseau", D, "Vaisseau spatial", L, 500, 0.3f),
        // Trophées d'Expédition.
        t("trophee_desert", "Soleil des mirages", E),
        t("trophee_volcan", "Étincelles du volcan", E),
        t("trophee_jungle", "Totem qui rit", L),
        t("trophee_canyon", "Arche des échos", L),
        t("trophee_toundra", "Cristaux de l’aurore", L),
        t("trophee_cimes", "Étoile décrochée", L),
        // Îles (modèles : tools/isles, voir gl/Isles.kt).
        c("ile_automne", CosmeticSlot.ILE, "Île d’automne", Rarity.COMMUN, 100, 0xFFE08A3C),
        c("ile_desert", CosmeticSlot.ILE, "Île du désert", Rarity.COMMUN, 100, 0xFFE8C77A),
        c("ile_hiver", CosmeticSlot.ILE, "Île enneigée", Rarity.RARE, 160, 0xFFE6F0FA),
        c("ile_nuit", CosmeticSlot.ILE, "Île de nuit", Rarity.RARE, 160, 0xFF5868C8),
        c("ile_fee", CosmeticSlot.ILE, "Île féerique", Rarity.EPIQUE, 240, 0xFFF08CD8),
        c("ile_volcan", CosmeticSlot.ILE, "Île volcanique", Rarity.EPIQUE, 0, 0xFF6B3A34, pass = true),
        c("ile_aurore", CosmeticSlot.ILE, "Île aurore boréale", Rarity.LEGENDAIRE, 0, 0xFF5FE0B0, pass = true),
        c("ile_menthe", CosmeticSlot.ILE, "Île menthe", Rarity.COMMUN, 100, 0xFF8FE0A8),
        c("ile_cendre", CosmeticSlot.ILE, "Île de cendre", Rarity.COMMUN, 110, 0xFF8E8E96),
        c("ile_corail", CosmeticSlot.ILE, "Île corail", Rarity.RARE, 160, 0xFFFF8A70),
        c("ile_lagon", CosmeticSlot.ILE, "Île du lagon", Rarity.RARE, 170, 0xFF5EC8E0),
        c("ile_sakura", CosmeticSlot.ILE, "Île des cerisiers", Rarity.EPIQUE, 240, 0xFFFFB0CC),
        c("ile_or", CosmeticSlot.ILE, "Île dorée", Rarity.LEGENDAIRE, 420, 0xFFF2C230),
        c("ile_potager", CosmeticSlot.ILE, "Île potager", Rarity.COMMUN, 110, 0xFF86D04A),
        c("ile_arche", CosmeticSlot.ILE, "Île de l’arche", Rarity.COMMUN, 110, 0xFFA9B99C),
        c("ile_jungle", CosmeticSlot.ILE, "Île jungle", Rarity.RARE, 160, 0xFF6FBE34),
        c("ile_banquise", CosmeticSlot.ILE, "Île banquise", Rarity.RARE, 160, 0xFF8FD4FA),
        c("ile_glacier", CosmeticSlot.ILE, "Pic des glaces", Rarity.RARE, 170, 0xFFCDE2F2),
        c("ile_cristal", CosmeticSlot.ILE, "Île de cristal", Rarity.RARE, 170, 0xFF7CB8F0),
        c("ile_ambre", CosmeticSlot.ILE, "Île d’ambre", Rarity.RARE, 170, 0xFFF7A440),
        c("ile_turquoise", CosmeticSlot.ILE, "Île aux turquoises", Rarity.RARE, 170, 0xFF3FC8C8),
        c("ile_cascades", CosmeticSlot.ILE, "Île aux cascades", Rarity.EPIQUE, 240, 0xFF35B4DC),
        c("ile_miel", CosmeticSlot.ILE, "Île de miel", Rarity.EPIQUE, 240, 0xFFFFB52E),
        c("ile_epines", CosmeticSlot.ILE, "Île aux épines", Rarity.EPIQUE, 240, 0xFFB63A48),
        c("ile_braise", CosmeticSlot.ILE, "Île de braise", Rarity.EPIQUE, 260, 0xFFE8501E),
        c("ile_temple", CosmeticSlot.ILE, "Temple oublié", Rarity.EPIQUE, 280, 0xFF8E948A),
        c("ile_sanctuaire", CosmeticSlot.ILE, "Sanctuaire de la forêt", Rarity.LEGENDAIRE, 420, 0xFF4E9A3A),
        c("ile_cite", CosmeticSlot.ILE, "Cité du ciel", Rarity.LEGENDAIRE, 450, 0xFF5FF0FF),
        c("ile_archipel", CosmeticSlot.ILE, "Archipel lumineux", Rarity.LEGENDAIRE, 450, 0xFF7CE0A8),
        // Célébrations.
        c("emote_danse", CosmeticSlot.EMOTE, "Petite danse", Rarity.COMMUN, 120, 0xFFC6F432),
        c("emote_toupie", CosmeticSlot.EMOTE, "Toupie", Rarity.RARE, 180, 0xFF6CCBF2),
        c("emote_supersaut", CosmeticSlot.EMOTE, "Super saut", Rarity.EPIQUE, 260, 0xFFFF9A70),
        c("emote_salto", CosmeticSlot.EMOTE, "Salto", Rarity.LEGENDAIRE, 420, 0xFFFFC94A),
    )

    fun byId(id: String?): Cosmetic? = all.firstOrNull { it.id == id }

    /** Éclats de départ en mode démo (pour essayer la boutique). */
    const val DEMO_SHARDS = 1500
}
