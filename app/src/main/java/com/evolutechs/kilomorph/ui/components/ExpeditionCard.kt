package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Expedition
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.ui.theme.Km

/** Accueil et carte : l'Expédition en cours, ou l'invitation à partir. Ouvre l'écran des Expéditions. */
@Composable
fun ExpeditionCard(state: AppState) {
    val run = state.expedition
    // Prochaine à proposer : celle qu'on peut commencer, sinon une qu'on n'a pas encore faite.
    val next = Expedition.entries.firstOrNull { state.canStart(it) } ?: Expedition.entries.firstOrNull { state.isOpen(it) && !state.expeditionDone(it) }
    val e = run?.expedition ?: next ?: return
    KmCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { state.expeditionsOpen = true }, color = Km.Glass) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BiomeVignette(e.biome, Modifier.size(56.dp, 46.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (run != null) "Expédition · ${Fmt.kmShort(run.km.coerceAtMost(e.km))} / ${Fmt.kmShort(e.km)} km" else "Pars en Expédition · ${Fmt.kmShort(e.km)} km",
                    style = MaterialTheme.typography.labelMedium.copy(color = Km.Orange),
                )
                Text(e.title, style = MaterialTheme.typography.titleMedium)
            }
            Text(if (run?.done == true) "Trophée !" else "Voir", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
        }
        if (run != null) ProgressBar(run.fraction, "Expédition ${e.title}", track = Km.Line2, color = e.biome.color)
        else Text(e.pitch, style = MaterialTheme.typography.bodySmall)
    }
}
