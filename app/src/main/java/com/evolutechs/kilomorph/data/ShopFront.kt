package com.evolutechs.kilomorph.data

import java.time.LocalDate
import kotlin.random.Random

/** Une tenue complète à essayer d'un geste : au plus un objet par emplacement, tous vendus en boutique. */
data class Outfit(val name: String, val pitch: String, val ids: List<String>) {
    val items: List<Cosmetic> get() = ids.mapNotNull { Cosmetics.byId(it) }
}

/**
 * Mise en scène de la boutique : vitrine du jour, tenues, tirage « Surprends-moi » et familier caché.
 * Rien ici ne change les prix ni ne donne d'éclats, et tout reste en vente dans les étals.
 */
object ShopFront {
    val outfits = listOf(
        Outfit("Capitaine pirate", "Cap sur le trésor", listOf("hat_pirate", "pet_crabe", "deco_tresor", "ile_lagon")),
        Outfit("Banquise", "Il fait froid, on court quand même", listOf("hat_bonnet_rouge", "pet_manchot", "deco_canne", "ile_hiver")),
        Outfit("Far West", "Au galop dans la poussière", listOf("hat_cowboy", "pet_cheval", "deco_charrette", "ile_desert")),
        Outfit("Drakkar du Nord", "Un loup, un casque, un bateau", listOf("hat_viking", "pet_loup", "deco_drakkar", "ile_hiver")),
        Outfit("Nuit de sorcière", "Le chaudron est encore chaud", listOf("hat_sorciere", "pet_chauvesouris", "deco_chaudron", "ile_nuit")),
        Outfit("Vie de ferme", "Réveil au chant de la poule", listOf("hat_paille", "pet_poule", "deco_grange", "ile_automne")),
        Outfit("Goûter géant", "Pour bien finir la sortie longue", listOf("hat_donut", "pet_slime", "deco_glace", "ile_fee")),
        Outfit("Préhistoire", "Une foulée de 65 millions d’années", listOf("hat_plante", "pet_tricera", "deco_os", "ile_menthe")),
        Outfit("Cerisiers en fleurs", "Le printemps toute l’année", listOf("hat_fleurs", "pet_abeille", "deco_cerisier", "ile_sakura")),
        Outfit("Décollage", "Prochain ravitaillement : la Lune", listOf("hat_helice", "pet_alien", "deco_vaisseau", "ile_nuit")),
        Outfit("Chantier en cours", "Le record est en construction", listOf("hat_chantier", "pet_chien", "deco_cone", "ile_cendre")),
    )

    /** Objets achetables avec des éclats (hors Club et trophées d'Expédition). */
    private val forSale = Cosmetics.all.filter { !it.pass }

    fun today(): Long = LocalDate.now().toEpochDay()

    /** Vitrine du jour : un objet de chaque étal, les mêmes pour tout le monde jusqu'à minuit. */
    fun window(day: Long): List<Cosmetic> {
        val rnd = Random(day * 7919 + 5)
        return CosmeticSlot.entries.map { sl -> forSale.filter { it.slot == sl }.random(rnd) }.sortedByDescending { it.rarity }
    }

    /** Tenues, la première change chaque jour. */
    fun outfits(day: Long): List<Outfit> = Math.floorMod(day, outfits.size.toLong()).toInt().let { outfits.drop(it) + outfits.take(it) }

    /** Tenue tirée au sort, à essayer (jamais achetée d'office). */
    fun surprise(): List<Cosmetic> =
        listOf(CosmeticSlot.CHAPEAU, CosmeticSlot.FAMILIER, CosmeticSlot.DECO, CosmeticSlot.ILE).map { sl -> forSale.filter { it.slot == sl }.random() }

    /** Familier caché du jour : lequel, et derrière quel étal. */
    fun hidden(day: Long): Pair<Cosmetic, CosmeticSlot> {
        val rnd = Random(day * 104_729 + 11)
        return forSale.filter { it.slot == CosmeticSlot.FAMILIER }.random(rnd) to CosmeticSlot.entries.filter { it != CosmeticSlot.FAMILIER }.random(rnd)
    }
}
