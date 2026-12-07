package com.evolutechs.kilomorph.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.alpha
import com.evolutechs.kilomorph.data.RecapLine
import com.evolutechs.kilomorph.data.RunRecap
import kotlinx.coroutines.delay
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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import com.evolutechs.kilomorph.ui.components.ConfettiLayer
import com.evolutechs.kilomorph.ui.components.buzz
import com.evolutechs.kilomorph.ui.components.rememberConfetti
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WALK_MS = 11_000

private class Models3D(val trail: KmmModel, val before: KmmModel, val after: KmmModel?)
private val walkEasing = CubicBezierEasing(0.35f, 0f, 0.65f, 1f)

/**
 * Balade 3D après une nouvelle course : le compagnon avance sur un chemin, dans un
 * paysage naturel (collines, lac, forêt, montagnes), jusqu'à l'arche d'arrivée.
 * À l'arrivée : évolution mise en scène si le stade change, puis le récapitulatif
 * de ce que la course a débloqué (XP et niveau, évolution, défis, badges).
 */
@Composable
fun WalkScreen(species: Species, run: WalkRun, newBadges: List<Badge>, perf: Boolean, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val recap = remember(run, perf) { RunRecap(run, perf) }
    val use3D = !Gl3D.failed

    val models by produceState<Models3D?>(null, species, recap.stageBefore, recap.stageAfter, use3D) {
        if (!use3D) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                Models3D(
                    Models.load(ctx, "trail"),
                    Models.load(ctx, "${species.id}_${recap.stageBefore}"),
                    if (recap.evolved) Models.load(ctx, "${species.id}_${recap.stageAfter}") else null,
                )
            }.getOrNull()
        }
        if (value == null) Gl3D.failed = true
    }
    var replay by remember { mutableIntStateOf(0) }
    val scene = remember(models, replay) {
        models?.let {
            TrailScene(
                it.trail, it.before,
                floating = species == Species.BRISE && recap.stageBefore > 1,
                evolved = it.after,
                evolvedFloating = species == Species.BRISE && recap.stageAfter > 1,
            )
        }
    }
    // L'avancement vient de la scène 3D (calé sur l'écran) ; sans 3D, d'une animation.
    var p by remember(replay) { mutableFloatStateOf(0f) }
    var evolution by remember(replay) { mutableIntStateOf(0) }
    LaunchedEffect(scene, replay, use3D) {
        if (use3D) {
            val sc = scene ?: return@LaunchedEffect
            while (p < 1f || (recap.evolved && evolution < 2)) withFrameNanos { p = sc.progress; evolution = sc.evolution }
        } else {
            val anim = Animatable(0f)
            anim.animateTo(1f, tween(WALK_MS, delayMillis = 600, easing = walkEasing)) { p = value }
            evolution = if (recap.evolved) 2 else 0
        }
    }
    val done = p >= 1f && (!recap.evolved || evolution == 2)
    val view = LocalView.current
    val confetti = rememberConfetti(replay)
    var banner by remember(replay) { mutableStateOf<Pair<String, String>?>(null) }
    val arrived = p >= 1f
    // Arrivée : vibration, canons à confettis de chaque côté, bannière.
    LaunchedEffect(arrived, replay) {
        if (!arrived) return@LaunchedEffect
        view.buzz(true)
        confetti.burst(0.0f, 0.66f, 80, angleDeg = -62f, spreadDeg = 34f, power = 1.1f)
        confetti.burst(1.0f, 0.66f, 80, angleDeg = -118f, spreadDeg = 34f, power = 1.1f)
        banner = "Arrivée !" to "+${Fmt.int(run.xp)} XP · ${Fmt.km(run.km)}"
        if (!recap.evolved) {
            delay(1250); view.buzz(false)
            delay(650); view.buzz(false)
            delay(650); view.buzz(true)
            confetti.burst(0.5f, -0.02f, 70, angleDeg = 90f, spreadDeg = 160f, power = 0.35f)
        }
    }
    LaunchedEffect(evolution, replay) {
        if (evolution != 2) return@LaunchedEffect
        view.buzz(true)
        confetti.burst(0.5f, 0.45f, 160, angleDeg = -90f, spreadDeg = 360f, power = 0.75f)
        banner = "Évolution !" to "${species.label} devient ${Progression.stageNames[recap.stageAfter - 1]}"
        delay(1200); view.buzz(false)
        delay(650); view.buzz(false)
        delay(650); view.buzz(true)
        confetti.burst(0.0f, 0.66f, 60, angleDeg = -62f, spreadDeg = 34f, power = 1.05f)
        confetti.burst(1.0f, 0.66f, 60, angleDeg = -118f, spreadDeg = 34f, power = 1.05f)
    }
    // Le récapitulatif laisse d'abord le compagnon fêter son arrivée.
    var showRecap by remember(replay) { mutableStateOf(false) }
    LaunchedEffect(done, replay) {
        if (done) { delay(2100); showRecap = true }
    }
    // Éclair blanc au moment de l'évolution.
    val flash = remember(replay) { Animatable(0f) }
    LaunchedEffect(evolution) {
        if (evolution == 2) {
            flash.snapTo(0.95f)
            flash.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
        }
    }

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
            CompanionStill(
                species, if (evolution == 2) recap.stageAfter else recap.stageBefore, bob = true,
                modifier = Modifier.align(Alignment.Center).size(220.dp),
            )
        }
        if (flash.value > 0.01f) Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))
        banner?.let { b ->
            key(b) { Banner(b.first, b.second, Modifier.align(Alignment.TopCenter).padding(top = 170.dp)) }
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
                if (p >= 1f && recap.evolved && evolution < 2) {
                    Text(
                        "Quoi ? ${species.label} évolue !",
                        style = MaterialTheme.typography.titleMedium.copy(color = Km.Bg, fontWeight = FontWeight.Bold),
                    )
                }
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Km.Glass).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Text("✕", style = MaterialTheme.typography.titleMedium) }
        }

        // Compteur pendant la balade, puis récapitulatif.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Km.Glass)
                .heightIn(max = 470.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.km(run.km * p), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                Text(
                    "+${Fmt.int((run.xp * p).toInt())} XP",
                    style = MaterialTheme.typography.titleLarge.copy(color = Km.Lime, fontWeight = FontWeight.Bold),
                )
            }
            if (!showRecap) ProgressBar(p, "Balade : ${(p * 100).toInt()} %", height = 10.dp)
            AnimatedVisibility(showRecap, enter = fadeIn() + slideInVertically { it / 4 }) {
                Recap(
                    species, recap, newBadges, onReplay = { replay++ }, onClose = onClose,
                    onReward = {
                        view.buzz(true)
                        confetti.burst(0.5f, 0.72f, 55, angleDeg = -90f, spreadDeg = 80f, power = 0.8f)
                    },
                    onTick = { view.buzz(false) },
                )
            }
        }
        ConfettiLayer(confetti)
    }
}

/** Récapitulatif d'arrivée, dont les lignes apparaissent l'une après l'autre. */
@Composable
private fun Recap(
    species: Species, recap: RunRecap, newBadges: List<Badge>,
    onReplay: () -> Unit, onClose: () -> Unit, onReward: () -> Unit, onTick: () -> Unit,
) {
    var shown by remember { mutableIntStateOf(0) }
    val total = 2 + (if (recap.evolved) 1 else 0) + recap.challenges.size + newBadges.size
    val levelUp = recap.levelAfter > recap.levelBefore
    val firstBadge = 1 + (if (recap.evolved) 1 else 0) + recap.challenges.size
    LaunchedEffect(Unit) {
        // Une ligne après l'autre ; les badges et le passage de niveau sont fêtés.
        while (shown < total) {
            val row = shown
            delay(if (row >= firstBadge && row < firstBadge + newBadges.size) 650 else 420)
            shown++
            if ((row == 0 && levelUp) || (row >= firstBadge && row < firstBadge + newBadges.size)) onReward() else if (row < total - 1) onTick()
        }
    }
    var level by remember { mutableStateOf(recap.levelProgressBefore) }
    LaunchedEffect(Unit) { delay(300); level = recap.levelProgressAfter }
    val levelAnim by animateFloatAsState(level, tween(1200, easing = FastOutSlowInEasing), label = "niveau")
    var i = 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ce que ta course a débloqué", style = MaterialTheme.typography.titleMedium)
        // Niveau.
        Reveal(shown > i++) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Niveau", style = MaterialTheme.typography.titleSmall)
                    LevelNumber(recap.levelBefore, recap.levelAfter)
                    if (levelUp) Text("Niveau supérieur !", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                }
                ProgressBar(levelAnim, "Progression vers le niveau ${recap.levelAfter + 1}", height = 8.dp, track = Km.Line2)
                Text("Encore ${Fmt.km(recap.kmToNextLevel)} avant le niveau ${recap.levelAfter + 1}.", style = MaterialTheme.typography.bodySmall)
            }
        }
        // Évolution.
        if (recap.evolved) Reveal(shown > i++) {
            RecapRow(
                RecapLine(
                    "Évolution : ${Progression.stageNames[recap.stageBefore - 1]} → ${Progression.stageNames[recap.stageAfter - 1]}",
                    "${species.label} passe au stade ${recap.stageAfter} sur 7. ${species.descriptions[recap.stageAfter - 1]}",
                    true,
                ),
            )
        }
        // Défis.
        recap.challenges.forEach { line -> Reveal(shown > i++) { RecapRow(line) } }
        // Badges.
        newBadges.forEach { b ->
            Reveal(shown > i++) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Km.Selected).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Pop { BadgeMedal(b, unlocked = true, size = 52.dp) }
                    Column(Modifier.weight(1f)) {
                        Text("Nouveau badge !", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                        Text(b.title, style = MaterialTheme.typography.titleMedium)
                        Text(b.rule, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Reveal(shown > i) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlineButton("Revoir") { onReplay() }
                PrimaryButton("Continuer", Modifier.weight(1f), onClick = onClose)
            }
        }
    }
}

/** Bannière qui surgit (ressort), reste un instant, puis s'efface. */
@Composable
private fun Banner(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0.2f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(160)) }
        scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
        delay(1500)
        launch { scale.animateTo(1.12f, tween(450)) }
        alpha.animateTo(0f, tween(450))
    }
    Column(
        modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.displaySmall.copy(color = Km.Lime, fontWeight = FontWeight.Bold),
            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Km.Bg.copy(alpha = 0.78f)).padding(horizontal = 22.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.titleMedium.copy(color = Km.Text, fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Km.Bg.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/** Le numéro de niveau défile jusqu'au nouveau, avec un petit bond à chaque palier. */
@Composable
private fun LevelNumber(from: Int, to: Int) {
    var n by remember { mutableIntStateOf(from) }
    val bump = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        delay(350)
        while (n < to) {
            delay(220)
            n++
            bump.snapTo(1.55f)
            launch { bump.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)) }
        }
    }
    Text(
        "$n",
        style = MaterialTheme.typography.titleLarge.copy(color = if (n > from) Km.Lime else Km.Text, fontWeight = FontWeight.Bold),
        modifier = Modifier.graphicsLayer { scaleX = bump.value; scaleY = bump.value },
    )
}

/** Apparition en ressort, légère rotation (médailles). */
@Composable
private fun Pop(content: @Composable () -> Unit) {
    val s = remember { Animatable(0f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMediumLow)) }
    Box(Modifier.graphicsLayer { scaleX = s.value; scaleY = s.value; rotationZ = (1f - s.value) * -40f }) { content() }
}

@Composable
private fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 3 }) { content() }
}

@Composable
private fun RecapRow(line: RecapLine) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (line.up) Km.Selected else Km.Card2).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (line.up) Km.Lime else Km.Line2))
        Column(Modifier.weight(1f)) {
            Text(line.title, style = MaterialTheme.typography.titleSmall)
            Text(line.detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}
