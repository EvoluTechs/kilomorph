package com.evolutechs.kilomorph.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Cosmetic
import com.evolutechs.kilomorph.data.CosmeticSlot
import com.evolutechs.kilomorph.data.Cosmetics
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.GuideSpot
import com.evolutechs.kilomorph.ui.components.guideSpot
import com.evolutechs.kilomorph.data.Outfit
import com.evolutechs.kilomorph.data.ShopFront
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.ConfettiLayer
import com.evolutechs.kilomorph.ui.components.Good
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.LocalNavSpace
import com.evolutechs.kilomorph.ui.components.OutfitRow
import com.evolutechs.kilomorph.ui.components.PassSection
import com.evolutechs.kilomorph.ui.components.PriceTag
import com.evolutechs.kilomorph.ui.components.ProgressBar
import com.evolutechs.kilomorph.ui.components.PromoCodeCard
import com.evolutechs.kilomorph.ui.components.ShardBadge
import com.evolutechs.kilomorph.ui.components.ShopWindow
import com.evolutechs.kilomorph.ui.components.Stall
import com.evolutechs.kilomorph.ui.components.buzz
import com.evolutechs.kilomorph.ui.components.keepSwipesInside
import com.evolutechs.kilomorph.ui.components.rememberConfetti
import com.evolutechs.kilomorph.ui.components.skyHeader
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CosmeticSlot.placed: Boolean get() = this == CosmeticSlot.ILE || this == CosmeticSlot.DECO
private val CosmeticSlot.wornLabel: String get() = if (placed) "En place" else if (this == CosmeticSlot.CHAPEAU) "Porté" else "Avec toi"
private val CosmeticSlot.wearLabel: String get() = if (placed) "Installer" else if (this == CosmeticSlot.CHAPEAU) "Porter" else "Choisir"

/** Une étape de la visite : vitrine, tenues, un étal (compagnons si [slot] est null), Club. */
private class Stop(val label: String, val color: Color, val slot: CosmeticSlot? = null, val stall: Boolean = false)

private val stops = listOf(
    Stop("Vitrine", Km.Lime),
    Stop("Tenues", Color(0xFFC08CFF)),
    Stop(CosmeticSlot.FAMILIER.label, Color(0xFFFF9A70), CosmeticSlot.FAMILIER, true),
    Stop(CosmeticSlot.CHAPEAU.label, Color(0xFFFF6FA8), CosmeticSlot.CHAPEAU, true),
    Stop(CosmeticSlot.DECO.label, Color(0xFF6CCBF2), CosmeticSlot.DECO, true),
    Stop("Compagnons", Color(0xFFA6DB3C), null, true),
    Stop(CosmeticSlot.ILE.label, Color(0xFF5FE0B0), CosmeticSlot.ILE, true),
    Stop(CosmeticSlot.EMOTE.label, Color(0xFFFFC94A), CosmeticSlot.EMOTE, true),
    Stop("Club", Km.Orange),
)

/** Ce que montre le plateau sous la scène. */
private sealed interface Focus {
    data object None : Focus
    data class Item(val c: Cosmetic) : Focus
    data class Buddy(val s: Species) : Focus
    data class Whole(val name: String, val pitch: String, val items: List<Cosmetic>) : Focus
}

/**
 * Boutique en marché : la scène 3D reste en haut et le compagnon essaie tout de suite ce qu'on
 * touche ; dessous, on se promène de la vitrine du jour aux étals.
 */
@Composable
fun ShopScreen(state: AppState, goTo: (Int) -> Unit) {
    val species = state.species ?: return
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val confetti = rememberConfetti()
    val day = remember { ShopFront.today() }
    var trying by remember { mutableStateOf<Map<CosmeticSlot, Cosmetic>>(emptyMap()) }
    var focus by remember { mutableStateOf<Focus>(Focus.None) }
    var cheer by remember { mutableIntStateOf(0) }
    var rolls by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Set<CosmeticSlot?>>(emptySet()) }

    // Rayon demandé à l'ouverture : on y va, déplié.
    LaunchedEffect(Unit) {
        val asked = state.shopSlot ?: return@LaunchedEffect
        state.shopSlot = null
        val i = stops.indexOfFirst { it.slot?.name == asked }
        if (i >= 0) { open = open + stops[i].slot; list.scrollToItem(i) }
    }

    fun clear() { trying = emptyMap(); focus = Focus.None }

    fun pick(g: Good) {
        view.buzz(false)
        val c = g.cosmetic
        if (c != null) {
            if (focus == Focus.Item(c)) {
                trying = trying - c.slot
                focus = Focus.None
            } else {
                trying = trying + (c.slot to c)
                focus = Focus.Item(c)
                cheer++
            }
        } else {
            focus = if (focus == Focus.Buddy(g.species!!)) Focus.None else Focus.Buddy(g.species)
        }
    }

    fun wear(name: String, pitch: String, items: List<Cosmetic>) {
        trying = items.associateBy { it.slot }
        focus = Focus.Whole(name, pitch, items)
        cheer++
    }

    fun party() {
        view.buzz(true)
        cheer++
        confetti.burst(0.5f, 0.32f, count = 110, spreadDeg = 160f, power = 0.75f)
    }

    fun tag(g: Good): PriceTag {
        val c = g.cosmetic
        if (c != null) {
            val worn = state.equipped[c.slot] == c.id && state.owns(c)
            return PriceTag(
                when { worn -> c.slot.wornLabel; c.pass -> c.source; state.owns(c) -> "Acquis"; else -> "${Fmt.int(c.price)} éclats" },
                state.owns(c), worn,
            )
        }
        val s = g.species!!
        val own = state.ownsSpecies(s)
        return PriceTag(when { s == species -> "Choisi"; s.free -> "Gratuit"; own -> if (s.seasonal) "Gagné" else "Adopté"; s.seasonal -> s.source; else -> "${Fmt.int(s.price)} éclats" }, own, s == species)
    }

    fun selected(g: Good): Boolean = g.cosmetic?.let { trying[it.slot] == it } ?: (focus == Focus.Buddy(g.species!!))

    val stalls = remember {
        stops.filter { it.stall }.associate { s ->
            s.slot to if (s.slot == null) Species.entries.sortedBy { it.seasonal }.map { Good(species = it) }
            else Cosmetics.all.filter { it.slot == s.slot }.sortedWith(compareBy({ it.pass }, { it.price })).map { Good(cosmetic = it) }
        }
    }
    val window = remember(day) { ShopFront.window(day).map { Good(cosmetic = it) } }
    val outfits = remember(day) { ShopFront.outfits(day) }
    val (hiddenPet, hiddenAt) = remember(day) { ShopFront.hidden(day) }
    val found = state.hiddenFoundDay == day

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            val narrow = maxWidth < 390.dp
            val stageHeight = (maxHeight * 0.28f).coerceIn(140.dp, 250.dp)
            Column(Modifier.fillMaxSize()) {
                val f = focus
                val buddy = (f as? Focus.Buddy)?.s
                Box(Modifier.fillMaxWidth().height(stageHeight)) {
                    val glow by animateColorAsState(
                        when (f) {
                            is Focus.Item -> f.c.rarity.color
                            is Focus.Buddy -> f.s.accent
                            is Focus.Whole -> f.items.maxOf { it.rarity }.color
                            Focus.None -> Color.White
                        },
                        tween(450), label = "projecteur",
                    )
                    Spotlight(glow)
                    Companion3D(
                        buddy ?: species, this@BoxWithConstraints.maxWidth, height = stageHeight,
                        look = state.lookWith(trying.values), cheer = cheer,
                    )
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Boutique", style = MaterialTheme.typography.headlineMedium.merge(skyHeader()), modifier = Modifier.weight(1f))
                        val shards by animateIntAsState(state.shards, tween(900), label = "éclats")
                        ShardBadge("${Fmt.int(shards)} éclats", Modifier.guideSpot(GuideSpot.SHARDS))
                    }
                    if (trying.isNotEmpty() || buddy != null) StageButton("Tout enlever", Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 58.dp)) { clear() }
                    val turn by animateFloatAsState(rolls * 360f, tween(700), label = "dé")
                    StageButton("Surprends-moi", iconOnly = narrow, modifier = Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = 58.dp), dice = { turn }) {
                        rolls++
                        view.buzz(false)
                        scope.launch {
                            delay(450)
                            wear("Tenue surprise", "Tirée au sort, rien que pour l’essayer", ShopFront.surprise())
                        }
                    }
                }

                Tray(
                    f, state, species,
                    onBuy = { c -> if (state.buy(c)) { trying = trying - c.slot; party() } },
                    onWear = { c -> state.equip(c); trying = trying - c.slot; view.buzz(true); cheer++ },
                    onRemove = { c -> state.unequip(c.slot); trying = trying - c.slot; focus = Focus.None },
                    onAdopt = { s -> if (state.buySpecies(s)) party() },
                    onChoose = { s -> state.chooseSpecies(s); view.buzz(true); cheer++ },
                    onTakeAll = { items -> if (state.buyAll(items)) { trying = emptyMap(); party() } },
                    onEarn = { goTo(1) },
                )

                val here by remember {
                    derivedStateOf {
                        val info = list.layoutInfo
                        val mid = info.viewportStartOffset + (info.viewportEndOffset - info.viewportStartOffset) / 3
                        if (list.canScrollBackward && !list.canScrollForward) stops.size - 1
                        else (info.visibleItemsInfo.lastOrNull { it.offset <= mid }?.index ?: 0).coerceAtMost(stops.size - 1)
                    }
                }
                StopRow(here) { i -> scope.launch { list.animateScrollToItem(i) } }

                LazyColumn(
                    state = list,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp + LocalNavSpace.current),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "vitrine") {
                        ShopWindow(
                            window, species, ::selected, ::tag,
                            if (found) "Elle change à minuit. Tu as trouvé le familier caché : reviens demain !"
                            else "Elle change à minuit. Un familier se cache derrière un étal : le trouveras-tu ?",
                            ::pick,
                        )
                    }
                    item(key = "tenues") {
                        OutfitRow(
                            outfits, species,
                            selected = { o -> (focus as? Focus.Whole)?.name == o.name },
                            price = { o -> state.priceOf(o.items).let { if (it == 0) "Tout est à toi" else "${Fmt.int(it)} éclats" } },
                        ) { o: Outfit ->
                            view.buzz(false)
                            if ((focus as? Focus.Whole)?.name == o.name) clear() else wear(o.name, o.pitch, o.items)
                        }
                    }
                    stops.filter { it.stall }.forEach { s ->
                        item(key = "etal_" + s.label) {
                            Stall(
                                s.label,
                                s.slot?.hint ?: "Chacun a sa démarche et son île. Tes jauges de forme te suivent quand tu en changes.",
                                s.color, stalls.getValue(s.slot), species, ::selected, ::tag,
                                expanded = s.slot in open,
                                onExpand = { open = if (s.slot in open) open - s.slot else open + s.slot },
                                onPick = ::pick,
                                hidden = hiddenPet.takeIf { !found && s.slot == hiddenAt },
                                onFound = {
                                    state.findHidden(day)
                                    trying = trying + (hiddenPet.slot to hiddenPet)
                                    focus = Focus.Whole("Trouvé !", "${hiddenPet.name} : c’était le familier caché du jour", listOf(hiddenPet))
                                    party()
                                },
                            )
                        }
                    }
                    item(key = "passe") { PassSection(state) }
                    // Codes promo : les mêmes que dans le Profil, pour gagner des éclats sans quitter la boutique.
                    item(key = "codes") { PromoCodeCard(state) }
                }
            }
        }
        ConfettiLayer(confetti)
    }
}

/** Faisceau de projecteur derrière le compagnon, de la couleur de ce qu'il essaie. */
@Composable
private fun Spotlight(color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val beam = Path().apply { moveTo(w * 0.44f, 0f); lineTo(w * 0.56f, 0f); lineTo(w * 0.82f, h * 0.86f); lineTo(w * 0.18f, h * 0.86f); close() }
        drawPath(beam, Brush.verticalGradient(0f to Color.Transparent, 0.3f to color.copy(alpha = 0.3f), 1f to color.copy(alpha = 0.06f)))
        drawOval(color.copy(alpha = 0.16f), Offset(w * 0.18f, h * 0.76f), Size(w * 0.64f, h * 0.2f))
    }
}

@Composable
private fun StageButton(text: String, modifier: Modifier = Modifier, dice: (() -> Float)? = null, iconOnly: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Km.Glass)
            .border(1.dp, if (dice != null) Km.Lime else Km.Line2, RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (iconOnly) contentDescription = text }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dice != null) Canvas(Modifier.size(18.dp).graphicsLayer { rotationZ = dice() }) {
            drawRoundRect(Km.Lime, cornerRadius = CornerRadius(size.width * 0.24f))
            listOf(0.27f to 0.27f, 0.73f to 0.27f, 0.5f to 0.5f, 0.27f to 0.73f, 0.73f to 0.73f).forEach { (x, y) ->
                drawCircle(Km.Bg, size.width * 0.095f, Offset(size.width * x, size.height * y))
            }
        }
        if (!iconOnly) Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** Repères de la visite : l'étal affiché est allumé, un toucher y emmène. */
@Composable
private fun StopRow(here: Int, onGo: (Int) -> Unit) {
    val row = rememberLazyListState()
    LaunchedEffect(here) { row.animateScrollToItem((here - 1).coerceAtLeast(0)) }
    LazyRow(
        state = row,
        modifier = Modifier.fillMaxWidth().keepSwipesInside(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(stops) { i, s ->
            val on = i == here
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .selectable(selected = on, role = Role.Tab) { onGo(i) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val bg by animateColorAsState(if (on) s.color else Km.Glass, tween(250), label = "repère")
                Text(
                    s.label,
                    style = MaterialTheme.typography.titleSmall.copy(color = if (on) Km.Bg else Km.Text),
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** Plateau sous la scène : ce qui est essayé, et le bouton pour l'emporter (hauteur constante). */
@Composable
private fun Tray(
    focus: Focus,
    state: AppState,
    species: Species,
    onBuy: (Cosmetic) -> Unit,
    onWear: (Cosmetic) -> Unit,
    onRemove: (Cosmetic) -> Unit,
    onAdopt: (Species) -> Unit,
    onChoose: (Species) -> Unit,
    onTakeAll: (List<Cosmetic>) -> Unit,
    onEarn: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Km.Card).heightIn(min = 76.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedContent(
            focus,
            transitionSpec = { (slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(260))) togetherWith (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(160))) },
            label = "plateau",
        ) { f ->
            when (f) {
                Focus.None -> Text(
                    "Touche un objet : ${species.label} l’essaie tout de suite. Purement décoratif, aucun avantage en jeu.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
                is Focus.Item -> {
                    val c = f.c
                    val worn = state.equipped[c.slot] == c.id && state.owns(c)
                    // Ne s'achète pas : le bouton mène là où il se gagne.
                    if (c.pass && !state.owns(c)) Offer(
                        "${c.rarity.label} · ${c.source}", c.rarity.color, c.name,
                        if (c.trophy) "Se gagne au bout d’une Expédition" else "Se gagne avec le Kilomorph Club",
                        price = 0, shards = state.shards, action = "Voir", onEarn = onEarn,
                    ) { if (c.trophy) state.expeditionsOpen = true else state.clubOpen = true }
                    else Offer(
                        c.rarity.label + (if (c.pass) " · ${c.source}" else ""), c.rarity.color, c.name, null,
                        price = if (state.owns(c)) 0 else c.price, shards = state.shards,
                        action = when { worn -> "Retirer"; state.owns(c) -> c.slot.wearLabel; else -> "Acheter" }, quiet = worn, onEarn = onEarn,
                    ) { if (worn) onRemove(c) else if (state.owns(c)) onWear(c) else onBuy(c) }
                }
                is Focus.Buddy -> {
                    val s = f.s
                    // Ne s'achète pas : le bouton mène à la route de saison.
                    if (s.seasonal && !state.ownsSpecies(s)) Offer(
                        "Compagnon de saison · ${s.element}", s.accent, s.label, "Se gagne en courant, au bout de la ${s.source.replaceFirstChar { it.lowercase() }}",
                        price = 0, shards = state.shards, action = "Voir la route", onEarn = onEarn,
                    ) { state.openSeason = true; onEarn() }
                    else Offer(
                        s.element, s.accent, s.label, s.description,
                        price = if (state.ownsSpecies(s)) 0 else s.price, shards = state.shards,
                        done = "Avec toi", action = when { s == species -> null; state.ownsSpecies(s) -> "Choisir"; else -> "Adopter" }, onEarn = onEarn,
                    ) { if (state.ownsSpecies(s)) onChoose(s) else onAdopt(s) }
                }
                is Focus.Whole -> {
                    val cost = state.priceOf(f.items)
                    val worn = f.items.all { state.equipped[it.slot] == it.id && state.owns(it) }
                    Offer(
                        if (f.items.size > 1) "${f.items.size} objets" else f.items.first().rarity.label,
                        f.items.maxOf { it.rarity }.color, f.name, f.pitch,
                        price = cost, shards = state.shards,
                        done = if (f.items.size > 1) "Tenue portée" else f.items.first().slot.wornLabel, action = when { worn -> null; cost == 0 -> "Porter"; f.items.size > 1 -> "Tout prendre"; else -> "Acheter" }, onEarn = onEarn,
                    ) { onTakeAll(f.items) }
                }
            }
        }
    }
}

/** Une offre du plateau. Sans assez d'éclats, la jauge montre ce qui manque et mène aux défis. */
@Composable
private fun Offer(
    kind: String,
    color: Color,
    name: String,
    note: String?,
    price: Int,
    shards: Int,
    action: String?,
    quiet: Boolean = false,
    /** Affiché à la place du bouton quand il n'y a plus rien à faire. */
    done: String = "",
    onEarn: () -> Unit,
    onAction: () -> Unit,
) {
    val short = price - shards
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(kind, style = MaterialTheme.typography.labelSmall.copy(color = color), maxLines = 1)
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (short > 0) {
                Text("Encore ${Fmt.int(short)} éclats à gagner", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                ProgressBar(shards / price.toFloat(), "$shards éclats sur $price", height = 5.dp, color = color)
            } else if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (action == null) {
            Text(done, style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
        } else {
            val solid = short <= 0 && !quiet
            Column(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (solid) Km.Lime else Km.Card2)
                    .border(1.dp, if (solid) Km.Lime else Km.Line2, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = if (short > 0) onEarn else onAction)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val ink = if (solid) Km.Bg else Km.Text
                Text(if (short > 0) "Voir les défis" else action, style = MaterialTheme.typography.titleSmall.copy(color = ink))
                if (price > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Shard, null, Modifier.size(11.dp), tint = ink)
                    Text(Fmt.int(price), style = MaterialTheme.typography.labelMedium.copy(color = ink))
                }
            }
        }
    }
}
