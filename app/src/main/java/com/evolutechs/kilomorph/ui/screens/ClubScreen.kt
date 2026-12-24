package com.evolutechs.kilomorph.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Club
import com.evolutechs.kilomorph.data.Cosmetics
import com.evolutechs.kilomorph.data.Expedition
import com.evolutechs.kilomorph.ui.components.CosmeticImage
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.OverlayScreen
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.components.clubGain
import com.evolutechs.kilomorph.ui.theme.Km

/** Kilomorph Club : ce qui attend d'être récupéré, ce que le Club ajoute, ses objets, les formules. */
@Composable
fun ClubScreen(state: AppState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val species = state.species ?: return
    val waiting = state.clubLotsWaiting
    val waitingShards = waiting.sumOf { it.clubShards }
    OverlayScreen(Club.NAME, if (state.godMode) "GOD mode : tout est débloqué" else if (state.hasClub) "Ton Club est actif" else "Le jeu complet reste gratuit. Le Club en ajoute.", onClose) {
        // Ce qu'on a déjà gagné sans l'avoir.
        if (waiting.isNotEmpty()) KmCard(Modifier.fillMaxWidth(), color = Km.Selected, radius = 18.dp) {
            Text(if (state.hasClub) "À récupérer" else "Déjà gagné, en attente", style = MaterialTheme.typography.labelMedium.copy(color = Km.Orange))
            Text("${waiting.size} lot${if (waiting.size > 1) "s" else ""} de saison · $waitingShards éclats", style = MaterialTheme.typography.titleLarge)
            if (state.hasClub) PrimaryButton("Tout récupérer", color = Km.Orange) {
                val (shards, objects) = state.claimClubLots(waiting)
                Toast.makeText(ctx, clubGain(shards, objects), Toast.LENGTH_LONG).show()
            } else Text("Tes défis réussis cette saison ont un second lot. Il se récupérera avec le Club, qui ouvre bientôt.", style = MaterialTheme.typography.bodySmall)
        }
        if (state.monthlyShardsReady) KmCard(Modifier.fillMaxWidth(), color = Km.Selected, radius = 18.dp) {
            Text("Tes éclats du mois sont là", style = MaterialTheme.typography.titleMedium)
            PrimaryButton("Récupérer ${Club.MONTHLY_SHARDS} éclats", color = Km.Orange) {
                if (state.claimMonthlyShards()) Toast.makeText(ctx, "+${Club.MONTHLY_SHARDS} éclats !", Toast.LENGTH_SHORT).show()
            }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 18.dp) {
            Perk(Icons.Mountain, "Toutes les Expéditions", "${Expedition.entries.size} voyages de 42 à 250 km dans les biomes lointains, chacun avec son carnet et son trophée. Une nouvelle chaque mois.") { state.expeditionsOpen = true; onClose() }
            Perk(Icons.Shard, "Un second lot à chaque défi de saison", "150 à 400 éclats de plus par défi, et 4 objets qui ne se vendent pas.")
            Perk(Icons.Calendar, "Le joker de série", "Jusqu’à ${Club.JOKERS_PER_MONTH} semaines manquées par mois ne cassent plus ta série : blessure, vacances, maladie.")
            Perk(Icons.Sun, "Le studio photo complet", "Photographie ton compagnon dans les 10 biomes, même ceux que tu n’as pas encore atteints.") { state.studioOpen = true; onClose() }
            Perk(Icons.Bag, "${Club.MONTHLY_SHARDS} éclats chaque mois", "À dépenser dans la boutique.")
        }

        // Objets du Club, gagnés lot après lot.
        KmCard(Modifier.fillMaxWidth(), radius = 18.dp) {
            val lots = state.clubLots
            val next = Club.objects.firstOrNull { it.first > lots }
            Text("Les objets du Club", style = MaterialTheme.typography.titleMedium)
            Text(
                "$lots lot${if (lots > 1) "s" else ""} du Club récupéré${if (lots > 1) "s" else ""} cette saison" + (next?.let { " · prochain objet au ${it.first}e" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
            )
            ProgressBar(lots / Club.objects.last().first.toFloat(), "Objets du Club", color = Km.Orange)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Club.objects.forEach { (need, id) ->
                    val c = Cosmetics.byId(id) ?: return@forEach
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        CosmeticImage(c, species, size = 58.dp)
                        Text(c.name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.heightIn(min = 30.dp))
                        Text(if (state.owns(c)) "Gagné ✓" else "$need lots", style = MaterialTheme.typography.labelSmall.copy(color = if (state.owns(c)) Km.Lime else Km.Muted))
                    }
                }
            }
        }

        if (!state.hasClub) Plans()
        Text(
            "Ce que tu gagnes avec le Club reste à toi si tu t’arrêtes : objets, trophées, éclats et carnets. Tes sorties, tes statistiques et tous les défis restent gratuits.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (state.canTestClub) OutlineButton(if (state.hasClub) "Version de test : quitter le Club" else "Version de test : essayer le Club gratuitement", Modifier.fillMaxWidth()) {
            state.setTestClub(!state.hasClub)
        }
    }
}

@Composable
private fun Plans() {
    var yearly by remember { mutableStateOf(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Plan("${Club.MONTHLY} par mois", "Renouvelé chaque mois", !yearly, Modifier.weight(1f)) { yearly = false }
        Plan("${Club.YEARLY} par an", "Renouvelé chaque année", yearly, Modifier.weight(1f)) { yearly = true }
    }
    // Paiement pas encore branché : rien à toucher, rien n'est débité.
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(Km.Card2), contentAlignment = Alignment.Center) {
        Text("À venir", style = MaterialTheme.typography.titleMedium.copy(color = Km.Muted))
    }
    Text("Le Club n’est pas encore en vente. Il sera résiliable à tout moment dans Google Play.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Plan(price: String, note: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(2.dp, if (selected) Km.Orange else Km.Line2, RoundedCornerShape(12.dp))
            .background(Km.Card)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(price, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(note, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Perk(icon: ImageVector, title: String, text: String, onOpen: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Km.Orange.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Km.Orange, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
        if (onOpen != null) Text("Voir", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
    }
}
