package com.evolutechs.kilomorph.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Cosmetic
import com.evolutechs.kilomorph.data.Cosmetics
import com.evolutechs.kilomorph.data.Expedition
import com.evolutechs.kilomorph.data.ExpeditionRun
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.gl.Thumbnails
import com.evolutechs.kilomorph.ui.components.BiomeVignette
import com.evolutechs.kilomorph.ui.components.CompanionStill
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.OverlayScreen
import com.evolutechs.kilomorph.ui.components.Pill
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.theme.Km
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Les Expéditions : celle en cours avec son carnet de voyage, puis les autres. */
@Composable
fun ExpeditionScreen(state: AppState, onClose: () -> Unit) {
    val run = state.expedition
    var won by remember { mutableStateOf<Pair<Expedition, Cosmetic>?>(null) }
    var reading by remember { mutableStateOf<Expedition?>(null) }
    OverlayScreen("Expéditions", "Des voyages courts, en plus du Grand Voyage", onClose) {
        won?.let { (e, trophy) ->
            KmCard(Modifier.fillMaxWidth(), color = Km.Selected, radius = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Trophy(e, true, 96.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Expédition terminée !", style = MaterialTheme.typography.labelMedium.copy(color = Km.Orange))
                        Text(trophy.name, style = MaterialTheme.typography.titleLarge)
                        Text("+${e.shards} éclats. Le trophée est posé sur ton île.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                PrimaryButton("Garder un souvenir en photo") { state.studioOpen = true; onClose() }
            }
        }
        if (run != null) Current(state, run) { state.finishExpedition()?.let { won = run.expedition to it; reading = run.expedition } }
        else if (won == null) Text(
            "Choisis une destination. Chaque sortie Strava qui commence après ton départ fait avancer l’Expédition et le Grand Voyage à la fois.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text("Destinations", style = MaterialTheme.typography.titleMedium)
        Expedition.entries.filter { it != run?.expedition }.forEach { e ->
            Destination(state, e, busy = run != null, open = reading == e) { reading = if (reading == e) null else e }
        }
        Text("Une nouvelle Expédition ouvre chaque mois. Une Expédition commencée se termine toujours, même sans le Club.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Current(state: AppState, run: ExpeditionRun, onFinish: () -> Unit) {
    val e = run.expedition
    val species = state.species ?: return
    var leaving by remember(e) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Km.Card)) {
        Box(Modifier.fillMaxWidth().height(160.dp)) {
            BiomeVignette(e.biome, Modifier.fillMaxSize())
            CompanionStill(species, bob = true, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(124.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { Trophy(e, run.done, 58.dp) }
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("En route", style = MaterialTheme.typography.labelMedium.copy(color = Km.Orange))
            Text(e.title, style = MaterialTheme.typography.titleLarge)
            ProgressBar(run.fraction, "Expédition ${e.title}", height = 10.dp, track = Km.Line2, color = e.biome.color)
            Row {
                Text("${Fmt.kmShort(run.km.coerceAtMost(e.km))} km sur ${Fmt.kmShort(e.km)} km", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(if (run.done) "Arrivée !" else "Encore ${Fmt.km(run.left)}", style = MaterialTheme.typography.bodySmall.copy(color = Km.Text))
            }
            if (run.done) PrimaryButton("Récupérer le trophée et ${e.shards} éclats", color = Km.Orange, onClick = onFinish)
            Diary(e, run.pages)
            if (!run.done) {
                if (leaving) {
                    Text("Abandonner efface les km de cette Expédition. Ton Grand Voyage ne change pas.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlineButton("Continuer", Modifier.weight(1f)) { leaving = false }
                        OutlineButton("Abandonner", Modifier.weight(1f)) { state.abandonExpedition() }
                    }
                } else OutlineButton("Changer de destination") { leaving = true }
            }
        }
    }
}

/** Carnet de voyage, raconté par le compagnon : les [pages] premières pages sont ouvertes. */
@Composable
private fun Diary(e: Expedition, pages: Int) {
    Text("Carnet de voyage", style = MaterialTheme.typography.titleMedium)
    e.chapters.forEachIndexed { i, (title, text) ->
        val open = i < pages
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (open) Km.Selected else Km.Card2).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                if (open) "${i + 1}. $title" else "${i + 1}. Page fermée · à ${Fmt.kmShort(Expedition.pageKm(e, i))} km",
                style = MaterialTheme.typography.titleSmall.copy(color = if (open) Km.Text else Km.Muted),
            )
            if (open) Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic))
        }
    }
}

@Composable
private fun Destination(state: AppState, e: Expedition, busy: Boolean, open: Boolean, onRead: () -> Unit) {
    val done = state.expeditionDone(e)
    val isOpen = state.isOpen(e)
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(contentAlignment = Alignment.Center) {
                BiomeVignette(e.biome, Modifier.size(84.dp, 76.dp), dimmed = !isOpen)
                Trophy(e, done, 62.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleMedium)
                Text(e.pitch, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("${Fmt.kmShort(e.km)} km", e.biome.color, Km.Card2)
                    Pill(if (done) "Terminée ✓" else if (e.free) "Offerte" else "Club", if (done || e.free) Km.Lime else Km.Orange, Km.Card2)
                }
            }
        }
        when {
            done -> OutlineButton(if (open) "Refermer le carnet" else "Relire le carnet", Modifier.fillMaxWidth(), onRead)
            !isOpen -> Text("Ouvre le ${e.opens.format(OPENS)}", style = MaterialTheme.typography.labelMedium.copy(color = Km.Muted))
            busy -> Text("Termine ou quitte d’abord l’Expédition en cours.", style = MaterialTheme.typography.bodySmall)
            state.canStart(e) -> PrimaryButton("Partir") { state.startExpedition(e) }
            else -> PrimaryButton("Partir avec le Club", color = Km.Orange) { state.clubOpen = true }
        }
        if (done && open) Diary(e, e.chapters.size)
    }
}

private val OPENS = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)

/** Trophée en 3D, en silhouette tant qu'il n'est pas gagné. */
@Composable
private fun Trophy(e: Expedition, won: Boolean, size: Dp) {
    val img by produceState<ImageBitmap?>(null, e) { value = Thumbnails.prop(e.trophy)?.asImageBitmap() }
    img?.let {
        Image(
            it, contentDescription = "Trophée : ${Cosmetics.byId(e.trophy)?.name}", modifier = Modifier.size(size),
            alpha = if (won) 1f else 0.75f,
            colorFilter = if (won) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.15f) }),
        )
    }
}
