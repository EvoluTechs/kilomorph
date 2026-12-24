package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Club
import com.evolutechs.kilomorph.data.Cosmetic
import com.evolutechs.kilomorph.ui.theme.Km

/** Le Club en bas de la boutique : une carte qui ouvre l'écran du Club. */
@Composable
fun PassSection(state: AppState) {
    val waiting = state.clubLotsWaiting.size
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Km.Orange.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .background(Km.Card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(Club.NAME, style = MaterialTheme.typography.titleLarge.copy(color = Km.Orange))
            if (!state.hasClub) Pill("À venir", Km.Orange, Km.Card2)
        }
        Text(
            when {
                state.monthlyShardsReady -> "Tes ${Club.MONTHLY_SHARDS} éclats du mois sont arrivés."
                waiting > 0 -> "$waiting lot${if (waiting > 1) "s" else ""} du Club ${if (waiting > 1) "t’attendent" else "t’attend"} déjà sur la route de saison."
                else -> "Des Expéditions dans les biomes lointains, un second lot à chaque défi de saison, et ta série protégée."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        PrimaryButton(if (state.hasClub) "Ouvrir le Club" else "Découvrir le Club", color = Km.Orange) { state.clubOpen = true }
    }
}

/** Ce qu'on vient de récupérer avec le Club. */
fun clubGain(shards: Int, objects: List<Cosmetic>): String =
    "+$shards éclats" + if (objects.isEmpty()) " !" else " et ${objects.joinToString(", ") { it.name }} !"
