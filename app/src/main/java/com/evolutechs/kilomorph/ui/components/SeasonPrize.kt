package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Challenge
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.theme.Km

/**
 * Le compagnon qui attend au bout de la route de saison : ce qu'il reste à faire pour le gagner,
 * puis le bouton pour l'accueillir ([ready]), et enfin « avec toi » ([owned]).
 */
@Composable
fun SeasonPrize(companion: Species, road: List<Challenge>, owned: Boolean, ready: Boolean, onWelcome: () -> Unit) {
    val left = road.count { !it.done }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Km.Card2)
            .background(Brush.horizontalGradient(listOf(companion.accent.copy(alpha = 0.30f), companion.accent.copy(alpha = 0.05f))))
            .border(1.dp, companion.accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CompanionStill(companion, bob = ready, modifier = Modifier.size(92.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Compagnon de saison · ${companion.element}", style = MaterialTheme.typography.labelMedium.copy(color = companion.accent))
                Text(companion.label, style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        owned -> "Il est avec toi, pour toujours."
                        ready -> "Bravo, tu es au bout de la route : il t’attend !"
                        else -> "À gagner au bout de la route, gratuitement. Encore $left défi${if (left > 1) "s" else ""}."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (ready && !owned) PrimaryButton("Accueillir ${companion.label}", onClick = onWelcome)
    }
}
