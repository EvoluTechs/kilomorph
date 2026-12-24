package com.evolutechs.kilomorph.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.gl.CompanionScene
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.gl.GlView
import com.evolutechs.kilomorph.gl.KmmModel
import com.evolutechs.kilomorph.gl.Look
import com.evolutechs.kilomorph.gl.Models
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Une vue fixe par créature, utilisée si la 3D n'est pas disponible et pour les vignettes. */
object CompanionStills {
    private val cache = LruCache<String, ImageBitmap>(16)

    suspend fun load(ctx: Context, species: Species): ImageBitmap? {
        val key = species.id
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                ctx.assets.open("frames/$key.webp").use { BitmapFactory.decodeStream(it).asImageBitmap() }
            }.getOrNull()
        }?.also { cache.put(key, it) }
    }
}

/** Mémorise les appareils où OpenGL a échoué, pour ne pas réessayer à chaque écran. */
internal object Gl3D {
    var failed by mutableStateOf(false)
}

/**
 * Compagnon vivant en vraie 3D temps réel (OpenGL ES), sur son île : il respire,
 * cligne des yeux, change d'expression et se retourne en marchant. Un appui le fait
 * réagir ; glisser horizontalement fait tourner l'île. Si la 3D n'est pas disponible sur le
 * téléphone, ou pour une vignette fixe ([spin] = false), une vue pré-calculée est affichée.
 */
@Composable
fun Companion3D(
    species: Species,
    size: Dp,
    modifier: Modifier = Modifier,
    spin: Boolean = true,
    mood: Expression = Expression.NEUTRE,
    look: Look = Look(),
    onTap: (() -> Unit)? = null,
    /** Hauteur de la vue (par défaut carrée). */
    height: Dp = size,
    /** Cadrage « vedette » : compagnon en grand, debout sur son île comme sur un socle. */
    hero: Boolean = false,
    /** Change de valeur (> 0) pour jouer la célébration portée par [look]. */
    cheer: Int = 0,
    /** Le compagnon est dessiné à l'écran (avant, une photo le manquerait). */
    onReady: () -> Unit = {},
) {
    val label = "${species.label} : ${species.description}"
    val use3D = spin && !Gl3D.failed
    val ctx = LocalContext.current
    val model by produceState<KmmModel?>(null, species, use3D) {
        value = null
        if (use3D) {
            value = withContext(Dispatchers.IO) { runCatching { Models.load(ctx, species.id) }.getOrNull() }
            if (value == null) Gl3D.failed = true
        }
    }
    val scene = remember(model) { model?.let { CompanionScene(it, seed = species.ordinal * 10 + 3, speciesId = species.id) } }
    LaunchedEffect(scene, mood) { scene?.mood = mood }
    LaunchedEffect(scene, look) { scene?.look = look }
    LaunchedEffect(scene, hero) { scene?.hero = hero }
    LaunchedEffect(cheer) { if (cheer > 0) scene?.celebrate(look.emote) }

    Box(modifier.size(size, height).semantics { contentDescription = label }) {
        if (use3D) {
            if (scene != null) key(scene) {
                AndroidView(
                    factory = { c -> GlView(c, scene) { Gl3D.failed = true }.also { it.onFirstFrame = onReady } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            CompanionStill(species, spin, Modifier.fillMaxSize())
            LaunchedEffect(Unit) { onReady() }
        }
        // Calque de gestes au-dessus de la vue 3D.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(onTap, scene) { detectTapGestures { scene?.poke(); onTap?.invoke() } }
                .pointerInput(scene) {
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        scene?.drag(dx / this.size.width * 2.6f)
                    }
                },
        )
    }
}

/** Vue fixe du compagnon (avec un léger flottement si [bob]). */
@Composable
fun CompanionStill(species: Species, bob: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val image by produceState<ImageBitmap?>(null, species) { value = CompanionStills.load(ctx, species) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(bob) {
        if (!bob) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier) {
        val img = image ?: return@Canvas
        val side = this.size.minDimension.roundToInt()
        val dy = if (bob) sin(time * 2f * PI.toFloat() / 3.8f) * 0.012f * side else 0f
        drawImage(
            img,
            dstOffset = IntOffset(((this.size.width - side) / 2f).roundToInt(), ((this.size.height - side) / 2f + dy).roundToInt()),
            dstSize = IntSize(side, side),
        )
    }
}
