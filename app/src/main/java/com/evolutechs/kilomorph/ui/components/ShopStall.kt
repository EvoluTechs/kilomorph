package com.evolutechs.kilomorph.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Cosmetic
import com.evolutechs.kilomorph.data.Outfit
import com.evolutechs.kilomorph.data.Rarity
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Un article d'étal : un cosmétique ou un compagnon. */
class Good(val cosmetic: Cosmetic? = null, val species: Species? = null) {
    val key: String get() = cosmetic?.id ?: ("sp_" + species!!.id)
    val name: String get() = cosmetic?.name ?: species!!.label
    val kind: String get() = cosmetic?.rarity?.label ?: species!!.element
    val color: Color get() = cosmetic?.rarity?.color ?: species!!.accent
    val legendary: Boolean get() = cosmetic?.rarity == Rarity.LEGENDAIRE
}

/** Étiquette d'un article : prix à payer, ou état s'il est déjà possédé. */
class PriceTag(val text: String, val owned: Boolean, val worn: Boolean = false)

/** Vrai tant qu'un doigt est posé sur une rangée : le carrousel des onglets ne bouge pas. */
val LocalSwipeHold = staticCompositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/** Au bout d'un étal, le glissement s'arrête là au lieu de changer d'onglet. */
private object StayInRow : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = Velocity(available.x, 0f)
}

/** Garde pour la rangée tous les glissements horizontaux faits sur elle, même arrivée au bout. */
@Composable
fun Modifier.keepSwipesInside(): Modifier {
    val hold = LocalSwipeHold.current
    return nestedScroll(StayInRow).pointerInput(hold) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            hold.value = true
            try {
                do { val e = awaitPointerEvent(PointerEventPass.Initial) } while (e.changes.any { it.pressed })
            } finally {
                hold.value = false
            }
        }
    }
}

/** Distance parcourue par une rangée d'articles, en pixels (approchée : articles de même largeur). */
private fun LazyListState.travelled(): Float {
    val w = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
    return firstVisibleItemIndex * w.toFloat() + firstVisibleItemScrollOffset
}

/** Auvent rayé à festons ; il ondule quand on fait défiler les articles de l'étal. */
@Composable
private fun Awning(color: Color, travelled: () -> Float, modifier: Modifier = Modifier) {
    val pale = lerp(color, Color.White, 0.78f)
    val dark = lerp(color, Color.Black, 0.22f)
    Canvas(modifier.fillMaxWidth().height(34.dp)) {
        val n = 11
        val w = size.width / n
        val top = 5.dp.toPx()
        val straight = 16.dp.toPx()
        val drop = 9.dp.toPx()
        val move = travelled() / 46.dp.toPx()
        for (i in 0 until n) {
            val c = if (i % 2 == 0) color else pale
            val sway = sin(move + i * 0.8f) * 2.5.dp.toPx() * (if (move == 0f) 0f else 1f)
            val x = i * w
            val p = Path().apply {
                moveTo(x, top)
                lineTo(x + w, top)
                lineTo(x + w, straight)
                cubicTo(x + w + sway, straight + drop * 1.35f, x + sway, straight + drop * 1.35f, x, straight)
                close()
            }
            drawPath(p, Brush.verticalGradient(listOf(c, lerp(c, Color.Black, 0.2f)), startY = top, endY = straight + drop))
        }
        // Barre qui tient la toile.
        drawRoundRect(dark, Offset.Zero, Size(size.width, top + 2.dp.toPx()), CornerRadius(4.dp.toPx()))
    }
}

/**
 * Un étal du marché : auvent, enseigne avec l'avancement de la collection, puis les articles à
 * faire défiler (ou tous à la fois avec « Tout voir »).
 */
@Composable
fun Stall(
    title: String,
    hint: String,
    color: Color,
    goods: List<Good>,
    wearer: Species,
    selected: (Good) -> Boolean,
    tag: (Good) -> PriceTag,
    expanded: Boolean,
    onExpand: () -> Unit,
    onPick: (Good) -> Unit,
    modifier: Modifier = Modifier,
    /** Familier caché derrière l'auvent (null : personne). */
    hidden: Cosmetic? = null,
    onFound: () -> Unit = {},
) {
    val row = rememberLazyListState()
    val owned = goods.count { tag(it).owned }
    Box(modifier.fillMaxWidth()) {
        if (hidden != null) Peeker(hidden, wearer, onFound, Modifier.align(Alignment.TopEnd).padding(end = 34.dp))
        // Place au-dessus de l'auvent pour le familier caché.
        val room by animateDpAsState(if (hidden != null) 32.dp else 2.dp, label = "cachette")
        Box(Modifier.fillMaxWidth().padding(top = room)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                    .background(Brush.verticalGradient(listOf(lerp(Km.Card, color, 0.16f), Km.Card)))
                    .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                    .padding(top = 28.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (owned == goods.size) "Collection complète !" else "$owned sur ${goods.size} dans ta collection",
                            style = MaterialTheme.typography.labelMedium.copy(color = if (owned == goods.size) Rarity.LEGENDAIRE.color else color),
                        )
                    }
                    Box(
                        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onExpand).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (expanded) "Replier" else "Tout voir", style = MaterialTheme.typography.titleSmall.copy(color = color)) }
                }
                if (expanded) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 14.dp))
                    goods.chunked(3).forEach { line ->
                        Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            line.forEach { g -> GoodTile(g, wearer, selected(g), tag(g), Modifier.weight(1f)) { onPick(g) } }
                            repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                } else {
                    LazyRow(
                        state = row,
                        modifier = Modifier.keepSwipesInside(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(goods, key = { _, g -> g.key }) { i, g ->
                            GoodTile(g, wearer, selected(g), tag(g), Modifier.width(112.dp).shelfTilt(row, i)) { onPick(g) }
                        }
                    }
                }
            }
            Awning(color, { row.travelled() })
        }
    }
}

/** Les articles se penchent et rapetissent un peu en arrivant aux bords de l'étal. */
private fun Modifier.shelfTilt(row: LazyListState, index: Int): Modifier = graphicsLayer {
    val info = row.layoutInfo
    val it = info.visibleItemsInfo.firstOrNull { v -> v.index == index } ?: return@graphicsLayer
    val left = info.viewportStartOffset
    val right = info.viewportEndOffset
    // Part de l'article sortie à gauche (< 0) ou à droite (> 0).
    val out = when {
        it.offset < left -> -((left - it.offset).toFloat() / it.size)
        it.offset + it.size > right -> (it.offset + it.size - right).toFloat() / it.size
        else -> 0f
    }.coerceIn(-1f, 1f)
    val s = 1f - 0.16f * abs(out)
    scaleX = s; scaleY = s
    rotationZ = out * 5f
}

/** Un article : visuel sur son halo de rareté, nom, et étiquette de prix. */
@Composable
fun GoodTile(g: Good, wearer: Species, selected: Boolean, tag: PriceTag, modifier: Modifier = Modifier, beam: (() -> Float)? = null, onClick: () -> Unit) {
    val lift by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow), label = "article")
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(Km.Card2, g.color, if (selected) 0.34f else 0.14f), Km.Card2)))
            .drawBehind {
                // Faisceau du projecteur de la vitrine, de la couleur de la rareté.
                if (beam != null) {
                    val end = size.height * 0.6f
                    val cone = Path().apply { moveTo(size.width * 0.4f, 0f); lineTo(size.width * 0.6f, 0f); lineTo(size.width, end); lineTo(0f, end); close() }
                    drawPath(cone, Brush.verticalGradient(listOf(g.color.copy(alpha = 0.5f * beam()), Color.Transparent), endY = end))
                }
            }
            .border(2.dp, if (selected) g.color else g.color.copy(alpha = 0.18f), shape)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (g.legendary) Rays(g.color, Modifier.size(78.dp))
            val image = Modifier.graphicsLayer {
                val s = 1f + 0.14f * lift
                scaleX = s; scaleY = s
                translationY = -4.dp.toPx() * lift
            }
            val c = g.cosmetic
            if (c != null) CosmeticImage(c, wearer, image, 78.dp) else CompanionStill(g.species!!, bob = selected, modifier = image.size(78.dp))
        }
        Text(
            g.name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(g.kind, style = MaterialTheme.typography.labelSmall.copy(color = g.color), maxLines = 1)
        Text(
            tag.text,
            style = MaterialTheme.typography.labelMedium.copy(color = if (tag.worn) Km.Bg else if (tag.owned) Km.Muted else Km.Text),
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (tag.worn) Km.Lime else Km.Bg.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Rayons qui tournent lentement derrière un objet légendaire. */
@Composable
private fun Rays(color: Color, modifier: Modifier) {
    val turn by rememberInfiniteTransition(label = "rayons").animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "tour")
    Canvas(modifier.graphicsLayer { rotationZ = turn }) {
        val brush = Brush.radialGradient(listOf(color.copy(alpha = 0.42f), Color.Transparent), center, size.minDimension / 2f)
        for (i in 0 until 8) drawArc(brush, i * 45f, 20f, true)
    }
}

/** Familier qui dépasse de l'auvent et se cache par moments ; le toucher, c'est le trouver. */
@Composable
private fun Peeker(pet: Cosmetic, wearer: Species, onFound: () -> Unit, modifier: Modifier) {
    val up = remember { Animatable(1f) }
    LaunchedEffect(pet) {
        while (true) {
            up.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
            delay(3200)
            up.animateTo(0.75f, tween(260))
            delay(1400)
        }
    }
    Box(
        modifier
            .size(52.dp)
            .semantics { contentDescription = "Familier caché : ${pet.name}" }
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onFound),
    ) {
        CosmeticImage(pet, wearer, Modifier.graphicsLayer { translationY = up.value * 34.dp.toPx() }, 48.dp)
    }
}

/** Vitrine du jour : les objets sous un projecteur, sur un présentoir. */
@Composable
fun ShopWindow(goods: List<Good>, wearer: Species, selected: (Good) -> Boolean, tag: (Good) -> PriceTag, note: String, onPick: (Good) -> Unit) {
    val glow by rememberInfiniteTransition(label = "vitrine").animateFloat(0.65f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "projecteur")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Km.Card)
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("La vitrine du jour", style = MaterialTheme.typography.titleLarge)
            Text(note, style = MaterialTheme.typography.bodySmall)
        }
        LazyRow(
            Modifier.keepSwipesInside(),
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(goods, key = { _, g -> g.key }) { _, g ->
                GoodTile(g, wearer, selected(g), tag(g), Modifier.width(124.dp), beam = { glow }) { onPick(g) }
            }
        }
    }
}

/** Tenues complètes : quatre visuels réunis sur une carte, essayés d'un seul geste. */
@Composable
fun OutfitRow(outfits: List<Outfit>, wearer: Species, selected: (Outfit) -> Boolean, price: (Outfit) -> String, onPick: (Outfit) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Tenues complètes", style = MaterialTheme.typography.titleLarge)
            Text("Un geste, et tout change : chapeau, familier, décor et île.", style = MaterialTheme.typography.bodySmall)
        }
        LazyRow(Modifier.keepSwipesInside(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(outfits, key = { _, o -> o.name }) { _, o ->
                val sel = selected(o)
                val tone = o.items.maxOf { it.rarity }.color
                val pop by animateFloatAsState(if (sel) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow), label = "tenue")
                Column(
                    Modifier
                        .width(196.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(lerp(Km.Card, o.items.last().swatch, 0.42f), Km.Card)))
                        .border(2.dp, if (sel) tone else Color.Transparent, RoundedCornerShape(18.dp))
                        .selectable(selected = sel, role = Role.Button) { onPick(o) }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Les objets se chevauchent en éventail, et s'écartent quand la tenue est choisie.
                    Box(Modifier.fillMaxWidth().height(66.dp)) {
                        o.items.forEachIndexed { i, c ->
                            CosmeticImage(
                                c, wearer,
                                Modifier.offset(x = (i * 37).dp).graphicsLayer {
                                    rotationZ = (i - 1.5f) * 7f * pop
                                    translationY = -sin(i / 3f * PI.toFloat()) * 7.dp.toPx() * pop
                                },
                                62.dp,
                            )
                        }
                    }
                    Text(o.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(o.pitch, style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2)
                    Text(price(o), style = MaterialTheme.typography.labelMedium.copy(color = Km.Text))
                }
            }
        }
    }
}
