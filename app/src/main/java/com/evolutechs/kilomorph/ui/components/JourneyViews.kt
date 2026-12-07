package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Biome
import com.evolutechs.kilomorph.data.JourneySpot
import com.evolutechs.kilomorph.ui.theme.Km
import kotlin.math.sin

/**
 * Les 10 biomes du Grand Voyage en 10 tronçons égaux (les biomes ont des longueurs très
 * différentes : des tronçons proportionnels rendraient les premiers invisibles).
 * Biomes traversés : pleins ; biome en cours : rempli selon l'avancée ; à venir : estompés.
 */
@Composable
fun JourneyBar(spot: JourneySpot, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    Row(
        modifier.fillMaxWidth().height(height).semantics {
            contentDescription = "Grand Voyage : ${spot.biome.label}, ${(spot.inBiome * 100).toInt()} % du biome"
        },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Biome.entries.forEach { b ->
            val fill = when {
                b.ordinal < spot.biome.ordinal -> 1f
                b == spot.biome -> spot.inBiome
                else -> 0f
            }
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(height / 2)).background(b.color.copy(alpha = 0.22f))) {
                if (fill > 0f) Box(Modifier.fillMaxWidth(fill.coerceAtLeast(0.08f)).fillMaxHeight().background(b.color))
            }
        }
    }
}

/** Petite vignette du biome : son ciel et des collines à sa couleur. */
@Composable
fun BiomeVignette(biome: Biome, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(biome.sky))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun hills(base: Float, amp: Float, freq: Float, phase: Float, color: Color) {
                val p = Path()
                p.moveTo(0f, h)
                var x = 0f
                while (x <= w) {
                    p.lineTo(x, h * base - amp * h * sin(x / w * freq + phase))
                    x += w / 24f
                }
                p.lineTo(w, h); p.close()
                drawPath(p, color)
            }
            val c = biome.color
            hills(0.55f, 0.16f, 5f, 1f, lerpColor(c, biome.sky.first(), 0.55f))
            hills(0.72f, 0.1f, 7f, 2.3f, lerpColor(c, Color.Black, 0.15f))
            hills(0.88f, 0.06f, 9f, 0.4f, lerpColor(c, Color.Black, 0.35f))
            if (biome == Biome.VOLCAN) drawCircle(Color(0xFFFF7A2E), w * 0.05f, Offset(w * 0.3f, h * 0.38f))
            if (dimmed) drawRect(Km.Bg.copy(alpha = 0.55f))
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f,
)
