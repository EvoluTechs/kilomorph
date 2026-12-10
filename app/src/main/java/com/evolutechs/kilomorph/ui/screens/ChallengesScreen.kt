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
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.components.ReferralCard
import com.evolutechs.kilomorph.ui.components.FriendsSearch
import com.evolutechs.kilomorph.ui.components.PseudoCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.shadowed
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun ChallengesScreen(state: AppState, goTo: (Int) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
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
            if (perf) "Performance : objectifs en km, D+ et allure."
            else "Découverte : objectifs doux, en nombre de sorties, pour prendre l’habitude.",
            style = MaterialTheme.typography.bodyMedium.merge(shadowed),
        )
        if (tab == 1) FriendsTab(state) else ChallengeList(state, tab, kindColors[tab], goTo)
    }
}

/** Défis calculés d'un onglet (Solo ou Saison), avec le bouton pour récupérer les éclats. */
@Composable
private fun ChallengeList(state: AppState, tab: Int, color: Color, goTo: (Int) -> Unit) {
    val ctx = LocalContext.current
    val list = state.challenges(tab)
    val ready = list.count { it.done && !it.claimed }
    if (!state.real) {
        Text(
            "Mode démo : les défis comptent 3 sorties d’exemple et tes courses simulées. Relie Strava dans le Profil pour tes vraies sorties.",
            style = MaterialTheme.typography.bodySmall.merge(shadowed),
        )
    }
    if (ready > 0) {
        Text(
            "$ready défi${if (ready > 1) "s" else ""} réussi${if (ready > 1) "s" else ""} : récupère tes éclats !",
            style = MaterialTheme.typography.titleSmall.merge(shadowed).copy(color = Km.Lime),
        )
    }
    val done = list.count { it.done }
    Text(
        "$done défi${if (done > 1) "s" else ""} réussi${if (done > 1) "s" else ""} sur ${list.size}",
        style = MaterialTheme.typography.bodySmall.merge(shadowed),
    )
    var lastPeriod: String? = null
    list.forEach { c ->
        if (c.period != lastPeriod) {
            lastPeriod = c.period
            Text(c.period, style = MaterialTheme.typography.titleMedium.merge(shadowed), modifier = Modifier.padding(top = 6.dp))
        }
        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(c.kind, style = MaterialTheme.typography.labelMedium.copy(color = color))
                    Text(c.title, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    if (c.claimed) "Récupéré" else c.reward,
                    style = MaterialTheme.typography.labelMedium.copy(color = if (c.claimed) Km.Muted else Km.Lime),
                    modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(Km.LimeDark).padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
            ProgressBar(c.pct / 100f, c.title)
            Text(c.meta, style = MaterialTheme.typography.bodySmall)
            when {
                c.done && !c.claimed -> PrimaryButton("Récupérer ${c.reward}") {
                    if (state.claimChallenge(c)) Toast.makeText(ctx, "${c.reward} ajoutés !", Toast.LENGTH_SHORT).show()
                }
                c.done -> Text("Défi réussi ✓", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
            }
        }
    }
    if (tab == 2) PrimaryButton("Voir le Passe de saison") { goTo(3) }
    Text(
        "Les défis se mettent à jour à chaque sortie Strava (course, trail ; marche et rando comptent pour moitié, jamais les saisies manuelles).",
        style = MaterialTheme.typography.bodySmall.merge(shadowed),
    )
}

/**
 * Amis : pseudo#code, recherche de joueurs, liste d'amis, parrainage. Strava interdit de
 * montrer les sorties d'un athlète à un autre : on ne montre que pseudo et compagnon.
 */
@Composable
private fun FriendsTab(state: AppState) {
    if (state.pseudo == null || state.playerTag == null) PseudoCard(state)
    if (state.playerTag != null) FriendsSearch(state)
    Text(
        "Tes amis voient ton pseudo et ton compagnon, jamais tes sorties Strava. Les duels arrivent dans une prochaine version.",
        style = MaterialTheme.typography.bodySmall.merge(shadowed),
    )
    ReferralCard(state)
}
