package com.evolutechs.kilomorph.ui.screens

import android.widget.Toast
import androidx.compose.foundation.ScrollState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Challenge
import com.evolutechs.kilomorph.data.Challenges
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.GuideSpot
import com.evolutechs.kilomorph.ui.components.guideSpot
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.components.ReferralCard
import com.evolutechs.kilomorph.ui.components.FriendsSearch
import com.evolutechs.kilomorph.ui.components.PseudoCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.SeasonPrize
import com.evolutechs.kilomorph.ui.components.SeasonRoad
import com.evolutechs.kilomorph.ui.components.clubGain
import com.evolutechs.kilomorph.ui.components.SkyText
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun ChallengesScreen(state: AppState, scroll: ScrollState) {
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.openSeason) { if (state.openSeason) { tab = 2; state.openSeason = false } }
    val perf = state.performanceMode
    val labels = listOf("Solo", "Amis", "Saison")

    ScreenColumn(scroll) {
        ScreenHeader("Défis") {
            OutlineButton("Mode ${if (perf) "Performance" else "Découverte"}") { state.togglePerformance() }
        }
        Row(
            Modifier.fillMaxWidth().guideSpot(GuideSpot.CHALLENGES).clip(RoundedCornerShape(14.dp)).background(Km.Card2).padding(4.dp),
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
        SkyText(
            if (perf) "Performance : objectifs en km, D+ et allure."
            else "Découverte : objectifs doux, en nombre de sorties, pour prendre l’habitude.",
            style = MaterialTheme.typography.bodyMedium,
        )
        when (tab) {
            0 -> SoloTab(state)
            1 -> FriendsTab(state)
            else -> SeasonTab(state, scroll)
        }
    }
}

@Composable
private fun DemoNote(state: AppState) {
    if (state.real) return
    SkyText(
        "Mode démo : les défis comptent 3 sorties d’exemple et tes courses simulées. Relie Strava dans le Profil pour tes vraies sorties.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun RulesNote() {
    SkyText(
        "Les défis se mettent à jour à chaque sortie Strava (course, trail ; marche et rando comptent pour moitié, jamais les saisies manuelles).",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun ReadyNote(ready: Int) {
    if (ready == 0) return
    SkyText(
        "$ready défi${if (ready > 1) "s" else ""} réussi${if (ready > 1) "s" else ""} : récupère tes éclats !",
        style = MaterialTheme.typography.titleSmall.copy(color = Km.Lime),
    )
}

/** Solo : les défis à faire ou à récupérer, et l'espace « Défi réalisé » pour ceux déjà récupérés. */
@Composable
private fun SoloTab(state: AppState) {
    var showAchieved by rememberSaveable { mutableStateOf(false) }
    val todo = state.challenges(Challenges.SOLO).filter { !it.claimed }
    val achieved = remember(state.claimedChallenges, state.performanceMode, state.lastActivity) { state.achievedChallenges() }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpaceChip("À faire · ${todo.size}", !showAchieved, Modifier.weight(1f)) { showAchieved = false }
        SpaceChip("Défi réalisé · ${achieved.size}", showAchieved, Modifier.weight(1f)) { showAchieved = true }
    }
    if (showAchieved) AchievedList(achieved) else {
        DemoNote(state)
        ReadyNote(todo.count { it.done })
        if (todo.isEmpty()) SkyText("Tout est récupéré, bravo ! De nouveaux défis arrivent demain.", style = MaterialTheme.typography.bodyMedium)
        ChallengeCards(state, todo, Km.Blue, "ajoutés, défi rangé dans «\u00A0Défi réalisé\u00A0»")
        RulesNote()
    }
}

@Composable
private fun SpaceChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, if (selected) Km.Lime else Km.Line2, RoundedCornerShape(22.dp))
            .background(if (selected) Km.LimeDark else Km.Card2)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall.copy(color = if (selected) Km.Lime else Km.Muted))
    }
}

/** « Défi réalisé » : une ligne par défi récupéré, regroupées par période, les plus récentes en haut. */
@Composable
private fun AchievedList(list: List<Challenges.Achieved>) {
    if (list.isEmpty()) {
        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Rien ici pour l’instant", style = MaterialTheme.typography.titleMedium)
            Text("Réussis un défi puis récupère ses éclats : il viendra se ranger ici.", style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val won = list.sumOf { it.challenge.shards }
    SkyText("${list.size} défi${if (list.size > 1) "s" else ""} · ${Fmt.int(won)} éclats gagnés", style = MaterialTheme.typography.bodyMedium)
    list.take(MAX_ACHIEVED).groupBy { it.period }.forEach { (period, items) ->
        SkyText(period, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            items.forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Km.LimeDark), contentAlignment = Alignment.Center) {
                        Icon(Icons.Check, contentDescription = "Récupéré", tint = Km.Lime, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(a.challenge.title, style = MaterialTheme.typography.titleSmall)
                        Text(a.challenge.kind, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(a.challenge.reward, style = MaterialTheme.typography.labelMedium.copy(color = Km.Muted))
                }
            }
        }
    }
}

private const val MAX_ACHIEVED = 80

/** Saison : la route des défis (un lot gratuit et un lot Club par défi), puis les journées spéciales du mois. */
@Composable
private fun SeasonTab(state: AppState, scroll: ScrollState) {
    val ctx = LocalContext.current
    val road = state.seasonRoad
    val events = state.challenges(Challenges.SEASON_FREE).filter { it.period == Challenges.EVENT }
    val waiting = state.clubLotsWaiting
    val prize = state.seasonCompanion
    val arrived = state.companionsWaiting
    val takeClub = { list: List<Challenge> ->
        val (shards, objects) = state.claimClubLots(list)
        if (shards > 0) Toast.makeText(ctx, clubGain(shards, objects), Toast.LENGTH_LONG).show()
    }
    DemoNote(state)
    ReadyNote((road + events).count { it.done && !it.claimed })
    // Gagné la saison passée, pas encore accueilli.
    arrived.filter { it != prize }.forEach { SeasonPrize(it, road, owned = false, ready = true) { state.welcomeCompanion(it) } }
    SkyText(road.first().period, style = MaterialTheme.typography.titleMedium)
    if (state.hasClub && waiting.size > 1) PrimaryButton("Récupérer mes ${waiting.size} lots du Club", color = Km.Orange) { takeClub(waiting) }
    SeasonRoad(
        road, state.hasClub, scroll,
        onClaim = { c -> if (state.claimChallenge(c)) Toast.makeText(ctx, "${c.reward} ajoutés !", Toast.LENGTH_SHORT).show() },
        onClaimClub = { c -> takeClub(listOf(c)) },
        onClub = { state.clubOpen = true },
        follows = arrived.all { it == prize },
        prize = { SeasonPrize(prize, road, state.ownsSpecies(prize), prize in arrived) { state.welcomeCompanion(prize) } },
    )
    if (!state.hasClub) PrimaryButton("Découvrir le Kilomorph Club", color = Km.Orange) { state.clubOpen = true }
    ChallengeCards(state, events, Km.Lime, "ajoutés à tes éclats")
    RulesNote()
}

/** Cartes de défis par période, avec le bouton pour récupérer les éclats. */
@Composable
private fun ChallengeCards(state: AppState, list: List<Challenge>, color: Color, claimedNote: String) {
    val ctx = LocalContext.current
    var lastPeriod: String? = null
    list.forEach { c ->
        if (c.period != lastPeriod) {
            lastPeriod = c.period
            SkyText(c.period, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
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
                    if (state.claimChallenge(c)) Toast.makeText(ctx, "${c.reward} $claimedNote", Toast.LENGTH_SHORT).show()
                }
                c.done -> Text("Défi réussi ✓", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
            }
        }
    }
}

/**
 * Amis : pseudo#code, recherche de joueurs, liste d'amis, parrainage. Strava interdit de
 * montrer les sorties d'un athlète à un autre : on ne montre que pseudo et compagnon.
 */
@Composable
private fun FriendsTab(state: AppState) {
    if (state.pseudo == null || state.playerTag == null) PseudoCard(state)
    if (state.playerTag != null) FriendsSearch(state)
    SkyText(
        "Tes amis voient ton pseudo et ton compagnon, jamais tes sorties Strava. Les duels arrivent dans une prochaine version.",
        style = MaterialTheme.typography.bodySmall,
    )
    ReferralCard(state)
}
