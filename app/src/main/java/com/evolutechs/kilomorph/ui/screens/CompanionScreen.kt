package com.evolutechs.kilomorph.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.GaugeRules
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.CompanionStill
import com.evolutechs.kilomorph.ui.components.GaugesPanel
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.moodFor
import com.evolutechs.kilomorph.ui.theme.Km

/**
 * Le compagnon et sa forme : trois jauges (km, dénivelé, allure) qui montent quand une
 * course fait mieux que la précédente et baissent sinon. On peut aussi changer de compagnon.
 */
@Composable
fun CompanionScreen(state: AppState) {
    val species = state.species ?: return
    val gauges = state.gauges
    val runs = state.demoRuns
    val last = runs.lastOrNull()
    val previous = runs.getOrNull(runs.size - 2)

    ScreenColumn {
        ScreenHeader("Compagnon", subtitle = "${species.label} · niveau ${state.level}")

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Companion3D(species, 170.dp, mood = moodFor(gauges), look = state.look)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Km.Glass).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(species.element, style = MaterialTheme.typography.labelMedium.copy(color = species.accent))
                Text(species.label, style = MaterialTheme.typography.titleLarge)
                Text(species.description, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize))
                Text("Forme : ${gauges.average} %", style = MaterialTheme.typography.titleSmall.copy(color = Km.Lime))
            }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Jauges de forme", style = MaterialTheme.typography.titleMedium)
            GaugesPanel(gauges, last, previous, if (last != null && previous != null) GaugeRules.delta(previous, last) else null)
        }

        KmCard(Modifier.fillMaxWidth()) {
            Text("Comment ça marche", style = MaterialTheme.typography.titleSmall)
            Text(
                "Les jauges sont à 100 % au départ et après ta 1re course. Dès la 2e, chaque course est comparée à la précédente : " +
                    "plus de km, plus de dénivelé ou une allure plus rapide font monter la jauge, sinon elle baisse " +
                    "(de ${GaugeRules.MIN_STEP} à ${GaugeRules.MAX_STEP} points selon l’écart).",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Text("Changer de compagnon", style = MaterialTheme.typography.titleMedium)
        Species.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { sp ->
                    val sel = sp == species
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(2.dp, if (sel) Km.Lime else Color.Transparent, RoundedCornerShape(14.dp))
                            .background(if (sel) Km.Selected else Km.Card)
                            .selectable(selected = sel, role = Role.RadioButton) { state.chooseSpecies(sp) }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CompanionStill(sp, bob = false, modifier = Modifier.size(76.dp))
                        Text(sp.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
