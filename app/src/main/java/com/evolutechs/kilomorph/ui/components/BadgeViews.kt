package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evolutechs.kilomorph.data.Badge
import com.evolutechs.kilomorph.data.Badges
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.RunStats
import com.evolutechs.kilomorph.ui.theme.Grotesk
import com.evolutechs.kilomorph.ui.theme.Km

/** Médaille d'un badge : couleur du rang si obtenu, grisée avec un cadenas sinon. */
@Composable
fun BadgeMedal(badge: Badge, unlocked: Boolean, size: Dp = 64.dp) {
    val tier = badge.tier
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            // Rubans sous la médaille.
            val ribbon = if (unlocked) Km.Lime else Km.Line2
            listOf(-1f, 1f).forEach { s ->
                val p = Path().apply {
                    moveTo(c.x + s * r * 0.15f, c.y + r * 0.4f)
                    lineTo(c.x + s * r * 0.62f, c.y + r * 1.0f)
                    lineTo(c.x + s * r * 0.38f, c.y + r * 0.92f)
                    lineTo(c.x + s * r * 0.28f, c.y + r * 1.0f)
                    lineTo(c.x - s * r * 0.05f, c.y + r * 0.45f)
                    close()
                }
                drawPath(p, ribbon.copy(alpha = if (unlocked) 0.9f else 0.6f))
            }
            if (unlocked) {
                drawCircle(Brush.linearGradient(listOf(tier.light, tier.dark), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), r * 0.86f, c)
                drawCircle(tier.light.copy(alpha = 0.75f), r * 0.68f, c, style = Stroke(width = r * 0.06f))
            } else {
                drawCircle(Km.Card2, r * 0.86f, c)
                drawCircle(Km.Line2, r * 0.86f, c, style = Stroke(width = r * 0.06f))
            }
        }
        if (unlocked) {
            Text(
                badge.symbol,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = Grotesk, fontWeight = FontWeight.Bold, color = tier.dark,
                    fontSize = (size.value * if (badge.symbol.length > 3) 0.2f else 0.3f).sp,
                ),
                modifier = Modifier.semantics { contentDescription = "Badge obtenu" },
            )
        } else {
            Icon(Icons.Lock, contentDescription = "Badge à débloquer", tint = Km.Muted, modifier = Modifier.size(size * 0.32f))
        }
    }
}

private fun progressLabel(badge: Badge, s: RunStats): String {
    val (cur, target) = badge.progress(s)
    val c = minOf(cur, target)
    return when (badge.unit) {
        "km" -> "${Fmt.kmShort(c)} / ${Fmt.kmShort(target)} km"
        "" -> "${c.toInt()} / ${target.toInt()}"
        else -> "${c.toInt()} / ${target.toInt()} ${badge.unit}"
    }
}

/** Grille de tous les badges, avec la jauge des badges à débloquer. */
@Composable
fun BadgesGrid(stats: RunStats) {
    val got = Badges.unlocked(stats).size
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Badges", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("$got sur ${Badges.all.size}", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
        }
        Badges.all.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { b ->
                    val ok = b.unlocked(stats)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        BadgeMedal(b, ok)
                        Text(
                            b.title,
                            style = MaterialTheme.typography.labelMedium.copy(color = if (ok) Km.Text else Km.Muted),
                            textAlign = TextAlign.Center,
                            minLines = 2,
                            maxLines = 2,
                        )
                        if (ok) {
                            Text(b.rule, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 13.sp), textAlign = TextAlign.Center, maxLines = 3)
                        } else {
                            ProgressBar(b.fraction(stats), "${b.title} : ${progressLabel(b, stats)}", Modifier.width(64.dp), height = 5.dp, track = Km.Line2)
                            Text(progressLabel(b, stats), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), textAlign = TextAlign.Center)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Résumé pour l'accueil : derniers badges obtenus et le prochain à viser. */
@Composable
fun BadgesSummary(stats: RunStats, onOpen: () -> Unit, modifier: Modifier = Modifier, color: Color = Km.Card) {
    val got = Badges.unlocked(stats)
    val next = Badges.all.filterNot { it.unlocked(stats) }.maxByOrNull { it.fraction(stats) }
    KmCard(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onOpen), color = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Badges · ${got.size} sur ${Badges.all.size}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("Voir", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            got.takeLast(4).forEach { BadgeMedal(it, true, 44.dp) }
            if (next != null) {
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("Prochain : ${next.title}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    Text(progressLabel(next, stats), style = MaterialTheme.typography.bodySmall)
                    ProgressBar(next.fraction(stats), "Prochain badge : ${progressLabel(next, stats)}", Modifier.fillMaxWidth(), height = 5.dp, track = Km.Line2)
                }
            }
        }
    }
}
