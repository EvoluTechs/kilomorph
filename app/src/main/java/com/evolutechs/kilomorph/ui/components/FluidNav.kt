package com.evolutechs.kilomorph.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Hauteur de la barre du bas, que les écrans défilants laissent libre sous leur contenu. */
val LocalNavSpace = staticCompositionLocalOf { 0.dp }

data class NavItem(val label: String, val icon: ImageVector)

private val SidePadding = 6.dp
private val IconSize = 22.dp
private val IconY = 22.dp // centre des icônes au repos, depuis le haut de la barre
private val BubbleRadius = 23.dp
private val BubbleY = 6.dp // centre de la bulle : elle dépasse au-dessus de la barre
private val BubbleDive = 46.dp // descente qui la cache entièrement derrière la barre
private val NotchRadius = 29.dp
private val ShoulderRadius = 16.dp

private val slide = CubicBezierEasing(0.45f, 0.05f, 0.2f, 1f)

/**
 * Barre du bas à creux glissant : la bulle de l'onglet actif plonge derrière la barre, le creux glisse
 * jusqu'au nouvel onglet, puis la bulle y remonte pendant que son icône se dessine.
 */
@Composable
fun FluidNav(items: List<NavItem>, active: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val glyphs = remember(items) { items.map { Glyph(it.icon) } }
    val notch = remember { Animatable(active.toFloat()) } // position du creux, en onglets
    val rise = remember { Animatable(1f) } // 0 = bulle cachée, 1 = bulle posée dans le creux
    val ink = remember { Animatable(1f) } // part de l'icône déjà dessinée
    var shown by remember { mutableIntStateOf(active) } // onglet dont la bulle porte l'icône

    LaunchedEffect(active) {
        launch { notch.animateTo(active.toFloat(), tween(400, delayMillis = 60, easing = slide)) }
        if (shown != active) {
            rise.animateTo(0f, tween(140, easing = FastOutLinearInEasing))
            shown = active
            ink.snapTo(0f)
        }
        launch { ink.animateTo(1f, tween(380, delayMillis = 200, easing = LinearOutSlowInEasing)) }
        // Court palier : la bulle ne ressort qu'une fois le creux presque arrivé.
        rise.animateTo(rise.value, tween(100))
        rise.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 380f))
    }

    val bar = remember { Path() }
    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(Unit) {} // la barre ne laisse pas passer les touchers vers l'écran du dessous
            .drawBehind {
                val pad = SidePadding.toPx()
                val slot = (size.width - 2 * pad) / items.size
                fun centerX(i: Float) = pad + slot * (i + 0.5f)
                val x = centerX(notch.value)
                val up = rise.value
                val restY = BubbleY.toPx()
                val bubbleY = restY + (1f - up) * BubbleDive.toPx()

                drawCircle(Km.Lime, BubbleRadius.toPx(), Offset(x, bubbleY))
                glyphs[shown].draw(this, Offset(x, bubbleY), IconSize.toPx(), Km.Bg, ink.value)

                // Le creux est un peu moins profond pendant le trajet, sans bulle.
                notchedBar(bar, x, lerp(-2.dp.toPx(), restY, up.coerceIn(0f, 1f)), NotchRadius.toPx(), ShoulderRadius.toPx())
                drawPath(bar, Km.Selected)
                drawPath(bar, Km.Line2, style = Stroke(1.dp.toPx()))

                // Les icônes s'effacent au passage du creux et reviennent derrière lui.
                glyphs.forEachIndexed { i, g ->
                    val a = ((abs(notch.value - i) - 0.4f) / 0.5f).coerceIn(0f, 1f)
                    if (a > 0f) g.draw(this, Offset(centerX(i.toFloat()), IconY.toPx()), IconSize.toPx(), Km.Muted.copy(alpha = a), 1f)
                }
            }
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SidePadding).selectableGroup()) {
            items.forEachIndexed { i, item ->
                val color by animateColorAsState(if (i == active) Km.Lime else Km.Muted, tween(250), label = "onglet")
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 62.dp)
                        // Pas d'ondulation : la bulle et le creux répondent au toucher.
                        .selectable(selected = i == active, interactionSource = null, indication = null, role = Role.Tab) { onPick(i) }
                        .padding(top = 40.dp, bottom = 8.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        item.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall.copy(color = color),
                    )
                }
            }
        }
    }
}

/** Contour de la barre : bord droit creusé d'un arc de centre ([x], [cy]), raccordé par deux épaules rondes. */
private fun DrawScope.notchedBar(path: Path, x: Float, cy: Float, r: Float, shoulder: Float) {
    val reach = r + shoulder
    val dy = shoulder - cy
    val dx = sqrt(reach * reach - dy * dy)
    // Angle, vu du centre de l'épaule gauche, du point où elle rejoint le creux.
    val turn = Math.toDegrees(atan2(-dy, dx).toDouble()).toFloat()
    val far = size.width + 2 * reach
    path.rewind()
    path.moveTo(-far, 0f)
    path.lineTo(x - dx, 0f)
    path.arcTo(Rect(Offset(x - dx, shoulder), shoulder), -90f, 90f + turn, false)
    path.arcTo(Rect(Offset(x, cy), r), 180f + turn, -180f - 2 * turn, false)
    path.arcTo(Rect(Offset(x + dx, shoulder), shoulder), 180f - turn, 90f + turn, false)
    path.lineTo(size.width + far, 0f)
    path.lineTo(size.width + far, size.height + far)
    path.lineTo(-far, size.height + far)
    path.close()
}

/** Icône à traits (24 × 24) que l'on peut tracer progressivement, un contour après l'autre en parallèle. */
private class Glyph(icon: ImageVector) {
    private val strokeWidth: Float
    private val contours: List<Pair<Path, PathMeasure>>
    private val partial = Path()

    init {
        val vector = icon.root.first { it is VectorPath } as VectorPath
        strokeWidth = vector.strokeLineWidth
        val parts = mutableListOf<MutableList<PathNode>>()
        vector.pathData.forEach { n ->
            if (n is PathNode.MoveTo || parts.isEmpty()) parts += mutableListOf<PathNode>()
            parts.last() += n
        }
        contours = parts.map { nodes ->
            val p = nodes.toPath()
            p to PathMeasure().apply { setPath(p, false) }
        }
    }

    fun draw(scope: DrawScope, center: Offset, size: Float, color: Color, progress: Float) = with(scope) {
        if (progress <= 0f) return@with
        val style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        translate(center.x - size / 2, center.y - size / 2) {
            scale(size / 24f, pivot = Offset.Zero) {
                contours.forEach { (path, measure) ->
                    if (progress >= 1f) drawPath(path, color, style = style) else {
                        partial.rewind()
                        measure.getSegment(0f, measure.length * progress, partial, true)
                        drawPath(partial, color, style = style)
                    }
                }
            }
        }
    }
}
