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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            labels.forEachIndexed { i, label ->
                val alpha by animateFloatAsState(if (i == selected) 1f else 0.45f, motion(reduce), label = "selectorWord")
                Text(
                    text = label.uppercase(Locale.ROOT),
                    color = Color.White.copy(alpha = alpha),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp,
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
            .height(36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---- The options strip: one card at a time ----

/** One card of the strip. A [slider] makes it a card with a track under its title; otherwise it ends in [control]. */
internal class OptionCard(
    val key: PlayerEditorOption,
    val icon: ImageVector,
    val title: String,
    val subtitle: String? = null,
    val onClick: (() -> Unit)? = null,
    val slider: CardSlider? = null,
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
                PlayerEditorOption.KEEP_SCREEN_ON, SfIcons.Lightbulb, stringResource(R.string.keep_screen_on),
                stringResource(R.string.keep_screen_on_subtitle),
                onClick = { AppSettings.setKeepScreenOn(!keepScreenOn) },
            ) { IosSwitch(keepScreenOn, AppSettings::setKeepScreenOn) },
        )
        add(
            OptionCard(
                PlayerEditorOption.SWIPE_COVER, SfIcons.PlayNext, stringResource(R.string.swipe_cover_to_skip),
                stringResource(R.string.swipe_cover_to_skip_subtitle),
                onClick = { AppSettings.setSwipeCoverToSkip(!swipeCover) },
            ) { IosSwitch(swipeCover, AppSettings::setSwipeCoverToSkip) },
        )
        // A clip loops for as long as its track plays; nothing to ask while both kinds are off.
        if (animatedCanvas || backgroundVideo) {
            add(
                OptionCard(
                    PlayerEditorOption.CELLULAR, SfIcons.SignalCellularAlt, stringResource(R.string.animated_cover_cellular),
                    onClick = { AppSettings.setCanvasOverCellular(!canvasOverCellular) },
                ) { IosSwitch(canvasOverCellular, AppSettings::setCanvasOverCellular) },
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
                PlayerEditorOption.SYNCED_LYRICS, BitChordIcons.Lyrics, stringResource(R.string.synced_lyrics),
                onClick = { AppSettings.setSyncedLyrics(!syncedLyrics) },
            ) { IosSwitch(syncedLyrics, AppSettings::setSyncedLyrics) },
        )
        // Nothing to choose between while the feature is off.
        if (syncedLyrics) {
            add(
                OptionCard(
                    PlayerEditorOption.BLUR, SfIcons.Waves, stringResource(R.string.blur_unfocused_lyrics),
                    onClick = { AppSettings.setLyricsBlur(!lyricsBlur) },
                ) { IosSwitch(lyricsBlur, AppSettings::setLyricsBlur) },
            )
            // Only while there is a blur to strengthen; the preview answers the slider.
            if (lyricsBlur) {
                add(
                    OptionCard(
                        PlayerEditorOption.BLUR_AMOUNT, SfIcons.Tune, stringResource(R.string.lyrics_blur_amount),
                        slider = CardSlider(lyricsBlurAmount) { AppSettings.setLyricsBlurAmount(it) },
                    ),
                )
            }
            add(
                OptionCard(
                    PlayerEditorOption.LYRICS_SOURCES, SfIcons.Cloud, stringResource(R.string.lyrics_sources), sourcesSubtitle,
                    onClick = actions.onLyricsSources,
                ) { ChevronGlyph() },
            )
            add(
                OptionCard(
                    PlayerEditorOption.TRANSLATION, SfIcons.Transfer, stringResource(R.string.translation_language), translationSubtitle,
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

/** How tall the peek under the preview is: the first card, and the second going out of sight below it. */
internal val PeekHeight = 68.dp + 6.dp + 34.dp

/**
 * The options as a list of which only the first card shows; the next one fades out downwards, blurred, with an arrow
 * bobbing in the fade. A swipe up on it, or a tap, opens the whole list.
 */
@Composable
internal fun OptionsPeek(cards: List<OptionCard>, reduce: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val first = cards.firstOrNull() ?: return
    val second = cards.getOrNull(1)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(PeekHeight)
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { change, amount ->
                        pulled += amount
                        if (pulled < -24.dp.toPx()) {
                            change.consume()
                            pulled = 0f
                            onOpen()
                        }
                    },
                )
            },
    ) {
        Box(Modifier.fillMaxWidth().height(68.dp)) { OptionCardView(first, reduce) }
        if (second != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpen)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)), blendMode = BlendMode.DstIn)
                    },
            ) {
                // Its top edge, as far as the fade lets it be read.
                Box(Modifier.fillMaxWidth().height(68.dp).blur(7.dp)) { OptionCardView(second, reduce) }
            }
            val bob = if (reduce) null else rememberInfiniteTransition(label = "peekArrow")
            val lift = bob?.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "peekArrowLift")
            Icon(
                SfIcons.ChevronRight,
                null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(20.dp)
                    .graphicsLayer {
                        rotationZ = 90f
                        translationY = (lift?.value ?: 0f) * 4.dp.toPx()
                    },
            )
        }
    }
}

/** The whole list, in the panel: a row to an option, the one a search came for lit for a moment. */
@Composable
internal fun OptionsList(cards: List<OptionCard>, highlight: PlayerEditorOption?, reduce: Boolean) {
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
            .background(Color.White.copy(alpha = 0.07f)),
    ) {
        cards.forEachIndexed { i, card ->
            val glow by animateFloatAsState(if (card.key == lit) 0.14f else 0f, motion(reduce), label = "optionLit")
            if (i > 0) Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
            Box(Modifier.fillMaxWidth().height(if (card.slider != null) 68.dp else 58.dp).drawBehind { drawRect(Color.White.copy(alpha = glow)) }) {
                OptionCardView(card, reduce, plain = true)
            }
        }
    }
}

@Composable
private fun OptionCardView(card: OptionCard, reduce: Boolean, plain: Boolean = false) {
    val shape = RoundedCornerShape(20.dp)
    val base = if (plain) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
    }
    if (card.slider != null) {
        Column(base.padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(card.icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(card.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                Text("${card.slider.value}%", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            }
            Spacer(Modifier.height(4.dp))
            CompactSlider(card.slider.value, card.slider.onValue, reduce)
        }
    } else {
        Row(
            (if (card.onClick != null) base.clickable(onClick = card.onClick) else base).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(card.icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                // A title that needs two lines has no room for the description under it.
                var titleLines by remember(card.title) { mutableStateOf(1) }
                Text(
                    card.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { titleLines = it.lineCount },
                )
                if (card.subtitle != null && titleLines == 1) {
                    Text(card.subtitle, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    onDismiss: () -> Unit,
    onHeight: (Int) -> Unit,
) {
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
    AnimatedVisibility(
        visible = target != null,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(motion(reduce)) { it } + fadeIn(motion(reduce)),
        exit = slideOutVertically(motion(reduce)) { it } + fadeOut(motion(reduce)),
    ) {
        if (shown == null) return@AnimatedVisibility
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = bottomInset + 10.dp)
                .graphicsLayer { translationY = drag.value.coerceAtLeast(0f) }
                .onSizeChanged { onHeight(it.height) }
                .heightIn(max = maxHeight)
                .clip(shape)
                // Glass without a blur pass: the stage's own black, lit from above by the cover's colour, with a
                // rim that catches the light along its top edge.
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0B0B0D).copy(alpha = 0.84f).compositeOver(glow.copy(alpha = 0.22f)),
                            Color(0xFF0B0B0D).copy(alpha = 0.92f),
                        ),
                    ),
                )
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))), shape),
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
                    is PanelTarget.Zone -> when (shown.zone) {
                        PlayerEditorZone.BACKGROUND -> BackgroundOptions(actions)
                        PlayerEditorZone.TOP_BAR -> TopBarOptions()
                        PlayerEditorZone.COVER -> CoverOptions(actions.windowWidth)
                        PlayerEditorZone.MINI_LYRICS -> MiniLyricsOptions()
                        PlayerEditorZone.VOLUME -> VolumeOptions()
                        PlayerEditorZone.LYRICS -> LyricsOptions(actions)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
