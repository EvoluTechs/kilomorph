package com.evolutechs.kilomorph.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun EvolutionScreen(state: AppState) {
    val species = state.species ?: return
    val current = state.stage
    var picked by remember(current) { mutableIntStateOf(current) }

    ScreenColumn {
        ScreenHeader("Évolution", subtitle = "${species.label} · niveau ${state.level}")

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Companion3D(species, picked, 170.dp)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Km.Glass).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val status = when {
                    picked < current -> "Stade passé"
                    picked == current -> "Stade actuel"
                    else -> "Se débloque au niveau ${Progression.stageLevels[picked - 1]}"
                }
                Text(status, style = MaterialTheme.typography.labelMedium.copy(color = if (picked <= current) Km.Lime else Km.Orange))
                Text(Progression.stageNames[picked - 1], style = MaterialTheme.typography.titleLarge)
                Text(species.descriptions[picked - 1], style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Progression.stageNames.forEachIndexed { i, name ->
                val n = i + 1
                val done = n <= current
                val sel = n == picked
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, if (sel) Km.Lime else Color.Transparent, RoundedCornerShape(12.dp))
                        .background(if (sel) Km.Selected else Km.Card2)
                        .selectable(selected = sel, role = Role.RadioButton) { picked = n }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(if (done) Km.Lime else Km.Line),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$n", style = MaterialTheme.typography.labelMedium.copy(color = if (done) Km.Bg else Km.Muted))
                    }
                    Text(name, style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize), modifier = Modifier.weight(1f))
                    val km = Progression.kmForLevel(Progression.stageLevels[i])
                    Text("Niv. ${Progression.stageLevels[i]} · ${Fmt.kmShort(Math.round(km).toDouble())} km", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val nextStage = (current + 1).coerceAtMost(7)
        val nextLevel = Progression.stageLevels[nextStage - 1]
        KmCard(Modifier.fillMaxWidth()) {
            if (current < 7) {
                val remaining = Progression.kmForLevel(nextLevel) - state.totalKm
                Text(
                    "Prochain stade : ${Progression.stageNames[nextStage - 1]} au niveau $nextLevel, encore ${Fmt.km(remaining)}",
                    style = MaterialTheme.typography.titleSmall,
                )
            } else {
                Text("Forme finale atteinte : chaque tranche de 250 km donne une étoile de prestige.", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "Course 100 XP/km · marche et rando 50 XP/km · saisie manuelle 0 XP · Passe de saison +20 %",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
