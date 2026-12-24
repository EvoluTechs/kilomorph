package com.evolutechs.kilomorph.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Challenge
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

private val FreeColor = Km.Lime
private val ClubColor = Km.Orange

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
 * Défis de saison le long d'une route sinueuse, du départ à l'arrivée. Un virage par défi, ouvert à
 * tous, avec deux lots : le gratuit à gauche, celui du Club à droite. Chaque médaille porte l'anneau
 * de progression du défi.
 *
 * La route se remplit depuis le départ, avec le coureur au bout de la partie remplie : c'est
 * l'avancement moyen des défis. Les plus avancés viennent en premier : le coureur a donc toujours
 * dépassé les défis déjà réussis.
 *
 * [prize] : ce qui attend à l'arrivée, montré avant la route et à son bout.
 *
 * [scroll] : défilement de l'écran, qui accompagne le coureur pendant qu'il avance. Poser le doigt
 * rend la main aussitôt. [follows] : faux quand le haut de l'écran a quelque chose à montrer.
 */
@Composable
fun SeasonRoad(road: List<Challenge>, hasClub: Boolean, scroll: ScrollState, onClaim: (Challenge) -> Unit, onClaimClub: (Challenge) -> Unit, onClub: () -> Unit, follows: Boolean = true, prize: @Composable () -> Unit) {
    val steps = road.sortedByDescending { it.pct }
    val percent = if (steps.isEmpty()) 0 else steps.sumOf { it.pct } / steps.size
    val filled = remember { Animatable(0f) }
    val runner = rememberVectorPainter(Icons.Runner)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Km.Card)) {
        Box(Modifier.padding(start = 10.dp, top = 10.dp, end = 10.dp)) { prize() }
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SideTitle("Lot gratuit", "Pour tous", FreeColor, false, Modifier.weight(1f))
            SideTitle("Lot du Club", if (hasClub) "Club actif" else "En plus, avec le Club", ClubColor, true, Modifier.weight(1f))
        }
        val won = steps.count { it.done }
        Text(
            "Route parcourue : $percent % · $won défi${if (won > 1) "s" else ""} réussi${if (won > 1) "s" else ""} sur ${steps.size}",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        // Les virages grandissent avec la taille de texte choisie sur le téléphone.
        val bend = 132.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
        val radius = bend / 2
        BoxWithConstraints(Modifier.fillMaxWidth().height(EndBand * 2 + bend * steps.size)) {
            val margin = radius + RoadWidth / 2 + 8.dp
            val right = maxWidth - margin
            val density = LocalDensity.current
            val route = remember(maxWidth, bend, steps.size, density) {
                with(density) { Route(maxWidth.toPx(), margin.toPx(), right.toPx(), EndBand.toPx(), radius.toPx(), 20f + 26.dp.toPx(), steps.size) }
            }
            val latest by rememberUpdatedState(route)
            val area = remember { arrayOfNulls<LayoutCoordinates>(1) }
            // Remplissage animé à l'ouverture de l'onglet, puis à chaque nouvelle sortie : plus il y a
            // de route à faire, plus il dure, pour que le défilement reste agréable à suivre.
            LaunchedEffect(percent) {
                val goal = percent / 100f
                if (filled.value == goal) return@LaunchedEffect
                if (follows) launch { follow(scroll, filled) { area[0]?.let { it to latest.position(filled.value) } } }
                filled.animateTo(goal, tween(1_800 + (4_200 * abs(goal - filled.value)).toInt(), easing = FastOutSlowInEasing))
            }
            Canvas(Modifier.fillMaxSize().onPlaced { area[0] = it }) {
                val road = route.path
                drawPath(road, Km.Line2, style = Stroke((RoadWidth + 4.dp).toPx()))
                drawPath(road, Km.Nav, style = Stroke(RoadWidth.toPx()))
                val dashes = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 10.dp.toPx())))
                drawPath(road, Km.Text.copy(alpha = 0.75f), style = dashes)

                // Partie parcourue, puis le coureur à son bout, tourné dans le sens de la route.
                val measure = route.measure
                val at = route.distance(filled.value)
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
                val left = i % 2 == 0
                val medalX = (if (left) right else margin) - MedalSize / 2
                val textX = if (left) 14.dp else medalX + MedalSize + 10.dp
                val textW = if (left) medalX - 10.dp - textX else maxWidth - 14.dp - textX
                Medal(c, Modifier.offset(medalX, top + (bend - MedalSize) / 2))
                StepText(
                    c, hasClub, alignEnd = left,
                    modifier = Modifier.offset(textX, top + RoadWidth / 2).width(textW).height(bend - RoadWidth),
                    onClaim = { onClaim(c) }, onClub = { if (hasClub) onClaimClub(c) else onClub() },
                )
            }
        }
        Box(Modifier.padding(10.dp)) { prize() }
    }
}

/** Tracé de la route, en pixels : un demi-tour par défi, d'un bord de la carte à l'autre. */
private class Route(width: Float, left: Float, right: Float, top: Float, r: Float, private val edge: Float, bends: Int) {
    val path = Path().apply {
        var y = top
        moveTo(-20f, y)
        repeat(bends) { i ->
            val toRight = i % 2 == 0
            val cx = if (toRight) right else left
            lineTo(cx, y)
            arcTo(Rect(cx - r, y, cx + r, y + 2 * r), -90f, if (toRight) 180f else -180f, false)
            y += 2 * r
        }
        lineTo(if (bends % 2 == 0) width + 20f else -20f, y)
    }
    val measure = PathMeasure().apply { setPath(path, false) }

    fun distance(done: Float) = edge + (measure.length - 2 * edge) * done
    fun position(done: Float) = measure.getPosition(distance(done))
}

/**
 * Fait défiler l'écran pour garder le coureur un peu au-dessus du milieu tant qu'il avance, avec un
 * léger retard qui lisse les virages. S'arrête une fois posé, ou dès que l'utilisateur fait défiler.
 */
private suspend fun follow(scroll: ScrollState, filled: Animatable<Float, *>, runner: () -> Pair<LayoutCoordinates, Offset>?) = scroll.scroll {
    var last = withFrameNanos { it }
    var still = 0
    while (still < 3) {
        val now = withFrameNanos { it }
        val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
        last = now
        val (area, at) = runner()?.takeIf { it.first.isAttached } ?: continue
        val height = area.findRootCoordinates().size.height
        val gap = area.localToRoot(at).y - height * 0.45f
        // Le retard reste borné : le coureur ne sort jamais de l'écran, même au plus vite.
        val moved = scrollBy(maxOf(gap * (1f - exp(-7f * dt)), gap - height * 0.15f))
        // Arrivé, ou bloqué en haut ou en bas de l'écran.
        still = if (!filled.isRunning && (abs(gap) < 2f || abs(moved) < 0.1f)) still + 1 else 0
    }
}

@Composable
private fun SideTitle(title: String, note: String, color: Color, alignEnd: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(color = color, fontWeight = FontWeight.Bold))
        Text(note, style = MaterialTheme.typography.bodySmall)
    }
}

/** Médaille d'un défi : icône du type, anneau de progression ; coche si le lot gratuit est récupéré. */
@Composable
private fun Medal(c: Challenge, modifier: Modifier) {
    val color = FreeColor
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
    }
}

@Composable
private fun StepText(c: Challenge, hasClub: Boolean, alignEnd: Boolean, modifier: Modifier, onClaim: () -> Unit, onClub: () -> Unit) {
    val align = if (alignEnd) TextAlign.End else TextAlign.Start
    Column(
        modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(c.title.replace(UNIT_GAP, "\u00A0"), style = MaterialTheme.typography.titleSmall, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
        // La date de fin est la même pour toute la saison : on garde l'avancement seul.
        Text(c.meta.substringBefore(" · "), style = MaterialTheme.typography.bodySmall, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Lot(c.shards, FreeColor, c.claimed, ready = c.done, locked = false, "Lot gratuit", onClaim)
            Lot(c.clubShards, ClubColor, c.clubClaimed, ready = c.done && hasClub, locked = !hasClub, "Lot du Club", onClub)
        }
    }
}

/** Un lot en éclats : plein quand il se récupère, coché une fois pris, avec un cadenas sans le Club. */
@Composable
private fun Lot(shards: Int, color: Color, taken: Boolean, ready: Boolean, locked: Boolean, label: String, onClick: () -> Unit) {
    val filled = ready && !taken
    val ink = if (filled) Km.Bg else color
    val does = when { taken -> "$label récupéré"; filled -> "Récupérer : $label"; locked -> "$label : découvrir le Club"; else -> label }
    // Zone de toucher de 44 dp, pastille plus fine.
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clickable(enabled = !taken && (ready || locked), role = Role.Button, onClickLabel = does, onClick = onClick)
            .semantics { contentDescription = "$does, $shards éclats" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).background(if (filled) color else color.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(if (taken) Icons.Check else if (locked) Icons.Lock else Icons.Shard, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
            Text(if (taken) "$shards" else "+$shards", style = MaterialTheme.typography.labelMedium.copy(color = ink, fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}
