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
import androidx.compose.runtime.DisposableEffect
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
import com.evolutechs.kilomorph.data.Biome
import com.evolutechs.kilomorph.data.ExpeditionLeg
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.Journey
import com.evolutechs.kilomorph.data.TrailWindow
import com.evolutechs.kilomorph.data.GaugeKind
import com.evolutechs.kilomorph.ui.components.GaugeRow
import com.evolutechs.kilomorph.ui.components.display
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.data.WalkRun
import com.evolutechs.kilomorph.gl.GlView
import com.evolutechs.kilomorph.gl.KmmModel
import com.evolutechs.kilomorph.gl.Look
import com.evolutechs.kilomorph.gl.Models
import com.evolutechs.kilomorph.gl.TrailRoute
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

private class Models3D(val route: TrailRoute, val walker: KmmModel)
private val walkEasing = CubicBezierEasing(0.35f, 0f, 0.65f, 1f)

/**
 * Balade 3D après une nouvelle course : le compagnon avance sur un chemin, dans un
 * paysage naturel (collines, lac, forêt, montagnes), jusqu'à l'arche d'arrivée.
 * À l'arrivée : le compagnon fête la course, puis le récapitulatif de ce qu'elle a
 * changé (XP et niveau, jauges de forme, défis, badges).
 */
@Composable
fun WalkScreen(species: Species, run: WalkRun, newBadges: List<Badge>, perf: Boolean, look: Look, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val recap = remember(run, perf) { RunRecap(run, perf) }
    val use3D = !Gl3D.failed
    // Expédition en cours : la balade se déroule dans son biome. Sinon, Grand Voyage : la balade se déroule dans le biome atteint à la fin de la course.
    val kmAfter = run.kmBefore + run.km
    // Portion du chemin du biome : la course reprend là où la précédente s'est arrêtée.
    val window = remember(run) { run.leg?.let { TrailWindow.of(it) } ?: TrailWindow.of(run.kmBefore, run.km) }
    val biome = window.biome
    val entered = remember(run) { if (run.leg != null) emptyList() else Journey.entered(run.kmBefore, kmAfter) }
    val onSky = if (biome == Biome.VOLCAN) Km.Text else Km.Bg

    val models by produceState<Models3D?>(null, species, use3D) {
        if (!use3D) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                coroutineScope {
                    // Étapes, décor lointain et compagnon chargés en parallèle.
                    val stageJobs = (window.firstStage..window.lastStage).map { j ->
                        async { Models.load(ctx, window.stageModel(j)) to -(j - window.firstStage) * TrailWindow.STAGE_LZ }
                    }
                    val sky = async { runCatching { Models.load(ctx, "${biome.trailId}_sky") }.getOrNull() }
                    val common = async { runCatching { Models.load(ctx, "trail_common") }.getOrNull() }
                    val walker = async { Models.load(ctx, species.id) }
                    val stages = stageJobs.awaitAll()
                val route = TrailRoute(
                    stages,
                    sky.await(),
                    common.await(),
                    window.z(window.fromKm), window.z(window.toKm),
                    window.markerKms.map { window.z(it.toDouble()) }.toFloatArray(),
                    window.markerKms.toIntArray(),
                )
                Models3D(route, walker.await())
                }
            }.getOrNull()
        }
        if (value == null) Gl3D.failed = true
    }
    var replay by remember { mutableIntStateOf(0) }
    val scene = remember(models, replay) { models?.let { TrailScene(
            it.route, it.walker, species.id, look, fog = biome.sky.last().let { c -> floatArrayOf(c.red, c.green, c.blue) },
            // Une course courte se parcourt plus vite à l'écran (10 km : 11 s).
            durationSec = (4f + 0.7f * window.walkedKm.toFloat()).coerceIn(5f, 11f),
        ) } }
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
    // Sons : ambiance du biome pendant toute la balade, bruit de pas tant que le compagnon avance.
    DisposableEffect(run) {
        com.evolutechs.kilomorph.data.Sounds.enterWalk(biome.id, species.id)
        onDispose { com.evolutechs.kilomorph.data.Sounds.leaveWalk() }
    }
    val moving = p > 0.002f && p < 1f
    LaunchedEffect(moving) { com.evolutechs.kilomorph.data.Sounds.setWalking(moving) }
    val view = LocalView.current
    val confetti = rememberConfetti(replay)
    var banner by remember(replay) { mutableStateOf<Pair<String, String>?>(null) }
    val arrived = p >= 1f
    // Nouveau biome atteint pendant la course : annoncé au départ de la balade.
    LaunchedEffect(replay) {
        val b = entered.lastOrNull() ?: return@LaunchedEffect
        delay(700)
        view.buzz(true)
        banner = "Nouveau biome !" to b.label
    }
    // Arrivée : vibration, canons à confettis de chaque côté, bannière.
    LaunchedEffect(arrived, replay) {
        if (!arrived) return@LaunchedEffect
        view.buzz(true)
        confetti.burst(0.0f, 0.66f, 80, angleDeg = -62f, spreadDeg = 34f, power = 1.1f)
        confetti.burst(1.0f, 0.66f, 80, angleDeg = -118f, spreadDeg = 34f, power = 1.1f)
        banner = "Arrivée !" to "+${Fmt.int(run.xp)} XP · ${Fmt.km(run.km)}"
        delay(1250); view.buzz(false)
        delay(650); view.buzz(false)
        delay(650); view.buzz(true)
        confetti.burst(0.5f, -0.02f, 70, angleDeg = 90f, spreadDeg = 160f, power = 0.35f)
    }
    // Le récapitulatif laisse d'abord le compagnon fêter son arrivée.
    var showRecap by remember(replay) { mutableStateOf(false) }
    LaunchedEffect(done, replay) {
        if (done) { delay(2100); showRecap = true }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(biome.sky))
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        if (use3D) {
            if (scene != null) key(scene) {
                AndroidView(factory = { c -> GlView(c, scene) { Gl3D.failed = true } }, modifier = Modifier.fillMaxSize())
            } else {
                Text(
                    "Le paysage arrive…",
                    style = MaterialTheme.typography.titleSmall.copy(color = onSky.copy(alpha = 0.7f)),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        } else {
            Landscape({ p * 2f }, listOf(Moment.AUBE, Moment.JOUR, Moment.SOIR), Modifier.fillMaxWidth().height(420.dp))
            CompanionStill(species, bob = true, modifier = Modifier.align(Alignment.Center).size(220.dp))
        }
        banner?.let { b ->
            key(b) { Banner(b.first, b.second, Modifier.align(Alignment.TopCenter).padding(top = 170.dp)) }
        }

        // En-tête.
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (run.replay) Pill("Ta dernière course · revue", Km.Lime) else Pill("Nouvelle course · Strava", Km.Strava)
                Text(
                    "Sortie de ${Fmt.km(run.km)}",
                    style = MaterialTheme.typography.headlineMedium.copy(color = onSky, fontWeight = FontWeight.Bold),
                )
                Text(
                    "${run.leg?.expedition?.title ?: biome.label} · km ${Fmt.kmShort(window.fromKm)} → ${Fmt.kmShort(window.toKm)}",
                    style = MaterialTheme.typography.titleSmall.copy(color = onSky.copy(alpha = 0.8f), fontWeight = FontWeight.Bold),
                )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Km.Glass).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Text("✕", style = MaterialTheme.typography.titleMedium) }
        }

        // Compteur pendant la balade, puis récapitulatif. Seul le contenu défile : les boutons
        // « Revoir » et « Continuer » restent toujours visibles en bas du panneau.
        val recapScroll = rememberScrollState()
        // Le récap suit les lignes qui apparaissent, pour qu'on les voie sans faire défiler.
        LaunchedEffect(showRecap, recapScroll.maxValue) {
            if (showRecap && recapScroll.maxValue > 0) recapScroll.animateScrollTo(recapScroll.maxValue)
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Km.Glass)
                .heightIn(max = 470.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(recapScroll),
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
                        run, recap, newBadges,
                        onReward = {
                            view.buzz(true)
                            confetti.burst(0.5f, 0.72f, 55, angleDeg = -90f, spreadDeg = 80f, power = 0.8f)
                        },
                        onTick = { view.buzz(false) },
                    )
                }
            }
            AnimatedVisibility(showRecap, enter = fadeIn()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlineButton("Revoir") { replay++ }
                    PrimaryButton("Continuer", Modifier.weight(1f), onClick = onClose)
                }
            }
        }
        ConfettiLayer(confetti)
    }
}

/** Récapitulatif d'arrivée, dont les lignes apparaissent l'une après l'autre. */
@Composable
private fun Recap(
    run: WalkRun, recap: RunRecap, newBadges: List<Badge>,
    onReward: () -> Unit, onTick: () -> Unit,
) {
    var shown by remember { mutableIntStateOf(0) }
    val fixed = if (run.leg != null) 4 else 3
    val total = fixed + recap.challenges.size + newBadges.size
    val levelUp = recap.levelAfter > recap.levelBefore
    val firstBadge = fixed + recap.challenges.size
    LaunchedEffect(Unit) {
        // Une ligne après l'autre ; les badges et le passage de niveau sont fêtés.
        while (shown < total) {
            val row = shown
            delay(if (row >= firstBadge && row < firstBadge + newBadges.size) 650 else 420)
            shown++
            if ((row == 0 && levelUp) || (row >= firstBadge && row < firstBadge + newBadges.size)) onReward() else onTick()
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
                Text(
                    if (recap.levelAfter >= Progression.MAX_LEVEL) "Niveau maximum atteint !"
                    else "Encore ${Fmt.km(recap.kmToNextLevel)} avant le niveau ${recap.levelAfter + 1}.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        // Expédition en cours.
        run.leg?.let { leg -> Reveal(shown > i++) { ExpeditionRecap(leg) } }
        // Grand Voyage.
        Reveal(shown > i++) { JourneyRecap(run) }
        // Jauges de forme : elles glissent de leur valeur d'avant à la nouvelle.
        Reveal(shown > i++) { GaugesRecap(run, recap) }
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

/** Les trois jauges après la course, comparées à la course précédente. */
@Composable
private fun GaugesRecap(run: WalkRun, recap: RunRecap) {
    var g by remember { mutableStateOf(run.gaugesBefore) }
    LaunchedEffect(Unit) { delay(450); g = run.gaugesAfter }
    val cur = run.run
    val prev = run.previous
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Km.Card2).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Jauges de forme", style = MaterialTheme.typography.titleSmall)
        GaugeKind.entries.forEach { k ->
            val detail = when {
                cur != null && prev != null -> "${k.display(cur)}, contre ${k.display(prev)} la fois d’avant"
                cur != null -> "${k.display(cur)} · 1re course : jauge pleine"
                else -> null
            }
            GaugeRow(k, g[k], delta = recap.gaugeDelta?.get(k), detail = detail)
        }
    }
}

/** Avancée dans l'Expédition : km, page du carnet ouverte par cette course, arrivée. */
@Composable
private fun ExpeditionRecap(leg: ExpeditionLeg) {
    val e = leg.expedition
    var f by remember { mutableFloatStateOf((leg.kmBefore / e.km).toFloat()) }
    LaunchedEffect(Unit) { delay(300); f = (leg.kmAfter / e.km).toFloat().coerceAtMost(1f) }
    val anim by animateFloatAsState(f, tween(1200, easing = FastOutSlowInEasing), label = "expédition")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Km.Selected).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (leg.finished) "Expédition terminée !" else "Expédition", style = MaterialTheme.typography.labelMedium.copy(color = Km.Orange))
        Text(e.title, style = MaterialTheme.typography.titleMedium)
        ProgressBar(anim, "Expédition ${e.title}", height = 8.dp, track = Km.Line2, color = e.biome.color)
        Text(
            when {
                leg.finished -> "Ton trophée t’attend sur l’écran des Expéditions."
                !leg.newPages.isEmpty() -> "Nouvelle page du carnet : « ${e.chapters[leg.newPages.last].first} »."
                else -> "${Fmt.kmShort(leg.kmAfter)} km sur ${Fmt.kmShort(e.km)} km."
            },
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Avancée sur le Grand Voyage : biome en cours, part parcourue, prochain biome. */
@Composable
private fun JourneyRecap(run: WalkRun) {
    val after = remember(run) { Journey.spot(run.kmBefore + run.km) }
    val before = remember(run) { Journey.spot(run.kmBefore) }
    val newBiome = before.biome != after.biome || before.lap != after.lap
    var f by remember { mutableFloatStateOf(if (newBiome) 0f else before.inBiome) }
    LaunchedEffect(Unit) { delay(300); f = after.inBiome }
    val anim by animateFloatAsState(f, tween(1200, easing = FastOutSlowInEasing), label = "voyage")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (newBiome) Km.Selected else Km.Card2).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(after.biome.color))
            Text("Grand Voyage", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                "${Fmt.kmShort(after.km)} / ${Fmt.kmShort(Journey.LENGTH_KM)} km",
                style = MaterialTheme.typography.labelMedium.copy(color = Km.Muted),
            )
        }
        Text(
            if (newBiome) "Nouveau biome : ${after.biome.label} !" else after.biome.label,
            style = MaterialTheme.typography.titleMedium.copy(color = if (newBiome) Km.Lime else Km.Text),
        )
        ProgressBar(anim, "Traversée de ${after.biome.label}", height = 8.dp, track = Km.Line2, color = after.biome.color)
        val next = after.biome.next
        Text(
            if (next != null) "Prochain biome : ${next.label}, dans ${Fmt.km(after.toNextBiome)}."
            else "Dernier biome : le sommet du monde est à ${Fmt.km(after.toNextBiome)}.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
