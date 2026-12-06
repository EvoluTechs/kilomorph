package com.evolutechs.kilomorph.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.data.Species
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Nombre de vues pré-calculées par créature (un tour complet). */
private const val FRAMES = 36

/** Durée d'un tour complet en rotation automatique, en secondes. */
private const val TURN_SECONDS = 14f

private object FrameCache {
    private val cache = LruCache<String, List<ImageBitmap>>(6)

    suspend fun load(ctx: Context, species: Species, stage: Int): List<ImageBitmap> {
        val key = "${species.id}_$stage"
        cache.get(key)?.let { return it }
        val frames = withContext(Dispatchers.IO) {
            (0 until FRAMES).map { i ->
                ctx.assets.open("frames/${key}_${i.toString().padStart(2, '0')}.webp").use {
                    BitmapFactory.decodeStream(it).asImageBitmap()
                }
            }
        }
        cache.put(key, frames)
        return frames
    }
}

/**
 * Compagnon en 3D : le modèle 3D de chaque créature est pré-calculé en
 * 36 vues tout autour d'elle (voir tools/companion-render), puis affiché en
 * rotation continue. Fonctionne sur tous les téléphones, sans moteur 3D.
 * Glisser horizontalement fait tourner le compagnon.
 */
@Composable
fun Companion3D(
    species: Species,
    stage: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    spin: Boolean = true,
    onTap: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val frames by produceState<List<ImageBitmap>?>(null, species, stage) {
        value = runCatching { FrameCache.load(ctx, species, stage) }.getOrNull()
    }
    var time by remember { mutableFloatStateOf(0f) }
    var dragTurns by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spin) {
        if (!spin) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    val label = "${species.label}, stade $stage sur 7 : ${Progression.stageNames[stage - 1]}"

    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = label }
            .pointerInput(onTap) { detectTapGestures { onTap?.invoke() } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dx ->
                    change.consume()
                    dragTurns += dx / (this.size.width * 1.5f)
                }
            },
    ) {
        val list = frames ?: return@Canvas
        val turns = (if (spin) time / TURN_SECONDS else 0f) + dragTurns
        val pos = (((turns % 1f) + 1f) % 1f) * FRAMES
        val i0 = floor(pos).toInt() % FRAMES
        val i1 = (i0 + 1) % FRAMES
        val mix = pos - floor(pos)
        val bob = if (spin) sin(time * 2f * PI.toFloat() / 3.8f) * (if (species == Species.BRISE) 0.025f else 0.008f) else 0f
        val side = this.size.minDimension.roundToInt()
        val dst = IntSize(side, side)
        val top = ((this.size.height - side) / 2f + bob * side).roundToInt()
        val left = ((this.size.width - side) / 2f).roundToInt()
        // Fondu entre deux vues voisines pour une rotation fluide.
        drawImage(list[i0], dstOffset = IntOffset(left, top), dstSize = dst)
        if (mix > 0.01f) drawImage(list[i1], dstOffset = IntOffset(left, top), dstSize = dst, alpha = mix)
    }
}
