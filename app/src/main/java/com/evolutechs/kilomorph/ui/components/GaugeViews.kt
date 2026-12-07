package com.evolutechs.kilomorph.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.GaugeKind
import com.evolutechs.kilomorph.data.Gauges
import com.evolutechs.kilomorph.data.RunMetrics
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.ui.theme.Km

val GaugeKind.color: Color
    get() = when (this) {
        GaugeKind.DISTANCE -> Km.Lime
        GaugeKind.DENIVELE -> Km.Orange
        GaugeKind.ALLURE -> Km.Blue
    }

/** Valeur d'une course pour cette jauge : « 10,2 km », « D+ 120 m », « 5:30 /km ». */
fun GaugeKind.display(r: RunMetrics): String = when (this) {
    GaugeKind.DISTANCE -> Fmt.km(r.km)
    GaugeKind.DENIVELE -> "D+ ${r.elevation} m"
    GaugeKind.ALLURE -> Fmt.pace(r.paceSec)
}

/** Libellé court, pour les jauges verticales de l'accueil. */
val GaugeKind.short: String
    get() = when (this) {
        GaugeKind.DISTANCE -> "Km"
        GaugeKind.DENIVELE -> "D+"
        GaugeKind.ALLURE -> "Allure"
    }

/**
 * Les trois jauges en colonnes verticales (accueil, à droite du compagnon) : pourcentage en
 * haut, barre qui se remplit par le bas, libellé court en dessous.
 */
@Composable
fun VerticalGauges(gauges: Gauges, height: Dp, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        GaugeKind.entries.forEach { k ->
            val value = gauges[k]
            val shown by animateFloatAsState(value / 100f, tween(1100, easing = FastOutSlowInEasing), label = k.name)
            Column(
                Modifier.widthIn(min = 30.dp).semantics(mergeDescendants = true) { contentDescription = "${k.label} : $value %" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "${(shown * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall.copy(color = k.color, fontWeight = FontWeight.Bold),
                )
                Box(
                    Modifier.width(10.dp).height(height).clip(RoundedCornerShape(5.dp)).background(Km.Line2),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(shown.coerceIn(0f, 1f)).clip(RoundedCornerShape(5.dp)).background(k.color))
                }
                Text(k.short, style = MaterialTheme.typography.labelSmall.copy(color = Km.Text, fontSize = 10.sp), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Humeur de fond du compagnon selon sa forme moyenne. */
fun moodFor(g: Gauges): Expression = when {
    g.average >= 85 -> Expression.JOIE
    g.average < 45 -> Expression.FATIGUE
    else -> Expression.NEUTRE
}

/**
 * Une jauge : nom, pourcentage, barre colorée et, si connue, la comparaison avec la course
 * d'avant (flèche vers le haut si la course fait mieux).
 */
@Composable
fun GaugeRow(
    kind: GaugeKind,
    value: Int,
    modifier: Modifier = Modifier,
    delta: Int? = null,
    detail: String? = null,
) {
    val shown by animateFloatAsState(value / 100f, tween(1100, easing = FastOutSlowInEasing), label = kind.name)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(kind.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (delta != null) DeltaChip(delta)
            Text(
                "${(shown * 100).toInt()} %",
                style = MaterialTheme.typography.titleSmall.copy(color = kind.color, fontWeight = FontWeight.Bold),
            )
        }
        ProgressBar(
            shown,
            "${kind.label} : $value %", height = 10.dp, track = Km.Line2, color = kind.color,
        )
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DeltaChip(delta: Int) {
    val (txt, col) = when {
        delta > 0 -> "▲ +$delta" to Km.Lime
        delta < 0 -> "▼ $delta" to Km.Orange
        else -> "= 0" to Km.Muted
    }
    Text(
        txt,
        style = MaterialTheme.typography.labelMedium.copy(color = col, fontWeight = FontWeight.Bold),
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Km.Card2).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Les trois jauges, avec la dernière course comparée à la précédente quand il y en a deux. */
@Composable
fun GaugesPanel(gauges: Gauges, last: RunMetrics?, previous: RunMetrics?, delta: Gauges?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GaugeKind.entries.forEach { k ->
            val detail = when {
                last != null && previous != null -> "${k.display(last)}, contre ${k.display(previous)} la fois d’avant"
                last != null -> "${k.display(last)} · 1re course : jauge pleine"
                else -> k.what
            }
            GaugeRow(k, gauges[k], delta = delta?.get(k), detail = detail)
        }
    }
}
