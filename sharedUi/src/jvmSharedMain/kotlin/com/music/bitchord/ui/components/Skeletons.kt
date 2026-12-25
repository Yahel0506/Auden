package com.music.bitchord.ui.components

import com.music.bitchord.ui.components.continuous
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Grey stand-ins for content still on the wire, laid out to the same metrics as
 * the real rows and cards so nothing jumps when the data lands.
 */

/** How long one highlight sweep takes to cross a placeholder. */
private const val SHIMMER_PERIOD_MS = 1400

private val BlockShape = RoundedCornerShape(6.dp)
private val LineShape = RoundedCornerShape(4.dp)

// Ragged widths, so a run of rows reads as text rather than as a barcode.
private val TitleWidths = listOf(0.68f, 0.46f, 0.58f, 0.74f, 0.52f)
private val SubtitleWidths = listOf(0.34f, 0.44f, 0.27f, 0.38f, 0.31f)

/**
 * One placeholder block, with a highlight sweeping across it.
 *
 * The sweep is read inside the draw block rather than the composable body: a
 * screenful of these would otherwise recompose on every animation frame, and
 * all any of them needs per frame is a fresh gradient.
 */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = BlockShape,
    /** The resting colour, where the page's own grey is not the one wanted (the queue's, over the player). */
    tint: Color? = null,
) {
    val base = tint ?: MaterialTheme.colorScheme.surfaceVariant
    val highlight = if (tint != null) {
        Color.White.copy(alpha = 0.12f).compositeOver(base)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f).compositeOver(base)
    }
    val sweep = rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SHIMMER_PERIOD_MS, easing = LinearEasing)),
        label = "sweep",
    )
    Box(
        modifier
            .clip(shape)
            .drawWithCache {
                // The band travels from fully off one edge to fully off the
                // other, which leaves a beat of flat grey between passes rather
                // than a highlight permanently parked somewhere on the block.
                val band = size.width * 0.5f
                val startX = -band + sweep.value * (size.width + band * 2)
                val brush = Brush.horizontalGradient(
                    colors = listOf(base, highlight, base),
                    startX = startX,
                    endX = startX + band,
                )
                onDrawBehind { drawRect(brush) }
            },
    )
}

/** A placeholder for one line of text, sized as a fraction of its parent. */
@Composable
private fun SkeletonLine(fraction: Float, height: Dp, modifier: Modifier = Modifier, tint: Color? = null) {
    ShimmerBox(
        modifier = modifier.fillMaxWidth(fraction).height(height),
        shape = LineShape,
        tint = tint,
    )
}

/**
 * Stands in for a section heading. Only the title line is drawn — most shelves
 * come back without a subtitle, and guessing wrong shifts everything under it.
 */
@Composable
fun SectionHeaderSkeleton(index: Int = 0) {
    Column(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 10.dp)) {
        SkeletonLine(fraction = TitleWidths[index % TitleWidths.size] * 0.7f, height = 18.dp)
    }
}

/**
 * Stands in for one `SongRow`, down to the 52dp of artwork and the 20dp gutter.
 * [circular] matches the browse rows, where artists are drawn as circles.
 */
@Composable
fun SongRowSkeleton(index: Int = 0, circular: Boolean = false, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerBox(Modifier.size(52.dp), if (circular) CircleShape else RoundedCornerShape(8.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            SkeletonLine(fraction = TitleWidths[index % TitleWidths.size], height = 14.dp)
            Spacer(Modifier.height(7.dp))
            SkeletonLine(fraction = SubtitleWidths[index % SubtitleWidths.size], height = 11.dp)
        }
    }
}

/** A run of track-row placeholders, for search hits and release track lists. */
fun LazyListScope.songListSkeleton(
    count: Int = 8,
    keyPrefix: String = "skeleton:song",
    circular: Boolean = false,
    alpha: Float = 1f,
) {
    items(count, key = { "$keyPrefix:$it" }) { index ->
        Box(Modifier.entrance("skeleton", 5 + index).graphicsLayer { this.alpha = alpha }) {
            SongRowSkeleton(index = index, circular = circular)
        }
    }
}

/** Reserved at the top of Play while Recents loads. */
fun LazyListScope.recentlyPlayedSkeleton() {
    item(key = "skeleton:recently-played") {
        Column(Modifier.padding(bottom = 26.dp)) {
            RecentsHeaderSkeleton()
            BoxWithConstraints {
                val columnWidth = trackColumnWidth(maxWidth)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = false,
                ) {
                    item {
                        Column(Modifier.width(columnWidth)) {
                            repeat(4) { index -> CompactSongRowSkeleton(index) }
                        }
                    }
                }
            }
        }
    }
}

/** Recents heading placeholder. */
@Composable
private fun RecentsHeaderSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            SkeletonLine(fraction = TitleWidths.first() * 0.7f, height = 18.dp)
        }
    }
}

/**
 * The compact carousel of square cards.
 *
 * Built on a [LazyRow] with scrolling off rather than a plain [Row], so a card
 * running past the right edge is measured and clipped exactly as the real
 * shelf's is — which is the whole point of a skeleton.
 */
@Composable
fun ShelfSkeleton(index: Int = 0, cardWidth: Dp = SHELF_CARD_WIDTH, cardCorner: Dp = 12.dp) {
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeaderSkeleton(index = index)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            userScrollEnabled = false,
        ) {
            items(3) { card ->
                Column(Modifier.width(cardWidth)) {
                    ShimmerBox(
                        modifier = Modifier.width(cardWidth).aspectRatio(1f),
                        shape = RoundedCornerShape(cardCorner),
                    )
                    Spacer(Modifier.height(12.dp))
                    SkeletonLine(fraction = TitleWidths[card % TitleWidths.size], height = 13.dp)
                    Spacer(Modifier.height(6.dp))
                    SkeletonLine(fraction = SubtitleWidths[card % SubtitleWidths.size], height = 11.dp)
                }
            }
        }
    }
}

/** Home and Explore while the first page of shelves is still loading. */
fun LazyListScope.feedSkeleton(shelves: Int = 3) {
    items(shelves, key = { "skeleton:shelf:$it" }) { index ->
        ShelfSkeleton(index = index)
    }
}

/** Appended to the feed while a further page of shelves is on its way. */
fun LazyListScope.feedMoreSkeleton() {
    item(key = "skeleton:more") { ShelfSkeleton() }
}

/**
 * The Library page's row of Replay cards while the listening history is still
 * being read — two cards at the real ones' 300dp width, credit-card ratio and
 * corner, so the row lands in place rather than pushing the shelves down.
 */
@Composable
fun ReplayCardRowSkeleton(modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier.padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        items(2) {
            ShimmerBox(
                modifier = Modifier.width(300.dp).aspectRatio(1.586f),
                shape = RoundedCornerShape(20.dp),
            )
        }
    }
}

/** The signed-in library: saved collections, then the run of liked tracks. */
fun LazyListScope.librarySkeleton() {
    item(key = "skeleton:library:shelf") { ShelfSkeleton() }
    item(key = "skeleton:library:header") { SectionHeaderSkeleton(index = 1) }
    songListSkeleton(count = 7, keyPrefix = "skeleton:library:song")
}

/** The Play / Shuffle pair, which only appears once there is something to play. */
@Composable
private fun DetailActionsSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Matches the real pair's inset, height and corner, so the header
            // above them doesn't shift when the track list lands.
            .padding(horizontal = PAGE_GUTTER + 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        ShimmerBox(Modifier.size(50.dp), CircleShape)
        ShimmerBox(Modifier.width(130.dp).height(50.dp), CircleShape)
        ShimmerBox(Modifier.size(50.dp), CircleShape)
    }
}

/**
 * An album, playlist or artist page below its header — the header itself is
 * drawn from what the row that was tapped already knew, so it never waits.
 */
fun LazyListScope.detailSkeleton(isArtist: Boolean) {
    if (isArtist) {
        artistSkeleton()
        return
    }
    item(key = "skeleton:detail:actions") {
        Column(Modifier.entrance("skeleton", 3).graphicsLayer { alpha = 0.4f }) {
            DetailActionsSkeleton()
            Spacer(Modifier.height(20.dp))
        }
    }
    songListSkeleton(count = 8, keyPrefix = "skeleton:detail:song", alpha = 0.4f)
}

/**
 * An artist's page before it has loaded, with the measures of the real one so that nothing moves when it does: the three
 * buttons, the latest release's card, the top songs in columns and the shelves of releases.
 */
private fun LazyListScope.artistSkeleton() {
    item(key = "skeleton:artist:actions") {
        Row(
            modifier = Modifier
                .entrance("skeleton", 2)
                .graphicsLayer { alpha = SKELETON_ALPHA }
                .fillMaxWidth()
                .padding(bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShimmerBox(Modifier.size(52.dp), CircleShape)
            ShimmerBox(Modifier.size(70.dp), CircleShape)
            ShimmerBox(Modifier.size(52.dp), CircleShape)
        }
    }
    item(key = "skeleton:artist:release") { ReleaseCardSkeleton(Modifier.entrance("skeleton", 3)) }
    item(key = "skeleton:artist:songs") {
        Column(Modifier.entrance("skeleton", 4).graphicsLayer { alpha = SKELETON_ALPHA }) {
            ArtistHeadingSkeleton(fraction = 0.5f)
            BoxWithConstraints {
                val columnWidth = trackColumnWidth(maxWidth)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = false,
                ) {
                    // The second one shows at the edge of the screen, as it does on the page.
                    items(2) { column ->
                        Column(Modifier.width(columnWidth)) {
                            repeat(4) { row -> ArtistSongSkeleton(column * 4 + row) }
                        }
                    }
                }
            }
        }
    }
    items(2, key = { "skeleton:artist:shelf:$it" }) { shelf ->
        Column(Modifier.entrance("skeleton", 9 + shelf).padding(top = 22.dp).graphicsLayer { alpha = SKELETON_ALPHA }) {
            ArtistHeadingSkeleton(fraction = if (shelf == 0) 0.34f else 0.46f)
            LazyRow(
                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                userScrollEnabled = false,
            ) {
                items(3) { card ->
                    Column(Modifier.width(SHELF_CARD_WIDTH)) {
                        ShimmerBox(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(10.dp))
                        Spacer(Modifier.height(8.dp))
                        TextSkeleton(MaterialTheme.typography.titleMedium, TitleWidths[card % TitleWidths.size])
                        TextSkeleton(MaterialTheme.typography.bodyMedium, SubtitleWidths[card % SubtitleWidths.size])
                    }
                }
            }
        }
    }
}

private const val SKELETON_ALPHA = 0.4f

/** One line of text in [style]: a bar the size of its letters, in the room the whole line takes. */
@Composable
private fun TextSkeleton(style: TextStyle, fraction: Float) {
    val (line, letters) = with(LocalDensity.current) {
        val size = style.fontSize
        (if (style.lineHeight.isSp) style.lineHeight else size * 1.3f).toDp() to (size * 0.8f).toDp()
    }
    Box(Modifier.fillMaxWidth().height(line), contentAlignment = Alignment.CenterStart) {
        SkeletonLine(fraction = fraction, height = letters)
    }
}

@Composable
private fun ArtistHeadingSkeleton(fraction: Float) {
    Box(Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 10.dp, bottom = 8.dp)) {
        TextSkeleton(MaterialTheme.typography.headlineMedium, fraction)
    }
}

@Composable
private fun ArtistSongSkeleton(index: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ShimmerBox(Modifier.size(48.dp), RoundedCornerShape(7.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            TextSkeleton(MaterialTheme.typography.titleMedium, TitleWidths[index % TitleWidths.size])
            TextSkeleton(MaterialTheme.typography.bodyMedium, SubtitleWidths[index % SubtitleWidths.size])
        }
    }
}

/** The card of the latest release: its panel as it is, with the sleeve, the three lines and the button blocked in. */
@Composable
private fun ReleaseCardSkeleton(modifier: Modifier) {
    val shape = remember { RoundedCornerShape(24.dp).continuous() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(bottom = 22.dp)
            .background(Color.White.copy(alpha = 0.07f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 19.dp)
            .graphicsLayer { alpha = SKELETON_ALPHA },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerBox(Modifier.size(96.dp), remember { RoundedCornerShape(12.dp).continuous() })
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            TextSkeleton(MaterialTheme.typography.bodyMedium, 0.45f)
            TextSkeleton(MaterialTheme.typography.titleLarge.copy(lineHeight = 22.sp), 0.8f)
            TextSkeleton(MaterialTheme.typography.bodyMedium, 0.6f)
        }
        Spacer(Modifier.width(10.dp))
        ShimmerBox(Modifier.size(32.dp), CircleShape)
    }
}

/** The tighter row used inside the artist page's top-songs pager. */
@Composable
internal fun CompactSongRowSkeleton(index: Int, tint: Color? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerBox(Modifier.size(48.dp), RoundedCornerShape(7.dp), tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SkeletonLine(fraction = TitleWidths[index % TitleWidths.size], height = 14.dp, tint = tint)
            Spacer(Modifier.height(6.dp))
            SkeletonLine(fraction = SubtitleWidths[index % SubtitleWidths.size], height = 11.dp, tint = tint)
        }
    }
}
