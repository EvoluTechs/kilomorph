package com.evolutechs.kilomorph.data

import androidx.compose.ui.graphics.Color

/** Emplacements de cosmétiques : un seul objet porté par emplacement. */
enum class CosmeticSlot(val label: String, val hint: String) {
    CHAPEAU("Chapeaux", "Sur la tête de ton compagnon, partout dans l’app."),
    AURA("Auras", "Un halo coloré au sol, qui pulse doucement."),
    ILE("Îles", "Le thème de l’île de ton compagnon."),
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
 * [pass] : réservé au Passe de saison (débloqué en atteignant un palier).
 */
data class Cosmetic(
    val id: String,
    val slot: CosmeticSlot,
    val name: String,
    val rarity: Rarity,
    val price: Int,
    val swatch: Color,
    val pass: Boolean = false,
)

object Cosmetics {
    private fun c(id: String, slot: CosmeticSlot, name: String, r: Rarity, price: Int, swatch: Long, pass: Boolean = false) =
        Cosmetic(id, slot, name, r, price, Color(swatch), pass)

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
        // Auras.
        c("aura_foret", CosmeticSlot.AURA, "Aura de la forêt", Rarity.COMMUN, 90, 0xFF59FF66),
        c("aura_givre", CosmeticSlot.AURA, "Aura de givre", Rarity.RARE, 140, 0xFF73D9FF),
        c("aura_braise", CosmeticSlot.AURA, "Aura de braise", Rarity.RARE, 140, 0xFFFF731A),
        c("aura_neon", CosmeticSlot.AURA, "Aura néon", Rarity.EPIQUE, 220, 0xFFFF33D9),
        c("aura_ombre", CosmeticSlot.AURA, "Aura de l’ombre", Rarity.EPIQUE, 220, 0xFF7333E6),
        c("aura_royale", CosmeticSlot.AURA, "Aura royale", Rarity.LEGENDAIRE, 400, 0xFFFFD133),
        c("aura_arcenciel", CosmeticSlot.AURA, "Aura arc-en-ciel", Rarity.LEGENDAIRE, 0, 0xFFFF8FA3, pass = true),
        // Îles.
        c("ile_automne", CosmeticSlot.ILE, "Île d’automne", Rarity.COMMUN, 100, 0xFFE08A3C),
        c("ile_desert", CosmeticSlot.ILE, "Île du désert", Rarity.COMMUN, 100, 0xFFE8C77A),
        c("ile_hiver", CosmeticSlot.ILE, "Île enneigée", Rarity.RARE, 160, 0xFFE6F0FA),
        c("ile_nuit", CosmeticSlot.ILE, "Île de nuit", Rarity.RARE, 160, 0xFF5868C8),
        c("ile_fee", CosmeticSlot.ILE, "Île féerique", Rarity.EPIQUE, 240, 0xFFF08CD8),
        c("ile_volcan", CosmeticSlot.ILE, "Île volcanique", Rarity.EPIQUE, 0, 0xFF6B3A34, pass = true),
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
