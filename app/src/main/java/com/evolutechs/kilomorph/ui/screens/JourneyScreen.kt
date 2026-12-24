package com.evolutechs.kilomorph.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Biome
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.Journey
import com.evolutechs.kilomorph.ui.components.BiomeVignette
import com.evolutechs.kilomorph.ui.components.CompanionStill
import com.evolutechs.kilomorph.ui.components.ExpeditionCard
import com.evolutechs.kilomorph.ui.components.JourneyBar
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.theme.Km

/**
 * Carte du Grand Voyage : le biome où se trouve le compagnon, puis les 10 biomes en
 * étapes reliées par le chemin (traversés, en cours, à venir).
 */
@Composable
fun JourneyScreen(state: AppState, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val species = state.species ?: return
    val spot = Journey.spot(state.totalKm)
    val here = spot.biome

    Column(
        Modifier
            .fillMaxSize()
            .background(Km.Bg)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Le Grand Voyage", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${if (spot.lap > 1) "Tour ${spot.lap} · " else ""}${Fmt.kmShort(spot.km)} km sur ${Fmt.kmShort(Journey.LENGTH_KM)} km",
                    style = MaterialTheme.typography.bodyMedium.copy(color = Km.Muted),
                )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Km.Card).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Text("✕", style = MaterialTheme.typography.titleMedium) }
        }

        // Le biome en cours, avec le compagnon dans son paysage.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Km.Card)) {
            Box(Modifier.fillMaxWidth().height(170.dp)) {
                BiomeVignette(here, Modifier.fillMaxSize())
                CompanionStill(species, bob = true, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(130.dp))
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tu es ici", style = MaterialTheme.typography.labelMedium.copy(color = here.color))
                Text(here.label, style = MaterialTheme.typography.titleLarge)
                Text(here.tagline, style = MaterialTheme.typography.bodySmall)
                ProgressBar(spot.inBiome, "Traversée de ${here.label}", height = 10.dp, track = Km.Line2, color = here.color)
                Row {
                    Text("${(spot.inBiome * 100).toInt()} % du biome", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    val next = here.next
                    Text(
                        if (next != null) "${next.label} dans ${Fmt.km(spot.toNextBiome)}" else "Sommet dans ${Fmt.km(spot.toNextBiome)}",
                        style = MaterialTheme.typography.bodySmall.copy(color = Km.Text),
                    )
                }
                JourneyBar(spot, height = 8.dp)
            }
        }

        ExpeditionCard(state)

        Text("Les étapes", style = MaterialTheme.typography.titleMedium)
        Column {
            Biome.entries.forEach { b ->
                val status = when {
                    b.ordinal < here.ordinal -> 0
                    b == here -> 1
                    else -> 2
                }
                Stage(b, status, if (b == here) spot.inBiome else if (status == 0) 1f else 0f, b == Biome.entries.last())
            }
        }
        Text(
            "Chaque km couru fait avancer ton compagnon sur le chemin. Tes balades se déroulent dans le biome où tu te trouves. Au bout des 10 000 km, un nouveau tour commence.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Une étape de la carte : le chemin à gauche (rail coloré + jalon), le biome à droite. */
@Composable
private fun Stage(b: Biome, status: Int, fill: Float, last: Boolean) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(34.dp).fillMaxHeight()) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2
                val top = 34.dp.toPx()
                val w = 6.dp.toPx()
                // Rail jusqu'à l'étape suivante.
                if (!last) {
                    drawLine(Km.Line, Offset(cx, top), Offset(cx, size.height + top), w, StrokeCap.Round)
                    if (fill > 0f) drawLine(b.color, Offset(cx, top), Offset(cx, top + (size.height) * fill), w, StrokeCap.Round)
                }
                val r = 11.dp.toPx()
                when (status) {
                    0 -> drawCircle(b.color, r, Offset(cx, top))
                    1 -> {
                        drawCircle(b.color.copy(alpha = 0.3f), r * 1.6f, Offset(cx, top))
                        drawCircle(b.color, r, Offset(cx, top))
                        drawCircle(Km.Text, r * 0.45f, Offset(cx, top))
                    }
                    else -> {
                        drawCircle(Km.Bg, r, Offset(cx, top))
                        drawCircle(b.color.copy(alpha = 0.6f), r, Offset(cx, top), style = Stroke(2.5.dp.toPx()))
                    }
                }
            }
        }
        Row(
            Modifier
                .weight(1f)
                .padding(start = 8.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (status == 1) Km.Selected else Km.Card)
                .then(if (status == 1) Modifier.border(1.5.dp, b.color, RoundedCornerShape(14.dp)) else Modifier)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BiomeVignette(b, Modifier.size(64.dp, 52.dp), dimmed = status == 2)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "${Fmt.kmShort(b.startKm)} – ${Fmt.kmShort(b.endKm)} km",
                    style = MaterialTheme.typography.labelSmall.copy(color = Km.Muted),
                )
                Text(
                    b.label,
                    style = MaterialTheme.typography.titleSmall.copy(color = if (status == 2) Km.Muted else Km.Text, fontWeight = FontWeight.Bold),
                )
                Text(b.tagline, style = MaterialTheme.typography.bodySmall)
                Text(
                    when (status) {
                        0 -> "Traversé"
                        1 -> "En cours · ${(fill * 100).toInt()} %"
                        else -> "À ${Fmt.kmShort(b.startKm)} km"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(color = if (status == 2) Km.Muted else b.color),
                )
            }
        }
    }
}
