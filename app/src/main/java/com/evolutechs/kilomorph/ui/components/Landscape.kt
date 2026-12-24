package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.tan

/** Moments de la journée : ciel haut, ciel milieu, horizon, soleil. */
enum class Moment(val sky: List<Color>) {
    AUBE(listOf(Color(0xFF1D3352), Color(0xFF7E89A8), Color(0xFFF3B27A), Color(0xFFFFE0B0))),
    JOUR(listOf(Color(0xFF3E86C4), Color(0xFF8EC6E6), Color(0xFFD9EEF5), Color(0xFFFFF6D8))),
    SOIR(listOf(Color(0xFF1A1D3A), Color(0xFF5B3F6E), Color(0xFFE47D5A), Color(0xFFFFC48A))),
}

/** Lit un chemin SVG composé uniquement de M, L et Z (coordonnées absolues). */
private fun svgPath(d: String): Path {
    val p = Path()
    val tokens = Regex("[MLZ]|-?[0-9.]+").findAll(d).map { it.value }.toList()
    var i = 0
    var cmd = 'M'
    while (i < tokens.size) {
        val t = tokens[i]
        when (t) {
            "M", "L" -> { cmd = t[0]; i++ }
            "Z" -> { p.close(); i++ }
            else -> {
                val x = t.toFloat(); val y = tokens[i + 1].toFloat()
                if (cmd == 'M') { p.moveTo(x, y); cmd = 'L' } else p.lineTo(x, y)
                i += 2
            }
        }
    }
    return p
}

private val farMountains = svgPath("M-20 236 L-20 105 L21 135 L60 99 L108 149 L160 114 L210 148 L249 103 L311 147 L355 97 L420 137 L469 87 L507 131 L553 111 L593 143 L655 110 L709 136 L757 99 L760 236 Z")
private val snow = svgPath("M-20 105 L-31 118 L-24 115 L-19 121 L-14 115 L-9 118 Z M60 99 L49 112 L56 109 L61 115 L66 109 L71 112 Z M249 103 L238 116 L245 113 L250 119 L255 113 L260 116 Z M355 97 L344 110 L351 107 L356 113 L361 107 L366 110 Z M469 87 L458 100 L465 97 L470 103 L475 97 L480 100 Z M553 111 L542 124 L549 121 L554 127 L559 121 L564 124 Z M655 110 L644 123 L651 120 L656 126 L661 120 L666 123 Z M757 99 L746 112 L753 109 L758 115 L763 109 L768 112 Z")
private val nearMountains = svgPath("M-20 238 L-20 175 L29 194 L87 168 L150 199 L203 155 L270 203 L333 162 L406 193 L458 151 L505 200 L574 172 L634 207 L700 156 L760 238 Z")
private val trees = svgPath("M-21 227 L-11 203 L-1 227 ZM2 224 L13 199 L24 224 ZM12 228 L25 198 L37 228 ZM23 224 L34 199 L45 224 ZM37 224 L44 207 L52 224 ZM48 226 L57 206 L65 226 ZM60 227 L70 204 L79 227 ZM87 226 L96 204 L105 226 ZM109 225 L117 206 L125 225 ZM119 224 L127 204 L136 224 ZM127 229 L137 205 L147 229 ZM139 227 L149 203 L160 227 ZM173 225 L182 203 L191 225 ZM186 225 L193 208 L200 225 ZM194 224 L201 207 L208 224 ZM200 224 L209 203 L218 224 ZM215 225 L222 207 L230 225 ZM224 228 L232 211 L239 228 ZM236 224 L246 202 L255 224 ZM245 228 L254 208 L262 228 ZM249 227 L262 197 L274 227 ZM263 227 L270 210 L277 227 ZM287 225 L295 204 L304 225 ZM297 226 L308 199 L319 226 ZM345 226 L355 203 L365 226 ZM354 225 L362 205 L371 225 ZM400 225 L408 206 L416 225 ZM404 228 L416 200 L428 228 ZM415 224 L427 197 L438 224 ZM450 226 L461 199 L472 226 ZM471 228 L483 198 L496 228 ZM484 229 L492 210 L499 229 ZM493 229 L504 201 L516 229 ZM506 225 L516 201 L526 225 ZM522 226 L534 197 L547 226 ZM548 225 L556 205 L564 225 ZM558 225 L567 203 L576 225 ZM571 227 L580 205 L590 227 ZM582 227 L594 198 L606 227 ZM598 226 L605 210 L611 226 ZM601 225 L613 198 L624 225 ZM613 226 L623 202 L633 226 ZM622 225 L634 198 L645 225 ZM636 228 L645 208 L653 228 ZM644 229 L655 202 L666 229 ZM656 227 L665 203 L675 227 ZM667 226 L677 203 L687 226 ZM679 229 L691 200 L703 229 ZM687 228 L700 199 L712 228 ZM698 224 L708 202 L717 224 ZM706 228 L716 203 L727 228 ZM719 227 L730 201 L740 227 ZM739 226 L751 197 L764 226 Z")

private data class Fly(val x: Float, val y: Float, val dur: Float, val delay: Float)

private val flies = listOf(
    Fly(40f, 250f, 7f, 0f), Fly(120f, 236f, 9f, 3f), Fly(200f, 262f, 8f, 5f), Fly(330f, 244f, 10f, 2f),
    Fly(80f, 280f, 6.5f, 4f), Fly(260f, 290f, 9.5f, 6f), Fly(360f, 270f, 7.5f, 1f),
)

private fun phase(t: Float, dur: Float, delay: Float): Float {
    val v = (t + delay) / dur
    return v - floor(v)
}

/** 0..1..0 en douceur, comme les animations « ease-in-out » alternées. */
internal fun wave(t: Float, dur: Float, delay: Float = 0f): Float =
    (1f - cos(phase(t, dur, delay) * 2f * PI.toFloat())) / 2f

/**
 * Fond nature animé lac et montagne (pré-visuel « Paysage »).
 * [page] : position du carrousel (0..4), qui décale les plans en parallaxe
 * et fait glisser le ciel d'un moment de la journée à l'autre.
 */
@Composable
fun Landscape(page: () -> Float, moments: List<Moment>, modifier: Modifier = Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier) {
        val p = page()
        val i0 = floor(p).toInt().coerceIn(0, moments.size - 1)
        val i1 = (i0 + 1).coerceAtMost(moments.size - 1)
        val f = (p - floor(p)).coerceIn(0f, 1f)
        val sky = moments[i0].sky.zip(moments[i1].sky) { a, b -> lerp(a, b, f) }
        drawScene(time, p, sky)
    }
}

private fun DrawScope.drawScene(t: Float, p: Float, sky: List<Color>) {
    // Équivalent de preserveAspectRatio="xMidYMin slice" sur un viewBox 390 × 320.
    val s = max(size.width / 390f, size.height / 320f)
    val dx = (size.width - 390f * s) / 2f
    val sun = sky[3]
    val l0 = -p * 6f; val l1 = -p * 16f; val l2 = -p * 34f; val l3 = -p * 62f

    drawRect(Color(0xFF0E1B22))
    withTransform({ translate(dx, 0f); scale(s, s, Offset.Zero) }) {
        drawRect(Brush.verticalGradient(0f to sky[0], 0.62f to sky[1], 1f to sky[2], startY = 0f, endY = 240f), size = Size(390f, 240f))

        translate(l0, 0f) {
            val pulse = wave(t, 6f)
            drawCircle(
                Brush.radialGradient(listOf(sun.copy(alpha = 0.75f), sun.copy(alpha = 0f)), center = Offset(292f, 150f), radius = 60f * (1f + 0.12f * pulse)),
                radius = 60f * (1f + 0.12f * pulse), center = Offset(292f, 150f), alpha = 0.55f + 0.35f * pulse,
            )
            drawCircle(sun.copy(alpha = 0.95f), radius = 22f, center = Offset(292f, 150f))
        }

        // Nuages qui dérivent.
        cloud(t, 70f, 20f, listOf(Triple(40f, 60f, 34f to 9f), Triple(58f, 54f, 20f to 9f)), 0.55f)
        cloud(t, 95f, 60f, listOf(Triple(20f, 96f, 44f to 8f), Triple(44f, 90f, 22f to 8f)), 0.35f)
        cloud(t, 120f, 5f, listOf(Triple(0f, 34f, 28f to 6f)), 0.4f)

        // Deux oiseaux qui traversent en battant des ailes.
        val fp = phase(t, 26f, 4f)
        val bx = if (fp < 0.5f) -40f + 240f * (fp / 0.5f) else 200f + 240f * ((fp - 0.5f) / 0.5f)
        val by = if (fp < 0.5f) -14f * (fp / 0.5f) else -14f + 18f * ((fp - 0.5f) / 0.5f)
        bird(60f + bx, 110f + by, 1f - 1.6f * wave(t, 0.6f), 1.6f)
        bird(82f + bx, 118f + by, 1f - 1.6f * wave(t, 0.55f, 0.2f), 1.4f)

        translate(l1, 0f) {
            drawPath(farMountains, Color(0xFF5A7894))
            drawPath(snow, Color(0xFFEEF4F7))
        }
        val mist = wave(t, 14f)
        drawRect(Color.White.copy(alpha = 0.10f + 0.12f * mist), topLeft = Offset(-40f + (-30f + 60f * mist), 180f), size = Size(470f, 40f))

        translate(l2, 0f) { drawPath(nearMountains, Color(0xFF33536A)) }

        translate(l3, 0f) {
            val c = drawContext.canvas
            c.save()
            c.translate(0f, 226f)
            c.skew(tan((1.6f * wave(t, 7f)) * PI.toFloat() / 180f), 0f)
            c.translate(0f, -226f)
            drawPath(trees, Color(0xFF1E3B34))
            c.restore()
        }

        drawRect(Brush.verticalGradient(listOf(Color(0xFF3B6F86), Color(0xFF0E1B22)), startY = 226f, endY = 320f), topLeft = Offset(0f, 226f), size = Size(390f, 94f))

        // Reflet des montagnes dans le lac.
        translate(l2, 0f) {
            withTransform({ translate(0f, 452f); scale(1f, -1f, Offset.Zero) }) {
                drawPath(nearMountains, Color(0xFF5A7894), alpha = 0.18f)
            }
        }

        translate(l0, 0f) {
            shimmer(266f, 318f, 238f, sun, 2f, wave(t, 3.2f))
            shimmer(274f, 310f, 246f, sun, 2f, wave(t, 2.6f, 1f))
            shimmer(282f, 302f, 254f, sun, 2f, wave(t, 3.8f, 2f))
        }
        val water = Color(0xFFC9E4EE)
        shimmer(30f, 84f, 264f, water, 1.4f, wave(t, 4.5f))
        shimmer(140f, 206f, 276f, water, 1.4f, wave(t, 5.2f, 2f))
        shimmer(60f, 104f, 290f, water, 1.4f, wave(t, 3.9f, 3f))

        // Lucioles qui montent.
        flies.forEach { fl ->
            val ph = phase(t, fl.dur, fl.delay)
            val a = if (ph < 0.2f) ph / 0.2f * 0.9f else 0.9f * (1f - (ph - 0.2f) / 0.8f)
            drawCircle(Color(0xFFF6F0A8), radius = 1.6f, center = Offset(fl.x, fl.y - 60f * ph), alpha = a.coerceIn(0f, 1f))
        }
    }
    // Fondu vers le fond de l'app en bas du paysage.
    val fade = 70f * density
    drawRect(
        Brush.verticalGradient(listOf(Color(0x000E1B22), Color(0xFF0E1B22)), startY = size.height - fade, endY = size.height),
        topLeft = Offset(0f, size.height - fade), size = Size(size.width, fade),
    )
}

private fun DrawScope.cloud(t: Float, dur: Float, delay: Float, parts: List<Triple<Float, Float, Pair<Float, Float>>>, alpha: Float) {
    val x = -160f + 720f * phase(t, dur, delay)
    parts.forEach { (cx, cy, r) ->
        drawOval(Color.White.copy(alpha = alpha), topLeft = Offset(cx + x - r.first, cy - r.second), size = Size(r.first * 2, r.second * 2))
    }
}

internal fun DrawScope.bird(x: Float, y: Float, flap: Float, width: Float, color: Color = Color(0xFF1E2C3A)) {
    val path = Path().apply {
        moveTo(x, y)
        quadraticTo(x + 5f, y - 5f * flap, x + 10f, y)
        quadraticTo(x + 15f, y - 5f * flap, x + 20f, y)
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))
}

private fun DrawScope.shimmer(x1: Float, x2: Float, y: Float, color: Color, w: Float, k: Float) {
    val off = 8f * k
    drawLine(color.copy(alpha = 0.15f + 0.45f * k), Offset(x1 + off, y), Offset(x2 + off, y), strokeWidth = w, cap = StrokeCap.Round)
}
