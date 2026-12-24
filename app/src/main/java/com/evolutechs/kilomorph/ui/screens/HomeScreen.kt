package com.evolutechs.kilomorph.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Challenges
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.GuideSpot
import com.evolutechs.kilomorph.ui.components.guideSpot
import com.evolutechs.kilomorph.ui.components.VerticalGauges
import com.evolutechs.kilomorph.ui.components.moodFor
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.data.StravaStatus
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.BadgesSummary
import com.evolutechs.kilomorph.ui.components.BadgeMedal
import com.evolutechs.kilomorph.data.Badges
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import com.evolutechs.kilomorph.ui.components.StravaSyncButton
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.BiomeVignette
import com.evolutechs.kilomorph.ui.components.ExpeditionCard
import com.evolutechs.kilomorph.ui.components.JourneyBar
import com.evolutechs.kilomorph.data.Journey
import com.evolutechs.kilomorph.ui.components.Pill
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.components.ShardBadge
import com.evolutechs.kilomorph.ui.components.skyHeader
import com.evolutechs.kilomorph.ui.theme.Km
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(state: AppState, scroll: ScrollState, goTo: (Int) -> Unit) {
    val species = state.species ?: return
    var talking by remember { mutableStateOf(false) }
    val level = state.level
    val gauges = state.gauges
    val nextKm = Progression.kmForLevel(level + 1)
    val today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
        .replaceFirstChar { it.titlecase(Locale.FRENCH) }

    val header = skyHeader()

    ScreenColumn(scroll) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(today, style = MaterialTheme.typography.bodySmall.merge(header))
                Text("Salut !", style = MaterialTheme.typography.headlineMedium.merge(header))
            }
            ShardBadge(Fmt.int(state.shards), onClick = { goTo(3) })
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Pill("${species.element} · forme ${gauges.average} %", species.accent)
                Pill(if (state.performanceMode) "Mode Performance" else "Mode Découverte", Km.Text)
            }
            // Le compagnon en vedette, debout sur son île comme sur un socle ; les jauges, discrètes, en haut à droite.
            // Le tableau de bord remonte sur le bas de l'île : la vue du compagnon annonce une hauteur
            // plus courte que celle qu'elle dessine, et les cartes translucides passent par-dessus.
            BoxWithConstraints(
                Modifier.fillMaxWidth().layout { m, c ->
                    val pl = m.measure(c)
                    val cut = (pl.height * 0.2f).toInt()
                    layout(pl.width, pl.height - cut) { pl.place(0, 0) }
                },
            ) {
                val w = maxWidth
                val h = minOf(w * 1.22f, 500.dp)
                Box(Modifier.fillMaxWidth().height(h)) {
                    Companion3D(
                        species, w, modifier = Modifier.align(Alignment.Center),
                        mood = moodFor(gauges), look = state.look, onTap = { talking = !talking },
                        height = h, hero = true,
                    )
                    // Les 3 derniers badges gagnés, à gauche du compagnon.
                    val recent = Badges.recent(state.stats)
                    if (recent.isNotEmpty()) {
                        Column(
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(top = 40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Km.Glass)
                                .clickable(role = Role.Button, onClickLabel = "Voir tous les badges") { goTo(4) }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Badges", style = MaterialTheme.typography.labelSmall.copy(color = Km.Lime, fontWeight = FontWeight.Bold))
                            recent.forEach { b ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(62.dp)) {
                                    BadgeMedal(b, unlocked = true, size = 40.dp)
                                    Text(
                                        b.title, maxLines = 2, textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp, color = Km.Text),
                                    )
                                }
                            }
                        }
                    }
                    Column(
                        Modifier
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Km.Glass)
                            .clickable(role = Role.Button, onClickLabel = "Voir la forme du compagnon") { goTo(2) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Forme ${gauges.average} %", style = MaterialTheme.typography.labelSmall.copy(color = Km.Lime, fontWeight = FontWeight.Bold))
                        VerticalGauges(gauges, height = 72.dp)
                    }
                }
            }
            AnimatedVisibility(talking, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    when {
                        state.runs.size < 2 -> "Encore ${Fmt.km(nextKm - state.totalKm)} et je passe niveau ${level + 1} !"
                        gauges.average >= 85 -> "Je suis en pleine forme, on continue comme ça !"
                        gauges.average < 45 -> "Je suis un peu à plat… une belle sortie me remonterait !"
                        else -> "Fais mieux que la dernière fois et mes jauges remontent !"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(color = Km.Bg, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Km.Text).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            KmCard(Modifier.fillMaxWidth().guideSpot(GuideSpot.LEVEL), color = Km.Glass, radius = 16.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(species.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text(
                        buildAnnotatedString {
                            append("Niveau ")
                            withStyle(SpanStyle(color = Km.Text, fontWeight = FontWeight.Bold)) { append("$level") }
                            append(" / ${Progression.MAX_LEVEL}")
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(color = Km.Muted),
                    )
                }
                ProgressBar(Progression.levelProgress(state.totalKm), "Progression vers le niveau ${level + 1}", height = 10.dp)
                Row(Modifier.fillMaxWidth()) {
                    Text("${Fmt.km(state.totalKm)} au total", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(
                        if (level >= Progression.MAX_LEVEL) "Niveau maximum" else "Niveau ${level + 1} à ${Fmt.km(nextKm)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Cette semaine", Fmt.km(state.weekKm), Modifier.weight(1f)) { state.weekRecapOpen = true }
            Stat("Série", "${state.streakWeeks} sem.", Modifier.weight(1f))
            Stat("Club", if (state.hasClub) "Actif" else "Découvrir", Modifier.weight(1f)) { state.clubOpen = true }
        }

        OutlineButton("Partager mon bilan de la semaine", Modifier.fillMaxWidth()) { state.weekRecapOpen = true }

        val spot = state.journey
        KmCard(Modifier.fillMaxWidth().guideSpot(GuideSpot.JOURNEY).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { state.journeyOpen = true }, color = Km.Glass) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BiomeVignette(spot.biome, Modifier.size(56.dp, 46.dp))
                Column(Modifier.weight(1f)) {
                    Text("Grand Voyage · ${Fmt.kmShort(spot.km)} / ${Fmt.kmShort(Journey.LENGTH_KM)} km", style = MaterialTheme.typography.labelMedium.copy(color = Km.Muted))
                    Text(spot.biome.label, style = MaterialTheme.typography.titleMedium)
                }
                Text("Carte", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
            }
            JourneyBar(spot)
            val next = spot.biome.next
            Text(
                if (next != null) "Prochain biome : ${next.label}, dans ${Fmt.km(spot.toNextBiome)}."
                else "Dernier biome : le sommet du monde est à ${Fmt.km(spot.toNextBiome)}.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        ExpeditionCard(state)

        BadgesSummary(state.stats, onOpen = { goTo(4) }, modifier = Modifier.fillMaxWidth(), color = Km.Glass)

        val act = state.lastActivity
        if (act != null) KmCard(Modifier.fillMaxWidth(), color = Km.Glass) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Km.LimeDark), contentAlignment = Alignment.Center) {
                    Icon(Icons.Flag, contentDescription = null, tint = Km.Lime, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("${act.title} · ${Fmt.km(act.km)}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (act.title == com.evolutechs.kilomorph.data.GENERATED_TITLE) "Générée par le GOD mode, pas une sortie Strava" else if (state.strava == StravaStatus.DEMO) "Exemple de sortie (mode démo)" else "Synchronisée depuis Strava ${act.whenLabel}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("+${Fmt.int(act.xp)} XP", style = MaterialTheme.typography.titleSmall.copy(color = Km.Lime, fontWeight = FontWeight.Bold))
            }
            if (state.canReplay) OutlineButton("Revoir ma dernière course", Modifier.fillMaxWidth()) { state.replayLastRun() }
            if (state.real) com.evolutechs.kilomorph.ui.components.PoweredByStrava()
        }

        // Défi de la semaine (calculé sur les sorties), ouvre l'onglet Défis.
        state.challenges(0).firstOrNull { it.period == Challenges.WEEK }?.let { c ->
            KmCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { goTo(1) }, color = Km.Glass) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Défi de la semaine · ${c.title}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    val ready = state.challengesToClaim
                    Text(if (ready > 0) "$ready à récupérer" else "Voir", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                }
                ProgressBar(c.pct / 100f, c.title, track = Km.Line2)
                Text(c.meta, style = MaterialTheme.typography.bodySmall)
            }
        }
        // Le générateur de course (GOD mode) n'est que dans le Profil.
        if (state.real) StravaSyncButton(state, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Km.Glass)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize))
    }
}
