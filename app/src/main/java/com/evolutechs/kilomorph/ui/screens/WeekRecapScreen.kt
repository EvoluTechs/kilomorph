package com.evolutechs.kilomorph.ui.screens

import android.graphics.Rect
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.WeekRecap
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.ui.components.BiomeVignette
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.DOWNLOAD_URL
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.OverlayScreen
import com.evolutechs.kilomorph.ui.components.PoweredByStrava
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.captureWindow
import com.evolutechs.kilomorph.ui.components.shareImage
import com.evolutechs.kilomorph.ui.theme.Km
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private fun n(count: Int, word: String) = "$count $word${if (count > 1) "s" else ""}"

/** Bilan de la semaine à partager en image : gratuit pour tous, envoyé seulement quand le joueur partage. */
@Composable
fun WeekRecapScreen(state: AppState, onClose: () -> Unit) {
    val species = state.species ?: return
    val ctx = LocalContext.current
    val window = LocalActivity.current?.window
    val scope = rememberCoroutineScope()
    val monday = remember { WeekRecap.mondayOf(LocalDate.now()) }
    val outings = state.outings
    val current = remember(outings) { state.weekRecap(monday) }
    val previous = remember(outings) { state.weekRecap(monday.minusWeeks(1)) }
    // Le lundi matin, c'est la semaine finie qu'on a envie de montrer.
    var last by remember { mutableStateOf(current.empty && !previous.empty) }
    val recap = if (last) previous else current
    val withKm = WeekRecap.KM_ALLOWED && state.recapKm
    var cheer by remember { mutableIntStateOf(0) }
    var frame by remember { mutableStateOf<Rect?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var panel by remember { mutableIntStateOf(0) }

    OverlayScreen("Bilan de la semaine", "Fais glisser ${species.label} pour le tourner", onClose) {
        // Le cadre : exactement ce qui sera partagé.
        BoxWithConstraints(
            Modifier.fillMaxWidth().onGloballyPositioned { c ->
                val at = c.positionInWindow()
                val x = at.x.roundToInt()
                val y = at.y.roundToInt()
                frame = Rect(x, y, x + c.size.width, y + c.size.height)
            },
        ) {
            val w = maxWidth
            val h = w * 1.25f
            // La vue 3D s'arrête juste sous le haut du bandeau, quelle que soit sa hauteur.
            val scene = if (panel == 0) h * 0.68f else maxOf(h * 0.5f, h - with(LocalDensity.current) { panel.toDp() } + 16.dp)
            Box(Modifier.fillMaxWidth().height(h).background(Km.Bg).clipToBounds()) {
                // Un peu plus grand que le cadre : les coins arrondis de la vignette restent dehors.
                BiomeVignette(state.journey.biome, Modifier.align(Alignment.Center).requiredSize(w + 26.dp, h + 26.dp))
                Companion3D(
                    species, w, modifier = Modifier.align(Alignment.TopCenter), mood = Expression.JOIE,
                    look = state.look, height = scene, hero = true, cheer = cheer, onReady = { ready = true },
                )
                Text(
                    "KILOMORPH", style = MaterialTheme.typography.titleSmall.copy(color = Km.Lime, fontWeight = FontWeight.Bold),
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(8.dp)).background(Km.Glass).padding(horizontal = 9.dp, vertical = 5.dp),
                )
                Summary(recap, withKm, strava = state.real, Modifier.align(Alignment.BottomCenter).onSizeChanged { panel = it.height })
            }
        }
        if (recap.empty) {
            Text("Pas encore de sortie sur cette semaine : cours, et ton bilan se remplira ici.", style = MaterialTheme.typography.bodyMedium)
        } else PrimaryButton(if (busy || !ready) "Préparation…" else "Partager mon bilan") {
            val win = window
            val r = frame
            if (busy || !ready || win == null || r == null) return@PrimaryButton
            busy = true
            scope.launch {
                val shot = captureWindow(win, r)
                val ok = shot != null && shareImage(
                    ctx, shot, "Ma semaine sur Kilomorph avec ${species.label} ! Télécharge l’app sur Google Play : $DOWNLOAD_URL", "Partager mon bilan",
                )
                busy = false
                if (!ok) Toast.makeText(ctx, "L’image n’a pas pu être prise. Remonte en haut de l’écran et réessaie.", Toast.LENGTH_LONG).show()
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(if (last) "Voir cette semaine" else "Semaine dernière", Modifier.weight(1f)) { last = !last }
            if (WeekRecap.KM_ALLOWED) OutlineButton(if (withKm) "Masquer mes km" else "Montrer mes km", Modifier.weight(1f)) { state.showRecapKm(!withKm) }
        }
        OutlineButton("Fais la fête !", Modifier.fillMaxWidth()) { cheer++ }
        Text(
            (if (recap.walks) "Les marches et randos comptent à moitié, comme partout dans l’app. " else "") +
                "Rien n’est publié sans toi : l’image part seulement là où tu l’envoies.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Bandeau du bas de l'image : la semaine en chiffres. */
@Composable
private fun Summary(recap: WeekRecap, withKm: Boolean, strava: Boolean, modifier: Modifier) {
    val type = MaterialTheme.typography
    Column(
        modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(16.dp)).background(Km.Glass).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text("Ma semaine ${recap.label}", style = type.labelMedium.copy(color = Km.Muted))
        Row(Modifier.fillMaxWidth()) {
            Text(
                if (withKm) Fmt.km(recap.km) else n(recap.outings, "sortie"),
                style = type.headlineLarge.copy(color = Km.Lime), maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline(),
            )
            if (withKm && !recap.empty) Text("en ${n(recap.outings, "sortie")}", style = type.titleSmall, modifier = Modifier.alignByBaseline())
        }
        val names = recap.shownNames(withKm).take(2).joinToString(" · ")
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (recap.challenges) { 0 -> "Mes jours actifs"; 1 -> "1 défi réussi"; else -> "${recap.challenges} défis réussis" },
                    style = type.titleSmall, modifier = Modifier.weight(1f),
                )
                Days(recap.days)
            }
            if (names.isNotEmpty()) Text(names, style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (recap.generated) Text("Avec des courses générées (GOD mode)", style = type.labelSmall.copy(color = Km.Orange))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Kilomorph, sur Google Play", style = type.labelSmall, modifier = Modifier.weight(1f))
            if (strava) PoweredByStrava(height = 10.dp)
        }
    }
}

/** Les sept jours, allumés quand il y a eu une sortie. */
@Composable
private fun Days(days: List<Boolean>) {
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "${days.count { it }} jours actifs sur 7" },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        days.forEachIndexed { i, on ->
            Box(Modifier.size(19.dp).clip(CircleShape).background(if (on) Km.Lime else Km.Line), contentAlignment = Alignment.Center) {
                Text("LMMJVSD"[i].toString(), style = MaterialTheme.typography.labelSmall.copy(color = if (on) Km.Bg else Km.Muted))
            }
        }
    }
}
