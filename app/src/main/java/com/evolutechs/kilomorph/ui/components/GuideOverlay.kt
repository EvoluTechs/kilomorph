package com.evolutechs.kilomorph.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.evolutechs.kilomorph.data.Guide
import com.evolutechs.kilomorph.data.GuideSpot
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.theme.Km

/** Où se trouvent, à l'écran, les éléments que le guide met en lumière. */
class GuideSpots {
    private val places = mutableMapOf<GuideSpot, LayoutCoordinates>()

    fun place(spot: GuideSpot, at: LayoutCoordinates) { places[spot] = at }

    /** Cadre de [spot] dans la fenêtre, même en partie hors de l'écran ; null s'il n'est pas affiché. */
    fun rect(spot: GuideSpot): Rect? = places[spot]?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }
}

val LocalGuideSpots = staticCompositionLocalOf<GuideSpots?> { null }

/** Repère l'élément que l'étape [spot] du guide mettra en lumière. */
@Composable
fun Modifier.guideSpot(spot: GuideSpot): Modifier {
    val spots = LocalGuideSpots.current ?: return this
    return onGloballyPositioned { spots.place(spot, it) }
}

/**
 * Voile du guide : tout s'assombrit sauf l'élément présenté ([light], null pendant un changement
 * d'écran), et le compagnon parle dans une carte posée au-dessus de la barre du bas.
 */
@Composable
fun GuideOverlay(
    step: Guide,
    species: Species,
    shards: Int,
    light: () -> Rect?,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onCardHeight: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glow by animateFloatAsState(if (light() != null) 1f else 0f, tween(300), label = "lumière")
    // Dernier cadre éclairé : il s'éteint sur place quand on change d'écran.
    val last = remember { arrayOfNulls<Rect>(1) }
    light()?.let { last[0] = it }
    Box(
        modifier
            .fillMaxSize()
            // Les touchers ne traversent pas vers l'écran présenté.
            .pointerInput(Unit) { detectTapGestures { } }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                drawRect(Km.Nav.copy(alpha = 0.7f))
                val r = (light() ?: last[0])?.inflate(6.dp.toPx()) ?: return@drawBehind
                val corner = CornerRadius(20.dp.toPx())
                drawRoundRect(Color.Black, r.topLeft, r.size, corner, alpha = glow, blendMode = BlendMode.DstOut)
                drawRoundRect(Km.Lime, r.topLeft, r.size, corner, Stroke(2.dp.toPx()), alpha = glow)
            },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { onCardHeight(it.height) }
                .padding(start = 16.dp, end = 16.dp, bottom = LocalNavSpace.current + 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Km.Card)
                .border(1.dp, Km.Line2, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Km.Selected), contentAlignment = Alignment.Center) {
                    CompanionStill(species, bob = true, modifier = Modifier.size(60.dp))
                }
                AnimatedContent(
                    step,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    transitionSpec = { fadeIn(tween(250, delayMillis = 120)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) { _, _ -> snap() } },
                    label = "étape du guide",
                ) { s ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.title, style = MaterialTheme.typography.titleLarge)
                        Text(s.text(shards), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${step.ordinal + 1} sur ${Guide.entries.size}", style = MaterialTheme.typography.labelMedium.copy(color = Km.Muted), modifier = Modifier.weight(1f))
                if (!step.last) Box(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onSkip).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Passer", style = MaterialTheme.typography.titleSmall.copy(color = Km.Muted)) }
                PrimaryButton(if (step.last) "C’est parti !" else "Suivant", Modifier.weight(1.3f), onClick = onNext)
            }
        }
    }
}
