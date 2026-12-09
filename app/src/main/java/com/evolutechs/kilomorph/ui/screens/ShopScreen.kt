package com.evolutechs.kilomorph.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Cosmetic
import com.evolutechs.kilomorph.data.CosmeticSlot
import com.evolutechs.kilomorph.data.Cosmetics
import com.evolutechs.kilomorph.data.Demo
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.components.CosmeticTile
import com.evolutechs.kilomorph.ui.components.SpeciesTile
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.PromoCodeCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.ShardBadge
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun ShopScreen(state: AppState) {
    var yearly by remember { mutableStateOf(true) }
    val ctx = LocalContext.current
    val soon = { Toast.makeText(ctx, "Paiements pas encore activés dans cette version de test.", Toast.LENGTH_SHORT).show() }
    val species = state.species ?: return
    // Onglet : null = compagnons, sinon un emplacement de cosmétique.
    var slot by remember { mutableStateOf(CosmeticSlot.entries.firstOrNull { it.name == state.shopSlot }) }
    var picked by remember { mutableStateOf<Cosmetic?>(null) }
    var pickedSpecies by remember { mutableStateOf<Species?>(null) }
    val poor = { Toast.makeText(ctx, "Pas assez d’éclats : cours pour en gagner !", Toast.LENGTH_SHORT).show() }

    ScreenColumn {
        ScreenHeader("Boutique") { ShardBadge("${Fmt.int(state.shards)} éclats") }

        // Aperçu : le compagnon ou l'objet touché est montré en 3D (l'objet, essayé sur ton compagnon).
        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val sp = pickedSpecies
                Companion3D(sp ?: species, 150.dp, look = if (sp != null) state.look else state.lookWith(picked))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val c = picked
                    when {
                        sp != null -> {
                            Text(sp.element, style = MaterialTheme.typography.labelMedium.copy(color = sp.accent))
                            Text(sp.label, style = MaterialTheme.typography.titleMedium)
                            Text(sp.description, style = MaterialTheme.typography.bodySmall)
                            when {
                                sp == species -> Text("Ton compagnon actuel", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                                state.ownsSpecies(sp) -> PrimaryButton("Le choisir") { state.chooseSpecies(sp) }
                                else -> PrimaryButton("Adopter · ${sp.price} éclats") { if (!state.buySpecies(sp)) poor() }
                            }
                        }
                        c == null -> {
                            Text(if (slot == null) "Compagnons" else "Cosmétiques", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (slot == null) "Touche un compagnon pour le voir en 3D. Les 4 coureurs sont gratuits, les autres s’adoptent avec des éclats."
                                else "Touche un objet pour l’essayer sur ${species.label}. Purement décoratifs : aucun avantage en jeu.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        else -> {
                            Text(c.rarity.label, style = MaterialTheme.typography.labelMedium.copy(color = c.rarity.color))
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            val worn = state.equipped[c.slot] == c.id
                            when {
                                worn -> OutlineButton("Retirer") { state.unequip(c.slot) }
                                state.owns(c) -> PrimaryButton("Porter") { state.equip(c) }
                                else -> PrimaryButton("Acheter · ${c.price} éclats") { if (!state.buy(c)) poor() }
                            }
                            if (c.pass) Text("Récompense du Passe de saison (débloquée en mode démo).", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf<CosmeticSlot?>(null) + CosmeticSlot.entries).forEach { sl ->
                val sel = sl == slot
                Text(
                    sl?.label ?: "Compagnons",
                    style = MaterialTheme.typography.labelLarge.copy(color = if (sel) Km.Bg else Km.Text),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (sel) Km.Lime else Km.Card)
                        .selectable(selected = sel, role = Role.Tab) { slot = sl; picked = null; pickedSpecies = null }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        val sl = slot
        if (sl == null) {
            Text("Chaque compagnon a sa démarche et son île. Ses jauges de forme te suivent quand tu en changes.", style = MaterialTheme.typography.bodySmall)
            Species.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sp ->
                        val status = when {
                            sp == species -> "Choisi"
                            sp.free -> "Gratuit"
                            state.ownsSpecies(sp) -> "Adopté"
                            else -> "${sp.price} éclats"
                        }
                        SpeciesTile(sp, pickedSpecies == sp, status, if (state.ownsSpecies(sp)) Km.Muted else Km.Text, Modifier.weight(1f)) {
                            pickedSpecies = if (pickedSpecies == sp) null else sp
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else {
            Text(sl.hint, style = MaterialTheme.typography.bodySmall)
            Cosmetics.all.filter { it.slot == sl }.sortedWith(compareBy({ it.pass }, { it.price })).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        val worn = state.equipped[c.slot] == c.id
                        val owned = state.owns(c)
                        CosmeticTile(
                            c, species, picked == c,
                            when { worn -> "Porté"; owned && c.pass -> "Passe"; owned -> "Acquis"; else -> "${c.price} éclats" },
                            if (worn) Km.Lime else if (owned) Km.Muted else Km.Text,
                            Modifier.weight(1f),
                        ) { picked = if (picked == c) null else c }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, Color(0xFF4B5E1C), RoundedCornerShape(20.dp))
                .background(Color(0xF0142418))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Saison Hiver · 8 semaines", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                Text("Passe de saison", style = MaterialTheme.typography.titleLarge)
                Text(
                    "+20 % d’XP sur chaque km couru et la piste premium : 20 paliers de plus que les 10 gratuits.",
                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFC2CBB4), fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Plan("4,99 €/mois", "Sans engagement", !yearly, Modifier.weight(1f)) { yearly = false }
                Plan("34,99 €/an", "Soit 2,92 €/mois", yearly, Modifier.weight(1f)) { yearly = true }
            }
            PrimaryButton("S’abonner · ${if (yearly) "34,99 €/an" else "4,99 €/mois"}", onClick = soon)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Progression du Passe", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("1 palier = 10 km", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Demo.tiers.forEach { t ->
                    val done = t.n <= Demo.passTier
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${t.n}", style = MaterialTheme.typography.labelSmall.copy(color = if (done) Km.Lime else Km.Muted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Tier(t.free, if (done) Color(0xFF2F3A20) else Km.Card, Km.Text)
                        Tier(t.premium, if (done) Color(0xFF4B5E1C) else Color(0xFF1A2E35), if (done) Km.Text else Color(0xFFC2CBB4))
                    }
                }
            }
            Text("Ligne du haut gratuite, ligne du bas avec le Passe", style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize))
        }

        // Codes promo : les mêmes que dans le Profil, pour gagner des éclats sans quitter la boutique.
        PromoCodeCard(state)
    }
}

@Composable
private fun Plan(price: String, note: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(2.dp, if (selected) Km.Lime else Km.Line2, RoundedCornerShape(12.dp))
            .background(Km.Bg)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(price, style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize))
        Text(note, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize))
    }
}

@Composable
private fun Tier(text: String, bg: Color, fg: Color) {
    Box(
        Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(8.dp)).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(color = fg, fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.9f), textAlign = TextAlign.Center)
    }
}
