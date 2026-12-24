package com.evolutechs.kilomorph.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Daylight
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Hauteur du fond, commun à l'accueil et aux autres onglets. */
val HomeBackdropHeight = 660.dp

// Repère du dessin (tools/home-backdrop/render.js) : écran de 411 × 660, image large de 571.
// Le débord couvre les 4 glissements de NEAR, de l'accueil au dernier onglet.
private const val VIEW_W = 411f
private const val VIEW_H = 660f
private const val IMAGE_W = 571f

private const val LAST_PAGE = 4f

/** Calque du dessin : bande verticale occupée et glissement à chaque onglet. */
private enum class Layer(val file: String, val top: Float, val bottom: Float, val drift: Float) {
    SKY("sky", 0f, 400f, 6f),
    FAR("far", 200f, 400f, 18f),
    // Le lac suit le ciel : le reflet reste sous le soleil ou la lune.
    LAKE("lake", 350f, 540f, 6f),
    NEAR("near", 240f, 660f, 40f),
}

/** Vrai pendant les heures de jour ; suit l'heure du téléphone tant que l'écran est affiché. */
@Composable
fun rememberIsDay(): Boolean {
    var day by remember { mutableStateOf(Daylight.isDay(ZonedDateTime.now())) }
    LaunchedEffect(Unit) {
        while (true) {
            day = Daylight.isDay(ZonedDateTime.now())
            delay(20_000)
        }
    }
    return day
}

/**
 * Fond des onglets : lac et collines au soleil le jour, montagnes sous la lune la nuit.
 * [page] : position du carrousel ; les calques glissent en parallaxe d'un onglet à l'autre.
 */
@Composable
fun HomeBackdrop(day: Boolean, page: () -> Float, modifier: Modifier = Modifier) {
    Crossfade(day, modifier.clipToBounds(), animationSpec = tween(1500), label = "jour-nuit") { isDay ->
        val ctx = LocalContext.current
        val layers by produceState<List<ImageBitmap>?>(null) { value = load(ctx, if (isDay) "jour" else "nuit") }
        var time by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
        }
        Canvas(Modifier.fillMaxSize()) {
            val s = max(size.width / VIEW_W, size.height / VIEW_H)
            val left = (size.width - VIEW_W * s) / 2f
            val p = page().coerceIn(0f, LAST_PAGE)
            val sky = if (isDay) Color(0xFFC6E5E4) else Color(0xFF224873)
            val images = layers
            if (images == null) {
                drawRect(sky)
            } else Layer.entries.forEachIndexed { i, layer ->
                val x = left - p * layer.drift * s
                drawImage(
                    images[i],
                    dstOffset = IntOffset(x.roundToInt(), (layer.top * s).roundToInt()),
                    dstSize = IntSize((IMAGE_W * s).roundToInt(), ((layer.bottom - layer.top) * s).roundToInt()),
                )
                if (layer == Layer.SKY) withTransform({ translate(x, 0f); scale(s, s, Offset.Zero) }) {
                    if (isDay) birds(time) else stars(time)
                }
            }
            // Fondu vers le fond de l'app.
            val fade = 160.dp.toPx()
            drawRect(
                Brush.verticalGradient(listOf(Km.Bg.copy(alpha = 0f), Km.Bg), startY = size.height - fade, endY = size.height),
                topLeft = Offset(0f, size.height - fade), size = Size(size.width, fade),
            )
        }
    }
}

private suspend fun load(ctx: Context, name: String): List<ImageBitmap>? = withContext(Dispatchers.IO) {
    runCatching {
        Layer.entries.map { l ->
            ctx.assets.open("backdrops/${name}_${l.file}.webp").use { BitmapFactory.decodeStream(it).asImageBitmap() }
        }
    }.getOrNull()
}

/** Vol d'oiseaux qui tourne lentement devant le soleil : position, taille, décalage de battement. */
private val flock = listOf(
    Triple(Offset(0f, 0f), 1f, 0f), Triple(Offset(-26f, 12f), 0.8f, 0.3f), Triple(Offset(24f, 10f), 0.9f, 0.5f),
    Triple(Offset(-46f, 28f), 0.7f, 0.15f), Triple(Offset(50f, 24f), 0.75f, 0.6f),
)

private fun DrawScope.birds(t: Float) {
    val a = t * 2f * PI.toFloat() / 40f
    val cx = 200f + 70f * sin(a)
    val cy = 196f + 14f * cos(a * 2f)
    flock.forEach { (at, k, shift) ->
        withTransform({ translate(cx + at.x, cy + at.y); scale(k, k, Offset.Zero) }) {
            bird(0f, 0f, 1.1f - 1.2f * wave(t, 0.9f, shift), 2f, Color(0xFFB4552F))
        }
    }
}

/** Étoiles qui scintillent, en plus de celles du dessin. */
private val twinkling = List(24) { i -> Offset((i * 97 + 31) % 411f, (i * 61 + 17) % 250f) }

private fun DrawScope.stars(t: Float) = twinkling.forEachIndexed { i, at ->
    // Pas d'étoile devant la lune.
    if ((at - Offset(236f, 98f)).getDistance() > 40f) {
        drawCircle(Color.White, radius = 1.1f + (i % 3) * 0.3f, center = at, alpha = 0.15f + 0.85f * wave(t, 2.6f + i % 5, i * 0.7f))
    }
}
