package com.evolutechs.kilomorph.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.data.WalkRun
import com.evolutechs.kilomorph.ui.components.HomeBackdrop
import com.evolutechs.kilomorph.ui.components.HomeBackdropHeight
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.Landscape
import com.evolutechs.kilomorph.ui.components.Moment
import com.evolutechs.kilomorph.ui.components.rememberIsDay
import com.evolutechs.kilomorph.ui.screens.ChallengesScreen
import com.evolutechs.kilomorph.ui.screens.CompanionScreen
import com.evolutechs.kilomorph.ui.screens.HomeScreen
import com.evolutechs.kilomorph.ui.screens.JourneyScreen
import com.evolutechs.kilomorph.ui.screens.OnboardingScreen
import com.evolutechs.kilomorph.ui.screens.ProfileScreen
import com.evolutechs.kilomorph.ui.screens.ShopScreen
import com.evolutechs.kilomorph.ui.screens.WalkScreen
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class Tab(val label: String, val icon: ImageVector, val moment: Moment)

private val tabs = listOf(
    Tab("Accueil", Icons.Home, Moment.AUBE),
    Tab("Défis", Icons.Flag, Moment.JOUR),
    Tab("Compagnon", Icons.Creature, Moment.JOUR),
    Tab("Boutique", Icons.Bag, Moment.SOIR),
    Tab("Profil", Icons.User, Moment.AUBE),
)

private val glide = CubicBezierEasing(0.22f, 0.8f, 0.2f, 1f)

@Composable
fun KilomorphApp(state: AppState) {
    Box(Modifier.fillMaxSize()) {
        AppContent(state)
        // Carte du Grand Voyage.
        AnimatedVisibility(state.journeyOpen, enter = fadeIn(tween(350)), exit = fadeOut(tween(300))) {
            JourneyScreen(state, onClose = { state.journeyOpen = false })
        }
        // Balade 3D, ouverte par la notification d'une nouvelle course.
        val run = state.walk
        val species = state.species
        var shown by remember { mutableStateOf<Pair<Species, WalkRun>?>(null) }
        if (run != null && species != null) shown = species to run
        AnimatedVisibility(run != null && species != null, enter = fadeIn(tween(500)), exit = fadeOut(tween(400))) {
            shown?.let { (sp, r) ->
                key(r) { WalkScreen(sp, r, state.newBadges, state.performanceMode, state.look, onClose = { state.closeWalk(); state.clearNewBadges() }) }
            }
        }
    }
}

@Composable
private fun AppContent(state: AppState) {
    AnimatedContent(
        targetState = state.onboarded,
        transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(400)) },
        label = "onboarding",
        modifier = Modifier.fillMaxSize().background(Km.Bg),
    ) { ready ->
        if (ready) MainScaffold(state) else {
            Box(Modifier.fillMaxSize()) {
                Landscape({ 0f }, listOf(Moment.AUBE), Modifier.fillMaxWidth().height(380.dp))
                OnboardingScreen(state)
            }
        }
    }
}

@Composable
private fun MainScaffold(state: AppState) {
    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val goTo: (Int) -> Unit = { i -> scope.launch { pager.animateScrollToPage(i, animationSpec = tween(750, easing = glide)) } }
    LaunchedEffect(state.openTab) {
        state.openTab?.let { pager.scrollToPage(it.coerceIn(0, tabs.size - 1)); state.openTab = null }
    }

    val position = { pager.currentPage + pager.currentPageOffsetFraction }
    val nearHome by remember { derivedStateOf { position() < 1f } }
    val awayFromHome by remember { derivedStateOf { position() > 0f } }
    val day = rememberIsDay()
    val homeScroll = rememberScrollState()
    // Ciel clair derrière la barre d'état : icônes foncées, sauf si les cartes sombres sont remontées dessous.
    val cardsAt = with(LocalDensity.current) { 420.dp.toPx() }
    val clearSky by remember { derivedStateOf { position() < 0.5f && homeScroll.value < cardsAt } }
    DarkStatusIcons(day && clearSky && !state.journeyOpen && state.walk == null)

    Column(Modifier.fillMaxSize().background(Km.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // Paysage fixe en fond : ses plans glissent en parallaxe avec le carrousel.
            // L'accueil a le sien, de jour ou de nuit, qui s'efface en changeant d'onglet.
            if (awayFromHome) Landscape(
                page = position,
                moments = tabs.map { it.moment },
                modifier = Modifier.fillMaxWidth().height(420.dp),
            )
            if (nearHome) HomeBackdrop(
                day, position,
                Modifier.fillMaxWidth().height(HomeBackdropHeight).graphicsLayer { alpha = 1f - position().coerceIn(0f, 1f) },
            )
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 0) { page ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val off = abs(pageOffset(pager, page)).coerceIn(0f, 1f)
                            val s = lerp(1f, 0.92f, off)
                            scaleX = s; scaleY = s
                            alpha = lerp(1f, 0.25f, off)
                        },
                ) {
                    when (page) {
                        0 -> HomeScreen(state, day, homeScroll, goTo)
                        1 -> ChallengesScreen(state, goTo)
                        2 -> CompanionScreen(state)
                        3 -> ShopScreen(state)
                        else -> ProfileScreen(state)
                    }
                }
            }
        }
        BottomNav(pager.currentPage, goTo)
    }
}

@Composable
private fun DarkStatusIcons(dark: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, dark) {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = dark
        onDispose { bars.isAppearanceLightStatusBars = false }
    }
}

private fun pageOffset(pager: PagerState, page: Int): Float =
    (pager.currentPage - page) + pager.currentPageOffsetFraction

@Composable
private fun BottomNav(active: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Km.Nav).windowInsetsPadding(WindowInsets.navigationBars)) {
        HorizontalDivider(color = Km.Line, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)) {
            tabs.forEachIndexed { i, tab ->
                val sel = i == active
                val color = if (sel) Km.Lime else Km.Muted
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(selected = sel, role = Role.Tab) { onPick(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                ) {
                    Box(Modifier.width(28.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (sel) Km.Lime else Color.Transparent))
                    Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    Text(tab.label, style = MaterialTheme.typography.labelSmall.copy(color = color))
                }
            }
        }
    }
}
