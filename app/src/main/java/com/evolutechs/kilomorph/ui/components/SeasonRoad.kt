package com.evolutechs.kilomorph.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Challenge
import com.evolutechs.kilomorph.ui.theme.Km

private val FreeColor = Km.Lime
private val PassColor = Km.Orange

private val RoadWidth = 22.dp
private val MedalSize = 72.dp
/** Repère du coureur, posé sur la route. */
private val MarkerSize = 32.dp
/** Bande du départ, au-dessus de la route, et de l'arrivée, en dessous. */
private val EndBand = 62.dp

/** Espace entre un nombre et son unité (« 20 h », « 1 h 30 ») : jamais coupé en fin de ligne. */
private val UNIT_GAP = Regex("""(?<=\d) (?=(h|km|m|D\+)\b)|(?<=\d h) (?=\d)""")

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "Distance" -> Icons.Pin
    "Régularité" -> Icons.Calendar
    "Dénivelé" -> Icons.Mountain
    "Durée" -> Icons.Clock
    "Endurance" -> Icons.Pulse
    "Horaire" -> Icons.Sun
    "Allure" -> Icons.Bolt
    else -> Icons.Target
}

/**
 * Défis de saison le long d'une route sinueuse, du départ à l'arrivée. Un virage par défi : les
 * gratuits ont leur texte à gauche, ceux du Passe à droite. Chaque médaille porte l'anneau de
 * progression du défi.
 *
 * La route se remplit depuis le départ, avec le coureur au bout de la partie remplie : c'est
 * l'avancement moyen des défis accessibles (les gratuits, plus ceux du Passe s'il est actif), pour
 * que l'arrivée soit atteignable sans abonnement. Les défis les plus avancés viennent en premier :
 * le coureur a donc toujours dépassé les défis accessibles déjà réussis.
 */
@Composable
fun SeasonRoad(free: List<Challenge>, pass: List<Challenge>, hasPass: Boolean, onClaim: (Challenge) -> Unit, onPass: () -> Unit) {
    // Un défi gratuit, un du Passe, etc. (les deux listes ont la même longueur).
    val steps = free.sortedByDescending { it.pct }.zip(pass.sortedByDescending { it.pct }).flatMap { listOf(it.first, it.second) }
    val open = steps.filter { !it.pass || hasPass }
    val percent = if (open.isEmpty()) 0 else open.sumOf { it.pct } / open.size
    // Remplissage animé à l'ouverture de l'onglet, puis à chaque nouvelle sortie.
    val filled = remember { Animatable(0f) }
    LaunchedEffect(percent) { filled.animateTo(percent / 100f, tween(1_600, easing = FastOutSlowInEasing)) }
    val runner = rememberVectorPainter(Icons.Runner)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Km.Card)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SideTitle("Gratuit", "Pour tous", FreeColor, false, Modifier.weight(1f))
            SideTitle("Passe de saison", if (hasPass) "Actif" else "Réservé aux abonnés", PassColor, true, Modifier.weight(1f))
        }
        val won = open.count { it.done }
        Text(
            "Route parcourue : $percent % · $won défi${if (won > 1) "s" else ""} réussi${if (won > 1) "s" else ""} sur ${open.size}",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        // Les virages grandissent avec la taille de texte choisie sur le téléphone.
        val bend = 132.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
        val radius = bend / 2
        BoxWithConstraints(Modifier.fillMaxWidth().height(EndBand * 2 + bend * steps.size)) {
            val margin = radius + RoadWidth / 2 + 8.dp
            val right = maxWidth - margin
            Canvas(Modifier.fillMaxSize()) {
                val r = radius.toPx()
                val xl = margin.toPx()
                val xr = right.toPx()
                var y = EndBand.toPx()
                val road = Path().apply {
                    moveTo(-20f, y)
                    steps.forEachIndexed { i, _ ->
                        val toRight = i % 2 == 0
                        val cx = if (toRight) xr else xl
                        lineTo(cx, y)
                        arcTo(Rect(cx - r, y, cx + r, y + 2 * r), -90f, if (toRight) 180f else -180f, false)
                        y += 2 * r
                    }
                    lineTo(if (steps.size % 2 == 0) size.width + 20f else -20f, y)
                }
                drawPath(road, Km.Line2, style = Stroke((RoadWidth + 4.dp).toPx()))
                drawPath(road, Km.Nav, style = Stroke(RoadWidth.toPx()))
                val dashes = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 10.dp.toPx())))
                drawPath(road, Km.Text.copy(alpha = 0.75f), style = dashes)

                // Partie parcourue, puis le coureur à son bout, tourné dans le sens de la route.
                val measure = PathMeasure().apply { setPath(road, false) }
                val edge = 20f + 26.dp.toPx()
                val at = edge + (measure.length - 2 * edge) * filled.value
                val done = Path().also { measure.getSegment(0f, at, it, true) }
                drawPath(done, FreeColor, style = Stroke(RoadWidth.toPx()))
                drawPath(done, Km.Bg.copy(alpha = 0.7f), style = dashes)
                val here = measure.getPosition(at)
                val marker = MarkerSize.toPx() / 2
                drawCircle(FreeColor.copy(alpha = 0.25f), marker + 5.dp.toPx(), here)
                drawCircle(Km.Bg, marker, here)
                drawCircle(FreeColor, marker - 1.25.dp.toPx(), here, style = Stroke(2.5.dp.toPx()))
                val icon = marker * 1.3f
                scale(if (measure.getTangent(at).x < 0f) -1f else 1f, 1f, here) {
                    translate(here.x - icon / 2, here.y - icon / 2) {
                        with(runner) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(Km.Text)) }
                    }
                }
            }
            // Départ et arrivée, posés sur la route.
            Box(Modifier.height(EndBand - MarkerSize / 2).padding(start = 14.dp, bottom = 6.dp), contentAlignment = Alignment.BottomStart) {
                Text("DÉPART", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Row(
                Modifier.align(Alignment.BottomEnd).height(EndBand - MarkerSize / 2).padding(end = 14.dp, top = 6.dp),
                verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Flag, contentDescription = null, tint = Km.Lime, modifier = Modifier.size(24.dp))
                Text("ARRIVÉE", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            steps.forEachIndexed { i, c ->
                val top = EndBand + bend * i
                val isFree = i % 2 == 0
                val locked = c.pass && !hasPass
                val medalX = (if (isFree) right else margin) - MedalSize / 2
                val textX = if (isFree) 14.dp else medalX + MedalSize + 10.dp
                val textW = if (isFree) medalX - 10.dp - textX else maxWidth - 14.dp - textX
                Medal(c, if (c.pass) PassColor else FreeColor, locked, Modifier.offset(medalX, top + (bend - MedalSize) / 2))
                StepText(
                    c, locked, alignEnd = isFree,
                    modifier = Modifier.offset(textX, top + RoadWidth / 2).width(textW).height(bend - RoadWidth),
                    onClaim = { onClaim(c) }, onPass = onPass,
                )
            }
        }
    }
}

@Composable
private fun SideTitle(title: String, note: String, color: Color, alignEnd: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(color = color, fontWeight = FontWeight.Bold))
        Text(note, style = MaterialTheme.typography.bodySmall)
    }
}

/** Médaille d'un défi : icône du type, anneau de progression ; coche si récupéré, cadenas sans le Passe. */
@Composable
private fun Medal(c: Challenge, color: Color, locked: Boolean, modifier: Modifier) {
    Box(modifier.size(MedalSize).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val face = if (c.claimed) lerp(Km.Card, color, 0.28f) else color
        Canvas(Modifier.fillMaxSize()) {
            val ring = 5.dp.toPx()
            val inset = Offset(ring / 2, ring / 2)
            val arc = Size(size.width - ring, size.height - ring)
            drawArc(Km.Line2, 0f, 360f, false, inset, arc, style = Stroke(ring))
            drawArc(color, -90f, 360f * c.pct / 100f, false, inset, arc, style = Stroke(ring, cap = StrokeCap.Round))
            val r = size.width / 2 - ring - 3.dp.toPx()
            drawCircle(face, r)
            drawCircle(Km.Bg.copy(alpha = 0.55f), r - 3.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        }
        Icon(if (c.claimed) Icons.Check else kindIcon(c.kind), contentDescription = null, tint = if (c.claimed) color else Km.Bg, modifier = Modifier.size(28.dp))
        if (locked) {
            Box(Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(Km.Bg), contentAlignment = Alignment.Center) {
                Icon(Icons.Lock, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun StepText(c: Challenge, locked: Boolean, alignEnd: Boolean, modifier: Modifier, onClaim: () -> Unit, onPass: () -> Unit) {
    val align = if (alignEnd) TextAlign.End else TextAlign.Start
    val color = if (c.pass) PassColor else FreeColor
    Column(
        modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(c.title.replace(UNIT_GAP, "\u00A0"), style = MaterialTheme.typography.titleSmall, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
        // La date de fin est la même pour toute la saison : on garde l'avancement seul.
        Text(c.meta.substringBefore(" · "), style = MaterialTheme.typography.bodySmall, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            c.claimed -> Text("Récupéré ✓", style = MaterialTheme.typography.labelMedium.copy(color = color))
            locked -> StepButton("${c.reward} avec le Passe", color, filled = false, onClick = onPass)
            c.done -> StepButton("Récupérer ${c.reward}", color, filled = true, onClick = onClaim)
            else -> Text(c.reward, style = MaterialTheme.typography.labelMedium.copy(color = color))
        }
    }
}

@Composable
private fun StepButton(text: String, color: Color, filled: Boolean, onClick: () -> Unit) {
    // Zone de toucher de 44 dp, pastille plus fine.
    Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(color = if (filled) Km.Bg else color, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (filled) color else color.copy(alpha = 0.14f))
                .padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}
