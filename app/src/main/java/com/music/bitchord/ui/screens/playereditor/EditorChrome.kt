package com.music.bitchord.ui.screens.playereditor

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

internal val EditorOffTrack = Color.White.copy(alpha = 0.22f)

/** The rows' group on a sheet: a solid step up from the sheet, so text on it reads as on any of the app's cards. */
internal val RowGroup = Color(0xFF1F1F23)
internal val Stage = Color(0xFF0B0B0D)
private val PanelColor = Color(0xFF151518)

/** The editor is a stage and stays dark whatever the app's theme is: the same scheme with the dark values. */
@Composable
internal fun editorColorScheme(base: androidx.compose.material3.ColorScheme) = base.copy(
    background = PanelColor,
    surface = PanelColor,
    surfaceVariant = Color.White.copy(alpha = 0.08f),
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = 0.6f),
    outline = Color.White.copy(alpha = 0.18f),
    primary = Color.White,
)

private fun <T> motion(reduce: Boolean) = if (reduce) snap<T>() else spring(dampingRatio = 1f, stiffness = 300f)

// ---- The screen selector ----

/**
 * Two small words in capitals, the one shown lit and a dot under it that slides to the other on a spring. Deliberately
 * nothing like the app's pill: this is a mode of the editor, not a setting.
 */
@Composable
internal fun ScreenSelector(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, reduce: Boolean) {
    val centers = remember { mutableStateListOf(0f, 0f) }
    val dot = remember { Animatable(0f) }
    var placed by remember { mutableStateOf(false) }
    val target = centers[selected]
    LaunchedEffect(target, reduce) {
        if (target <= 0f) return@LaunchedEffect
        if (!placed || reduce) {
            dot.snapTo(target)
            placed = true
        } else {
            dot.animateTo(target, spring(dampingRatio = 1f, stiffness = 300f))
        }
    }
    Column(Modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            labels.forEachIndexed { i, label ->
                val alpha by animateFloatAsState(if (i == selected) 1f else 0.45f, motion(reduce), label = "selectorWord")
                Text(
                    text = label.uppercase(Locale.ROOT),
                    color = Color.White.copy(alpha = alpha),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) }
                        .padding(vertical = 6.dp)
                        .onGloballyPositioned { centers[i] = it.positionInParent().x + it.size.width / 2f },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp)) {
            Box(
                Modifier
                    .size(4.dp)
                    .graphicsLayer { translationX = dot.value - 2.dp.toPx() }
                    .background(Color.White, CircleShape),
            )
        }
    }
}

/** The round button and the pill on either side of it, which are the same thing: leave. */
@Composable
internal fun CloseButton(onClick: () -> Unit, description: String) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(SfIcons.Close, description, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun DonePill(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---- The options strip: one card at a time ----

/**
 * One option, as a card of the strip or a row of a panel: its glyph and title, then either a [control] at its end, or,
 * under the title, a [slider] or a [choice] of a few words.
 */
internal class OptionCard(
    val key: PlayerEditorOption?,
    val icon: ImageVector,
    val title: String,
    val subtitle: String? = null,
    val onClick: (() -> Unit)? = null,
    val slider: CardSlider? = null,
    val choice: (@Composable () -> Unit)? = null,
    val control: @Composable () -> Unit = {},
)

internal class CardSlider(val value: Int, val onValue: (Int) -> Unit)

@Composable
private fun mainCards(): List<OptionCard> {
    val keepScreenOn by AppSettings.keepScreenOn.collectAsStateWithLifecycle()
    val swipeCover by AppSettings.swipeCoverToSkip.collectAsStateWithLifecycle()
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val backgroundVideo by AppSettings.backgroundVideo.collectAsStateWithLifecycle()
    val canvasOverCellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    return buildList {
        add(
            OptionCard(
                PlayerEditorOption.KEEP_SCREEN_ON, SfIcons.EdSunMax, stringResource(R.string.keep_screen_on),
                stringResource(R.string.keep_screen_on_subtitle),
                onClick = { AppSettings.setKeepScreenOn(!keepScreenOn) },
            ) { IosSwitch(keepScreenOn, AppSettings::setKeepScreenOn, offTrack = EditorOffTrack) },
        )
        add(
            OptionCard(
                PlayerEditorOption.SWIPE_COVER, SfIcons.EdHandDraw, stringResource(R.string.swipe_cover_to_skip),
                stringResource(R.string.swipe_cover_to_skip_subtitle),
                onClick = { AppSettings.setSwipeCoverToSkip(!swipeCover) },
            ) { IosSwitch(swipeCover, AppSettings::setSwipeCoverToSkip, offTrack = EditorOffTrack) },
        )
        // A clip loops for as long as its track plays; nothing to ask while both kinds are off.
        if (animatedCanvas || backgroundVideo) {
            add(
                OptionCard(
                    PlayerEditorOption.CELLULAR, SfIcons.EdAntenna, stringResource(R.string.animated_cover_cellular),
                    onClick = { AppSettings.setCanvasOverCellular(!canvasOverCellular) },
                ) { IosSwitch(canvasOverCellular, AppSettings::setCanvasOverCellular, offTrack = EditorOffTrack) },
            )
        }
    }
}

@Composable
private fun lyricsCards(actions: EditorActions): List<OptionCard> {
    val syncedLyrics by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsBlur by AppSettings.lyricsBlur.collectAsStateWithLifecycle()
    val lyricsBlurAmount by AppSettings.lyricsBlurAmount.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val translationLanguage by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    val sourcesSubtitle = lyricsSources.sortedBy { it.ordinal }.joinToString(", ") { it.label }
        .ifEmpty { stringResource(R.string.no_lyrics_sources_enabled) }
    val translationSubtitle = if (translationLanguage.isBlank()) {
        stringResource(R.string.translation_language_subtitle)
    } else {
        translationLanguageName(translationLanguage, AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault())
    }
    return buildList {
        add(
            OptionCard(
                PlayerEditorOption.SYNCED_LYRICS, SfIcons.EdTextQuote, stringResource(R.string.synced_lyrics),
                onClick = { AppSettings.setSyncedLyrics(!syncedLyrics) },
            ) { IosSwitch(syncedLyrics, AppSettings::setSyncedLyrics, offTrack = EditorOffTrack) },
        )
        // Nothing to choose between while the feature is off.
        if (syncedLyrics) {
            add(
                OptionCard(
                    PlayerEditorOption.BLUR, SfIcons.EdDrop, stringResource(R.string.blur_unfocused_lyrics),
                    onClick = { AppSettings.setLyricsBlur(!lyricsBlur) },
                ) { IosSwitch(lyricsBlur, AppSettings::setLyricsBlur, offTrack = EditorOffTrack) },
            )
            // Only while there is a blur to strengthen; the preview answers the slider.
            if (lyricsBlur) {
                add(
                    OptionCard(
                        PlayerEditorOption.BLUR_AMOUNT, SfIcons.EdSliders, stringResource(R.string.lyrics_blur_amount),
                        slider = CardSlider(lyricsBlurAmount) { AppSettings.setLyricsBlurAmount(it) },
                    ),
                )
            }
            add(
                OptionCard(
                    PlayerEditorOption.LYRICS_SOURCES, SfIcons.EdTray, stringResource(R.string.lyrics_sources), sourcesSubtitle,
                    onClick = actions.onLyricsSources,
                ) { ChevronGlyph() },
            )
            add(
                OptionCard(
                    PlayerEditorOption.TRANSLATION, BitChordIcons.Translate, stringResource(R.string.translation_language), translationSubtitle,
                    onClick = actions.onTranslationLanguage,
                ) { ChevronGlyph() },
            )
        }
    }
}

@Composable
private fun ChevronGlyph() {
    Icon(SfIcons.ChevronRight, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
}

/** What the editor's bottom card holds: every option that is no part of the picture, for the screen being edited. */
@Composable
internal fun optionCards(lyrics: Boolean, actions: EditorActions): List<OptionCard> =
    if (lyrics) lyricsCards(actions) else mainCards()

/** How much of the stage the options sheet takes while it is down: its grabber, the first row, the fade under it. */
private val SheetBottom = Color(0xFF0E0E10)

/** The sheet's own colour, for a part's panel: near black, warmed a little from above by the cover. */
private fun sheetBrush(glow: Color) = Brush.verticalGradient(
    listOf(Color(0xFF111113).copy(alpha = 0.9f).compositeOver(glow.copy(alpha = 0.5f)).compositeOver(Color.Black), SheetBottom),
)

/** A card of the stack, front to back: the front one, then two that show only as edges behind it. */
private val CardFront = Color(0xFF26262B)
private val CardBack = listOf(Color(0xFF1D1D21), Color(0xFF161619))
private val StackStep = 8.dp
private val StackGap = 8.dp

/** How tall the stack is while it is down, for the page to keep the frame above it: one card and two edges. */
internal val StackCollapsedHeight = 76.dp + StackStep * 2

/**
 * The options that are no part of the picture, as a stack of cards at the foot of the stage: the first one whole, the
 * others behind it, narrower, showing only as edges and nothing of what they hold. A pull up (or a tap on the edges)
 * deals the stack out: each card rises to its place in the list, grows to its own size and shows its option, and the
 * list's title comes in above them; a pull down gathers them back. [progress] is 0 stacked and 1 dealt out.
 */
@Composable
internal fun BoxScope.OptionsStack(
    title: String,
    cards: List<OptionCard>,
    highlight: PlayerEditorOption?,
    bottomInset: Dp,
    reduce: Boolean,
    progress: Float,
    hidden: Boolean,
    onToggle: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (fraction: Float) -> Unit,
    onDragEnd: (towardsOpen: Boolean) -> Unit,
    onExpandedHeight: (Int) -> Unit,
) {
    if (cards.isEmpty()) return
    val p = progress.coerceIn(0f, 1f)
    val hideAlpha by animateFloatAsState(if (hidden) 0f else 1f, motion(reduce), label = "stackHidden")
    var range by remember { mutableIntStateOf(1) }
    var lit by remember(highlight) { mutableStateOf(highlight) }
    LaunchedEffect(highlight) {
        if (highlight != null) {
            delay(1800)
            lit = null
        }
    }
    Layout(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = bottomInset + 10.dp)
            .graphicsLayer { alpha = hideAlpha }
            .pointerInput(hidden) {
                if (hidden) return@pointerInput
                var last = 0f
                detectVerticalDragGestures(
                    onDragStart = { last = 0f; onDragStart() },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        last = amount
                        onDrag(-amount / range)
                    },
                    onDragEnd = { onDragEnd(if (last != 0f) last < 0f else progress >= 0.5f) },
                    onDragCancel = { onDragEnd(progress >= 0.5f) },
                )
            },
        content = {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 10.dp, bottom = 4.dp),
            )
            cards.forEachIndexed { i, card ->
                val shape = RoundedCornerShape(22.dp)
                val back = CardBack.getOrElse(i - 1) { CardBack.last() }
                val glow by animateFloatAsState(if (card.key != null && card.key == lit) 0.12f else 0f, motion(reduce), label = "stackLit")
                Box(
                    Modifier
                        .clip(shape)
                        .background(if (i == 0) CardFront else androidx.compose.ui.graphics.lerp(back, CardFront, p))
                        .border(1.dp, Color.White.copy(alpha = if (i == 0) 0.1f else 0.1f * (0.5f + 0.5f * p)), shape)
                        .drawBehind { drawRect(Color.White.copy(alpha = glow)) },
                ) {
                    // Behind the front card a card is only an edge: what it holds shows as it is dealt out, and it
                    // takes no touch until then.
                    Box(
                        Modifier
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            .graphicsLayer { alpha = if (i == 0) 1f else ((p - 0.3f) / 0.7f).coerceIn(0f, 1f) },
                    ) {
                        OptionCardView(card, reduce, plain = true)
                    }
                    if (i > 0 && p < 0.99f) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle),
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = Constraints(minWidth = width, maxWidth = width)
        val step = StackStep.roundToPx()
        val gap = StackGap.roundToPx()
        val titleP = measurables[0].measure(loose)
        val front = measurables[1].measure(loose)
        val n = measurables.size - 1
        // Each card's own height, then what it is drawn at: the front card's while stacked, its own once dealt out.
        val natural = measurables.drop(1).mapIndexed { i, m -> if (i == 0) front.height else m.maxIntrinsicHeight(width) }
        val placeables = measurables.drop(1).mapIndexed { i, m ->
            if (i == 0) front else {
                val h = (front.height + (natural[i] - front.height) * p).roundToInt().coerceAtLeast(1)
                m.measure(Constraints.fixed(width, h))
            }
        }
        val behind = minOf(n - 1, 2)
        val collapsedH = front.height + step * behind
        val titleBlock = titleP.height + gap
        val expandedH = titleBlock + natural.sum() + gap * (n - 1)
        range = (expandedH - collapsedH).coerceAtLeast(1)
        onExpandedHeight(expandedH)
        val h = (collapsedH + (expandedH - collapsedH) * p).roundToInt()
        layout(width, h) {
            var listY = titleBlock
            val expandedTops = natural.map { nh -> listY.also { listY += nh + gap } }
            // Back to front, so the first card is drawn over the rest.
            for (i in n - 1 downTo 0) {
                val k = minOf(i, 2)
                val stackedTop = h - collapsedH + step * k
                val dealtTop = h - expandedH + expandedTops[i]
                val y = (stackedTop + (dealtTop - stackedTop) * p).roundToInt()
                val narrow = 1f - 0.05f * k
                placeables[i].placeWithLayer(0, y) {
                    val sx = narrow + (1f - narrow) * p
                    scaleX = sx
                    scaleY = sx
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    alpha = if (i <= 2) 1f else p
                }
            }
            titleP.placeWithLayer(0, h - expandedH) { alpha = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f) }
        }
    }
}

/** The whole list, in the panel: a row to an option, the one a search came for lit for a moment. */
@Composable
internal fun OptionsList(
    cards: List<OptionCard>,
    highlight: PlayerEditorOption?,
    reduce: Boolean,
    onFirstRowHeight: (Int) -> Unit = {},
) {
    var lit by remember { mutableStateOf(highlight) }
    LaunchedEffect(highlight) {
        if (highlight != null) {
            delay(1800)
            lit = null
        }
    }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(RowGroup),
    ) {
        cards.forEachIndexed { i, card ->
            val glow by animateFloatAsState(if (card.key == lit) 0.14f else 0f, motion(reduce), label = "optionLit")
            if (i > 0) Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(if (i == 0) Modifier.onSizeChanged { onFirstRowHeight(it.height) } else Modifier)
                    .drawBehind { drawRect(Color.White.copy(alpha = glow)) },
            ) {
                OptionCardView(card, reduce, plain = true)
            }
        }
    }
}

@Composable
private fun OptionCardView(card: OptionCard, reduce: Boolean, plain: Boolean = false) {
    val shape = RoundedCornerShape(20.dp)
    // In a panel a row is as tall as what it holds; on the strip the card fills the strip's slot.
    val base = if (plain) {
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
    } else {
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
    }
    if (card.slider != null || card.choice != null) {
        Column(
            base.padding(horizontal = 16.dp, vertical = if (plain) 12.dp else 0.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EditorIcon(card.icon)
                Spacer(Modifier.width(14.dp))
                Text(card.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                if (card.slider != null) Text("${card.slider.value}%", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
            }
            Spacer(Modifier.height(if (card.choice != null) 10.dp else 4.dp))
            if (card.slider != null) CompactSlider(card.slider.value, card.slider.onValue, reduce) else card.choice?.invoke()
        }
    } else {
        Row(
            (if (card.onClick != null) base.clickable(onClick = card.onClick) else base).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EditorIcon(card.icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(vertical = if (plain) 10.dp else 0.dp)) {
                // A title that needs two lines has no room for the description under it on the strip.
                var titleLines by remember(card.title) { mutableStateOf(1) }
                Text(
                    card.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { titleLines = it.lineCount },
                )
                if (card.subtitle != null && (plain || titleLines == 1)) {
                    Text(
                        card.subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            card.control()
        }
    }
}

/** A 0-100 track in steps of five, short enough for a card: drag or tap anywhere along it. */
@Composable
private fun CompactSlider(value: Int, onValue: (Int) -> Unit, reduce: Boolean) {
    val fraction by animateFloatAsState(value / 100f, motion(reduce), label = "compactSlider")
    fun at(x: Float, width: Float) = ((x / width).coerceIn(0f, 1f) * 20).roundToInt() * 5
    Box(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) { detectTapGestures { onValue(at(it.x, size.width.toFloat())) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onValue(at(change.position.x, size.width.toFloat())) } }
            .drawBehind {
                val thumb = 9.dp.toPx()
                val track = 4.dp.toPx()
                val left = thumb
                val right = size.width - thumb
                val x = left + (right - left) * fraction
                val y = size.height / 2
                drawRoundRect(Color.White.copy(alpha = 0.2f), Offset(left, y - track / 2), Size(right - left, track), CornerRadius(track / 2))
                drawRoundRect(Color.White, Offset(left, y - track / 2), Size(x - left, track), CornerRadius(track / 2))
                drawCircle(Color.White, thumb, Offset(x, y))
            },
    )
}

// ---- The panel of a part ----

/** What the panel holds: one part's options, or the list of the options that are no part of the picture. */
internal sealed interface PanelTarget {
    data class Zone(val zone: PlayerEditorZone) : PanelTarget
    data class Options(val lyrics: Boolean, val highlight: PlayerEditorOption? = null) : PanelTarget
}


/**
 * One part's options in a panel that floats over the stage: inset from the sides and bottom, not dimming the preview,
 * which keeps the part in view above it. It comes up on a spring; a pull down on its head, or a tap outside, closes it.
 * [onHeight] says how tall it is, for the page to lift the preview clear.
 */
@Composable
internal fun BoxScope.EditorPanel(
    target: PanelTarget?,
    glow: Color,
    cards: List<OptionCard>,
    actions: EditorActions,
    bottomInset: Dp,
    reduce: Boolean,
    progress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    onDismiss: () -> Unit,
    onHeight: (Int) -> Unit,
) {
    var measured by remember { mutableIntStateOf(0) }
    val visible by remember { androidx.compose.runtime.derivedStateOf { progress.value > 0.001f } }
    // What it held when it was last up, for the way down.
    var held by remember { mutableStateOf(target) }
    SideEffect { if (target != null && target != held) held = target }
    val shown = target ?: held
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(target) {
        if (target == null) {
            delay(500)
            drag.snapTo(0f)
        }
    }
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val maxHeight = (screenHeight * (if (shown is PanelTarget.Options) 0.55f else 0.5f)).dp
    val shape = RoundedCornerShape(28.dp)
    if ((target != null || visible) && shown != null) {
        Box(Modifier.align(Alignment.BottomCenter)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = bottomInset + 10.dp)
                .graphicsLayer {
                    // Rises with the finger that is pulling it, or on its spring; a pull down on its head lowers it.
                    val away = (if (measured > 0) measured else size.height).toFloat() + (bottomInset + 20.dp).toPx()
                    translationY = drag.value.coerceAtLeast(0f) + (1f - progress.value) * away
                    alpha = if (measured > 0 || progress.value > 0f) 1f else 0f
                }
                .onSizeChanged { measured = it.height; onHeight(it.height) }
                .heightIn(max = maxHeight)
                .clip(shape)
                // Glass without a blur pass: the stage's own black, lit from above by the cover's colour, with a
                // rim that catches the light along its top edge.
                .background(sheetBrush(glow))
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                scope.launch { drag.snapTo((drag.value + amount).coerceAtLeast(0f)) }
                            },
                            onDragEnd = {
                                if (drag.value > 72.dp.toPx()) onDismiss() else scope.launch { drag.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f)) }
                            },
                            onDragCancel = { scope.launch { drag.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f)) } },
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .padding(top = 8.dp, bottom = 10.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .background(Color.White.copy(alpha = 0.25f), CircleShape),
                )
                Text(
                    text = when (shown) {
                        is PanelTarget.Zone -> shown.zone.title()
                        is PanelTarget.Options -> stringResource(if (shown.lyrics) R.string.settings_block_lyrics else R.string.player_editor_settings)
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 2.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                when (shown) {
                    is PanelTarget.Options -> {
                        Spacer(Modifier.height(10.dp))
                        OptionsList(cards, shown.highlight, reduce)
                    }
                    is PanelTarget.Zone -> {
                        Spacer(Modifier.height(10.dp))
                        OptionsList(zoneCards(shown.zone, actions), null, reduce)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }
}

/** An option's glyph: white at 85%, the size of the player's own. */
@Composable
internal fun EditorIcon(icon: ImageVector) {
    Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
}
