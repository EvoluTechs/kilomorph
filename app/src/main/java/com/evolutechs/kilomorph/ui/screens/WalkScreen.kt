package com.evolutechs.kilomorph.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.evolutechs.kilomorph.data.Badge
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.data.WalkRun
import com.evolutechs.kilomorph.gl.GlView
import com.evolutechs.kilomorph.gl.KmmModel
import com.evolutechs.kilomorph.gl.Models
import com.evolutechs.kilomorph.gl.TrailScene
import com.evolutechs.kilomorph.ui.components.BadgeMedal
import com.evolutechs.kilomorph.ui.components.CompanionStill
import com.evolutechs.kilomorph.ui.components.Gl3D
import com.evolutechs.kilomorph.ui.components.Landscape
import com.evolutechs.kilomorph.ui.components.Moment
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.Pill
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WALK_MS = 11_000
private val walkEasing = CubicBezierEasing(0.35f, 0f, 0.65f, 1f)

/**
 * Balade 3D après une nouvelle course : le compagnon avance sur un chemin, dans un
 * paysage naturel (collines, lac, forêt, montagnes), jusqu'à l'arche d'arrivée.
 */
@Composable
fun WalkScreen(species: Species, run: WalkRun, newBadges: List<Badge>, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val kmAfter = run.kmBefore + run.km
    val levelBefore = Progression.levelForKm(run.kmBefore)
    val levelAfter = Progression.levelForKm(kmAfter)
    val stage = Progression.stageForLevel(levelAfter)
    val use3D = !Gl3D.failed

    val models by produceState<Pair<KmmModel, KmmModel>?>(null, species, stage, use3D) {
        if (!use3D) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { Models.load(ctx, "trail") to Models.load(ctx, "${species.id}_$stage") }.getOrNull()
        }
        if (value == null) Gl3D.failed = true
    }
    var replay by remember { mutableIntStateOf(0) }
    val scene = remember(models, replay) {
        models?.let { (trail, walker) -> TrailScene(trail, walker, floating = species == Species.BRISE && stage > 1) }
    }
    // L'avancement vient de la scène 3D (calé sur l'écran) ; sans 3D, d'une animation.
    var p by remember(replay) { mutableFloatStateOf(0f) }
    LaunchedEffect(scene, replay, use3D) {
        if (use3D) {
            val sc = scene ?: return@LaunchedEffect
            while (p < 1f) withFrameNanos { p = sc.progress }
        } else {
            val anim = Animatable(0f)
            anim.animateTo(1f, tween(WALK_MS, delayMillis = 600, easing = walkEasing)) { p = value }
        }
    }
    val done = p >= 1f

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF6FB2DC), Color(0xFFBFDDEA), Color(0xFFD3E7EE))))
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        if (use3D) {
            if (scene != null) key(scene) {
                AndroidView(factory = { c -> GlView(c, scene) { Gl3D.failed = true } }, modifier = Modifier.fillMaxSize())
            }
        } else {
            Landscape({ p * 2f }, listOf(Moment.AUBE, Moment.JOUR, Moment.SOIR), Modifier.fillMaxWidth().height(420.dp))
            CompanionStill(species, stage, bob = true, modifier = Modifier.align(Alignment.Center).size(220.dp))
        }

        // En-tête.
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Nouvelle course · Strava", Km.Strava)
                Text(
                    "Sortie de ${Fmt.km(run.km)}",
                    style = MaterialTheme.typography.headlineMedium.copy(color = Km.Bg, fontWeight = FontWeight.Bold),
                )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Km.Glass).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Text("✕", style = MaterialTheme.typography.titleMedium) }
        }

        // Compteur et arrivée.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Km.Glass)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    Fmt.km(run.km * p),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "+${Fmt.int((run.xp * p).toInt())} XP",
                    style = MaterialTheme.typography.titleLarge.copy(color = Km.Lime, fontWeight = FontWeight.Bold),
                )
            }
            ProgressBar(p, "Balade : ${(p * 100).toInt()} %", height = 10.dp)
            AnimatedVisibility(done, enter = fadeIn() + slideInVertically { it / 3 }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Arrivée ! ${species.label} a gagné ${Fmt.int(run.xp)} XP.", style = MaterialTheme.typography.titleMedium)
                    val next = Progression.kmForLevel(levelAfter + 1) - kmAfter
                    Text(
                        if (levelAfter > levelBefore) "Niveau ${levelAfter} atteint ! Encore ${Fmt.km(next)} avant le niveau ${levelAfter + 1}."
                        else "Niveau ${levelAfter} · encore ${Fmt.km(next)} avant le niveau ${levelAfter + 1}.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    newBadges.forEach { b ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Km.Selected).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BadgeMedal(b, unlocked = true, size = 52.dp)
                            Column(Modifier.weight(1f)) {
                                Text("Nouveau badge !", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                                Text(b.title, style = MaterialTheme.typography.titleMedium)
                                Text(b.rule, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlineButton("Revoir") { replay++ }
                        PrimaryButton("Continuer", Modifier.weight(1f), onClick = onClose)
                    }
                }
            }
        }
    }
}
