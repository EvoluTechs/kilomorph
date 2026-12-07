package com.evolutechs.kilomorph.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import com.evolutechs.kilomorph.ui.theme.Km
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private val CONFETTI = listOf(
    Km.Lime, Km.Orange, Km.Blue, Color.White, Color(0xFFFF6FA8), Color(0xFFFFD447), Km.Lime,
)

private class Bit(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var rot: Float, val vrot: Float, var flip: Float, val vflip: Float,
    val w: Float, val h: Float, val color: Color, val round: Boolean, var age: Float = 0f,
)

/** Confettis : rafales physiques (gravité, freinage de l'air, papillonnement). */
class ConfettiState {
    private val rnd = Random(7)
    private val bits = ArrayList<Bit>()
    private val pending = ArrayList<FloatArray>()
    internal var frame by mutableLongStateOf(0L)
    internal var size = Size.Zero

    /**
     * Rafale depuis ([fx], [fy]) en fractions de l'écran, vers l'angle [angleDeg]
     * (0 = droite, -90 = haut), avec un éventail de [spreadDeg] degrés.
     */
    fun burst(fx: Float, fy: Float, count: Int = 90, angleDeg: Float = -90f, spreadDeg: Float = 70f, power: Float = 1f) {
        pending += floatArrayOf(fx, fy, count.toFloat(), angleDeg, spreadDeg, power)
    }

    internal fun step(dt: Float): Boolean {
        val w = size.width
        val h = size.height
        if (w <= 0f) return false
        for (b in pending) {
            val n = b[2].toInt()
            repeat(n) {
                val a = ((b[3] + (rnd.nextFloat() - 0.5f) * b[4]) * PI / 180.0).toFloat()
                val sp = h * (0.9f + rnd.nextFloat() * 0.9f) * b[5]
                val s = w * (0.012f + rnd.nextFloat() * 0.012f)
                bits += Bit(
                    b[0] * w, b[1] * h, cos(a) * sp, sin(a) * sp,
                    rnd.nextFloat() * 360f, (rnd.nextFloat() - 0.5f) * 720f,
                    rnd.nextFloat() * 6.28f, 6f + rnd.nextFloat() * 10f,
                    s, s * (0.45f + rnd.nextFloat() * 0.5f), CONFETTI[rnd.nextInt(CONFETTI.size)], rnd.nextInt(5) == 0,
                )
            }
        }
        pending.clear()
        if (bits.isEmpty()) return false
        val g = h * 1.25f
        val drag = exp(-dt * 2.2f)
        val it = bits.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.age += dt
            b.vy += g * dt
            b.vx *= drag; b.vy *= drag
            b.vx += sin(b.flip) * w * 0.25f * dt
            b.x += b.vx * dt; b.y += b.vy * dt
            b.rot += b.vrot * dt; b.flip += b.vflip * dt
            if (b.y > h + 40f || b.age > 6f) it.remove()
        }
        return true
    }

    internal fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope) = with(scope) {
        for (b in bits) {
            val fade = (1f - (b.age - 4.5f) / 1.5f).coerceIn(0f, 1f)
            val c = Offset(b.x, b.y)
            if (b.round) {
                drawCircle(b.color.copy(alpha = fade), b.w * 0.4f, c)
            } else {
                rotate(b.rot, c) {
                    scale(cos(b.flip).let { if (abs(it) < 0.08f) 0.08f else it }, 1f, c) {
                        drawRect(b.color.copy(alpha = fade), Offset(b.x - b.w / 2f, b.y - b.h / 2f), Size(b.w, b.h))
                    }
                }
            }
        }
    }
}

@Composable
fun rememberConfetti(key: Any? = null) = remember(key) { ConfettiState() }

/** Calque de confettis, à poser par-dessus l'écran (ne capte pas les touchers). */
@Composable
fun ConfettiLayer(state: ConfettiState, modifier: Modifier = Modifier) {
    LaunchedEffect(state) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                last = now
                val alive = state.step(dt)
                if (alive) state.frame = now else if (state.frame != 0L) state.frame = 0L
            }
        }
    }
    Canvas(modifier.fillMaxSize().onSizeChanged { state.size = Size(it.width.toFloat(), it.height.toFloat()) }) {
        if (state.frame != 0L) state.draw(this)
    }
}

/** Retour haptique : fort pour une récompense, léger pour une ligne qui apparaît. */
fun View.buzz(strong: Boolean) {
    val type = when {
        strong && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        strong -> HapticFeedbackConstants.LONG_PRESS
        else -> HapticFeedbackConstants.CLOCK_TICK
    }
    performHapticFeedback(type)
}
