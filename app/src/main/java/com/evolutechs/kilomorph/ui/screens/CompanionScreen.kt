package com.evolutechs.kilomorph.ui.screens

import androidx.compose.foundation.ScrollState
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
import com.evolutechs.kilomorph.data.CosmeticSlot
import com.evolutechs.kilomorph.ui.components.CosmeticTile
import com.evolutechs.kilomorph.ui.components.SpeciesTile
import com.evolutechs.kilomorph.data.GaugeRules
import com.evolutechs.kilomorph.data.GuideSpot
import com.evolutechs.kilomorph.ui.components.guideSpot
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.CompanionStill
import com.evolutechs.kilomorph.ui.components.GaugesPanel
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.SkyText
import com.evolutechs.kilomorph.ui.components.moodFor
import com.evolutechs.kilomorph.ui.theme.Km

/**
 * Le compagnon et sa forme : trois jauges (km, dénivelé, allure) qui montent quand une
 * course fait mieux que la précédente et baissent sinon. On peut aussi changer de compagnon
 * (parmi ceux qu'on possède) et porter ses objets.
 */
@Composable
fun CompanionScreen(state: AppState, scroll: ScrollState) {
    val species = state.species ?: return
    val gauges = state.gauges
    val runs = state.runs
    val last = runs.lastOrNull()
    val previous = runs.getOrNull(runs.size - 2)

    ScreenColumn(scroll) {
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

        com.evolutechs.kilomorph.ui.components.OutlineButton("Studio photo : prends ${species.label} en photo", Modifier.fillMaxWidth()) { state.studioOpen = true }

        KmCard(Modifier.fillMaxWidth().guideSpot(GuideSpot.GAUGES), radius = 16.dp) {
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

        SkyText("Mes compagnons", style = MaterialTheme.typography.titleMedium)
        Species.entries.filter { state.ownsSpecies(it) }.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { sp ->
                    SpeciesTile(sp, sp == species, null, Km.Muted, Modifier.weight(1f)) { state.chooseSpecies(sp) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        SkyText("D’autres compagnons t’attendent dans la boutique, et un au bout de chaque route de saison.", style = MaterialTheme.typography.bodySmall)

        // Objets achetés en boutique ou gagnés (Club, Expéditions) : touche pour le porter ou le retirer.
        SkyText("Mes objets", style = MaterialTheme.typography.titleMedium)
        val inv = state.inventory
        if (inv.isEmpty()) {
            SkyText("Rien pour l’instant : les objets achetés en boutique et ceux que tu gagnes apparaîtront ici.", style = MaterialTheme.typography.bodySmall)
        }
        CosmeticSlot.entries.forEach { sl ->
            val items = inv.filter { it.slot == sl }
            if (items.isNotEmpty()) SkyText(sl.label, style = MaterialTheme.typography.labelLarge.copy(color = Km.Muted))
            items.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        val worn = state.equipped[c.slot] == c.id
                        CosmeticTile(
                            c, species, worn,
                            when { worn -> "Porté · retirer"; c.pass -> "${c.source} · porter"; else -> "Acheté · porter" },
                            if (worn) Km.Lime else Km.Muted,
                            Modifier.weight(1f),
                        ) { if (worn) state.unequip(c.slot) else state.equip(c) }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
