package com.evolutechs.kilomorph.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.evolutechs.kilomorph.ui.components.DOWNLOAD_URL
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Biome
import com.evolutechs.kilomorph.data.Expedition
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.ui.components.BiomeVignette
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.OverlayScreen
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.theme.Km
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Studio photo : le compagnon habillé, dans le paysage de son choix, à partager en image. L'image ne
 * montre aucune donnée de sortie (règle Strava : elles ne s'affichent qu'à l'athlète).
 */
@Composable
fun StudioScreen(state: AppState, onClose: () -> Unit) {
    val species = state.species ?: return
    val ctx = LocalContext.current
    val window = LocalActivity.current?.window
    val scope = rememberCoroutineScope()
    // On arrive souvent d'une Expédition finie : son paysage d'abord si son trophée est sur l'île.
    val start = remember { Expedition.entries.firstOrNull { it.trophy == state.look.deco && state.studioOpenFor(it.biome) }?.biome ?: state.journey.biome }
    var biome by remember { mutableStateOf(start) }
    val done = Expedition.entries.firstOrNull { it.biome == biome && state.expeditionDone(it) }
    val captions = listOfNotNull(done?.let { "${it.title}, terminé !" }, biome.label, state.pseudo?.let { "$it & ${species.label}" }, "Prochaine sortie, qui vient ?", "")
    var caption by remember { mutableIntStateOf(0) }
    val text = captions[caption % captions.size]
    var cheer by remember { mutableIntStateOf(0) }
    var frame by remember { mutableStateOf<Rect?>(null) }
    var busy by remember { mutableStateOf(false) }

    OverlayScreen("Studio photo", "Fais glisser ${species.label} pour le tourner", onClose) {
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
            val h = w * 1.18f
            Box(Modifier.fillMaxWidth().height(h).background(Km.Bg)) {
                BiomeVignette(biome, Modifier.fillMaxSize())
                Companion3D(
                    species, w, modifier = Modifier.align(Alignment.Center), mood = Expression.JOIE,
                    look = state.look, height = h, hero = true, cheer = cheer,
                )
                Text(
                    "KILOMORPH", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime),
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(8.dp)).background(Km.Glass).padding(horizontal = 9.dp, vertical = 5.dp),
                )
                if (text.isNotEmpty()) Text(
                    text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp).clip(RoundedCornerShape(12.dp)).background(Km.Glass).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Changer le texte", Modifier.weight(1f)) { caption++ }
            OutlineButton("Fais la fête !", Modifier.weight(1f)) { cheer++ }
        }
        PrimaryButton(if (busy) "Préparation…" else "Partager la photo") {
            val win = window
            val r = frame
            if (busy || win == null || r == null) return@PrimaryButton
            busy = true
            scope.launch {
                val shot = capture(win, r)
                val ok = shot != null && share(ctx, shot)
                busy = false
                if (!ok) Toast.makeText(ctx, "La photo n’a pas pu être prise. Remonte en haut de l’écran et réessaie.", Toast.LENGTH_LONG).show()
            }
        }
        Text("Paysage", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Biome.entries.forEach { b ->
                val open = state.studioOpenFor(b)
                Column(
                    Modifier
                        .width(92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Km.Card)
                        .border(2.dp, if (b == biome) Km.Lime else Km.Card, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { if (open) biome = b else state.clubOpen = true }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        BiomeVignette(b, Modifier.fillMaxWidth().height(54.dp), dimmed = !open)
                        if (!open) Icon(Icons.Lock, contentDescription = "Avec le Club", tint = Km.Orange, modifier = Modifier.size(20.dp))
                    }
                    Text(b.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
                }
            }
        }
        Text(
            "Les paysages de ton Grand Voyage s’ouvrent en courant ; le Club les ouvre tous. La photo ne montre aucune donnée de tes sorties.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Copie de la zone [r] de la fenêtre, vue 3D comprise (null si elle n'est pas entièrement visible). */
private suspend fun capture(window: Window, r: Rect): Bitmap? {
    val root = window.decorView
    if (r.width() <= 0 || r.height() <= 0 || r.left < 0 || r.top < 0 || r.right > root.width || r.bottom > root.height) return null
    val bmp = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { k ->
        runCatching {
            PixelCopy.request(window, r, bmp, { code -> k.resume(if (code == PixelCopy.SUCCESS) bmp else null) }, Handler(Looper.getMainLooper()))
        }.onFailure { k.resume(null) }
    }
}

private suspend fun share(ctx: Context, bmp: Bitmap): Boolean = runCatching {
    val file = withContext(Dispatchers.IO) {
        File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("kilomorph.png").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, "Mon compagnon sur Kilomorph ! Télécharge l’app sur Google Play : $DOWNLOAD_URL")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    ctx.startActivity(Intent.createChooser(send, "Partager la photo"))
}.isSuccess
