package com.evolutechs.kilomorph.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Demo
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.shadowed
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun ChallengesScreen(state: AppState, goTo: (Int) -> Unit) {
    var tab by remember { mutableIntStateOf(1) }
    val ctx = LocalContext.current
    val perf = state.performanceMode
    val labels = listOf("Solo", "Amis", "Saison")
    val kindColors = listOf(Km.Blue, Km.Orange, Km.Lime)

    ScreenColumn {
        ScreenHeader("Défis") {
            OutlineButton("Mode ${if (perf) "Performance" else "Découverte"}") { state.togglePerformance() }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Km.Card2).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            labels.forEachIndexed { i, l ->
                val sel = i == tab
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) Km.Line else Color.Transparent)
                        .selectable(selected = sel, role = Role.Tab) { tab = i },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(l, style = MaterialTheme.typography.titleSmall.copy(color = if (sel) Km.Text else Km.Muted))
                }
            }
        }
        Text(
            if (perf) "Performance : ligues par division de km hebdo, défis d’allure, records personnels."
            else "Découverte : objectifs doux, en nombre de sorties, pour prendre l’habitude.",
            style = MaterialTheme.typography.bodyMedium.merge(shadowed),
        )
        Demo.challenges(tab, perf, state.weekKm).forEach { c ->
            KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(c.kind, style = MaterialTheme.typography.labelMedium.copy(color = kindColors[tab]))
                        Text(c.title, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        c.reward,
                        style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime),
                        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(Km.LimeDark).padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
                ProgressBar(c.pct / 100f, c.title)
                Text(c.meta, style = MaterialTheme.typography.bodySmall)
            }
        }
        val cta = listOf("Choisir un objectif", "Défier un ami", "Voir le Passe de saison")[tab]
        PrimaryButton(cta) {
            if (tab == 2) goTo(3)
            else Toast.makeText(ctx, "Bientôt disponible : il faut d’abord le serveur Kilomorph.", Toast.LENGTH_SHORT).show()
        }
    }
}
