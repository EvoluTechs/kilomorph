package com.evolutechs.kilomorph.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Guide
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.data.WalkRun
import com.evolutechs.kilomorph.ui.components.FluidNav
import com.evolutechs.kilomorph.ui.components.GuideOverlay
import com.evolutechs.kilomorph.ui.components.GuideSpots
import com.evolutechs.kilomorph.ui.components.HomeBackdrop
import com.evolutechs.kilomorph.ui.components.HomeBackdropHeight
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.LocalDaySky
import com.evolutechs.kilomorph.ui.components.LocalGuideSpots
import com.evolutechs.kilomorph.ui.components.LocalNavSpace
import com.evolutechs.kilomorph.ui.components.LocalSwipeHold
import com.evolutechs.kilomorph.ui.components.NavItem
import com.evolutechs.kilomorph.ui.components.rememberIsDay
import com.evolutechs.kilomorph.ui.screens.ChallengesScreen
import com.evolutechs.kilomorph.ui.screens.ClubScreen
import com.evolutechs.kilomorph.ui.screens.CompanionScreen
import com.evolutechs.kilomorph.ui.screens.ExpeditionScreen
import com.evolutechs.kilomorph.ui.screens.HomeScreen
import com.evolutechs.kilomorph.ui.screens.JourneyScreen
import com.evolutechs.kilomorph.ui.screens.OnboardingScreen
import com.evolutechs.kilomorph.ui.screens.ProfileScreen
import com.evolutechs.kilomorph.ui.screens.ShopScreen
import com.evolutechs.kilomorph.ui.screens.StudioScreen
import com.evolutechs.kilomorph.ui.screens.WalkScreen
import com.evolutechs.kilomorph.ui.screens.WeekRecapScreen
import com.evolutechs.kilomorph.ui.screens.WelcomeScreen
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Accueil", Icons.Home),
    Tab("Défis", Icons.Flag),
    Tab("Compagnon", Icons.Creature),
    Tab("Boutique", Icons.Bag),
    Tab("Profil", Icons.User),
)

private val navItems = tabs.map { NavItem(it.label, it.icon) }

private val glide = CubicBezierEasing(0.22f, 0.8f, 0.2f, 1f)

@Composable
fun KilomorphApp(state: AppState) {
    Box(Modifier.fillMaxSize()) {
        AppContent(state)
        // Carte du Grand Voyage.
        AnimatedVisibility(state.journeyOpen, enter = fadeIn(tween(350)), exit = fadeOut(tween(300))) {
            JourneyScreen(state, onClose = { state.journeyOpen = false })
        }
        AnimatedVisibility(state.expeditionsOpen, enter = fadeIn(tween(350)), exit = fadeOut(tween(300))) {
            ExpeditionScreen(state, onClose = { state.expeditionsOpen = false })
        }
        AnimatedVisibility(state.studioOpen, enter = fadeIn(tween(350)), exit = fadeOut(tween(300))) {
            StudioScreen(state, onClose = { state.studioOpen = false })
        }
        AnimatedVisibility(state.weekRecapOpen, enter = fadeIn(tween(350)), exit = fadeOut(tween(300))) {
            WeekRecapScreen(state, onClose = { state.weekRecapOpen = false })
        }
        // Au-dessus des autres : on l'ouvre aussi depuis les Expéditions et le studio.
        AnimatedVisibility(state.clubOpen, enter = fadeIn(tween(350)), exit = fadeOut(tween(300))) {
            ClubScreen(state, onClose = { state.clubOpen = false })
        }
        // Arrivée d'un compagnon de saison.
        var welcomed by remember { mutableStateOf<Species?>(null) }
        state.welcome?.let { welcomed = it }
        AnimatedVisibility(state.welcome != null, enter = fadeIn(tween(450)), exit = fadeOut(tween(300))) {
            welcomed?.let { WelcomeScreen(it, state.look, onClose = { state.welcome = null }) }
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
            val day = rememberIsDay()
            val scroll = rememberScrollState()
            val cardsAt = with(LocalDensity.current) { 40.dp.toPx() }
            val clearSky by remember { derivedStateOf { scroll.value < cardsAt } }
            DarkStatusIcons(day && clearSky)
            Box(Modifier.fillMaxSize()) {
                HomeBackdrop(day, { 0f }, Modifier.fillMaxWidth().height(HomeBackdropHeight))
                CompositionLocalProvider(LocalDaySky provides day) { OnboardingScreen(state, scroll) }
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
    val day = rememberIsDay()
    // La boutique (onglet 3) a sa propre liste, sous une scène fixe : son défilement reste à 0 ici.
    val scrolls = List(tabs.size) { rememberScrollState() }
    // Ciel clair derrière la barre d'état : icônes foncées, sauf si les cartes sombres sont remontées dessous.
    val homeCardsAt = with(LocalDensity.current) { 420.dp.toPx() }
    val cardsAt = with(LocalDensity.current) { 64.dp.toPx() }
    val clearSky by remember {
        derivedStateOf {
            val tab = position().roundToInt().coerceIn(0, tabs.size - 1)
            scrolls[tab].value < if (tab == 0) homeCardsAt else cardsAt
        }
    }
    // Guide de première visite : il emmène d'un onglet à l'autre et éclaire un élément à la fois.
    val guide = state.guide
    DarkStatusIcons(day && clearSky && guide == null && !state.overlayOpen && state.walk == null)

    // Le contenu passe sous la barre du bas : on le voit dans son creux.
    var navHeight by remember { mutableIntStateOf(0) }
    val navSpace = with(LocalDensity.current) { navHeight.toDp() }
    val swipeHold = remember { mutableStateOf(false) }

    val spots = remember { GuideSpots() }
    var light by remember { mutableStateOf<Rect?>(null) }
    var screenHeight by remember { mutableIntStateOf(0) }
    var guideCard by remember { mutableIntStateOf(0) }
    val lightGap = with(LocalDensity.current) { 16.dp.toPx() }
    val lightTop = with(LocalDensity.current) { 72.dp.toPx() }
    LaunchedEffect(guide) {
        light = null
        val step = guide ?: return@LaunchedEffect
        val scroll = scrolls[step.tab]
        if (pager.currentPage != step.tab) {
            scroll.scrollTo(0)
            pager.animateScrollToPage(step.tab, animationSpec = tween(750, easing = glide))
        } else {
            // Au premier passage, l'accueil finit d'apparaître.
            delay(600)
            scroll.animateScrollTo(0)
        }
        // L'élément présenté doit tenir au-dessus de la carte : sinon l'écran défile jusqu'à lui.
        var at = spots.rect(step.spot)
        while (at == null) { withFrameNanos { }; at = spots.rect(step.spot) }
        val hidden = at.bottom + lightGap - (screenHeight - guideCard)
        if (hidden > 0) scroll.animateScrollTo((scroll.value + minOf(hidden, at.top - lightTop)).roundToInt(), tween(600, easing = glide))
        while (true) withFrameNanos { light = spots.rect(step.spot) }
    }
    BackHandler(guide != null) { guide?.let { state.showGuide(Guide.entries.getOrNull(it.ordinal - 1)) } }

    Box(Modifier.fillMaxSize().background(Km.Bg).onSizeChanged { screenHeight = it.height }) {
        CompositionLocalProvider(LocalNavSpace provides navSpace, LocalGuideSpots provides spots, LocalSwipeHold provides swipeHold, LocalDaySky provides day) {
            // Le même paysage, de jour ou de nuit, derrière tous les onglets : ses plans glissent
            // en parallaxe avec le carrousel.
            HomeBackdrop(day, position, Modifier.fillMaxWidth().height(HomeBackdropHeight))
            HorizontalPager(
                state = pager,
                // Sous le voile du guide, les lecteurs d'écran ne lisent que sa carte.
                modifier = Modifier.fillMaxSize().then(if (guide != null) Modifier.clearAndSetSemantics { } else Modifier),
                beyondViewportPageCount = 0, userScrollEnabled = !swipeHold.value && guide == null,
            ) { page ->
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
                        0 -> HomeScreen(state, scrolls[0], goTo)
                        1 -> ChallengesScreen(state, scrolls[1])
                        2 -> CompanionScreen(state, scrolls[2])
                        3 -> ShopScreen(state, goTo)
                        else -> ProfileScreen(state, scrolls[4])
                    }
                }
            }
            // Dernière étape gardée pendant que le voile s'efface.
            var shownStep by remember { mutableStateOf(guide) }
            if (guide != null) shownStep = guide
            AnimatedVisibility(guide != null, enter = fadeIn(tween(500, delayMillis = 300)), exit = fadeOut(tween(300))) {
                val step = shownStep
                val species = state.species
                if (step != null && species != null) GuideOverlay(
                    step, species, state.shards, light = { light },
                    onNext = {
                        state.showGuide(Guide.entries.getOrNull(step.ordinal + 1))
                        // Fini : on retrouve le compagnon, en haut de l'accueil.
                        if (step.last) scope.launch { scrolls[step.tab].animateScrollTo(0, tween(900, easing = glide)) }
                    },
                    onSkip = { state.showGuide(null) },
                    onCardHeight = { guideCard = it },
                )
            }
        }
        FluidNav(
            navItems, active = pager.targetPage,
            // Pendant le guide, un onglet mène à son étape ; le Profil, qui n'en a pas, le termine.
            onPick = { i ->
                val step = if (state.guide != null) Guide.forTab(i) else null
                if (state.guide != null) state.showGuide(step)
                if (step == null) goTo(i)
            },
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { navHeight = it.height },
        )
    }
}

@Composable
private fun DarkStatusIcons(dark: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    // Rien à défaire en partant : l'écran suivant (accueil ou onglets) pose son propre réglage.
    LaunchedEffect(window, dark) { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = dark }
}

private fun pageOffset(pager: PagerState, page: Int): Float =
    (pager.currentPage - page) + pager.currentPageOffsetFraction
