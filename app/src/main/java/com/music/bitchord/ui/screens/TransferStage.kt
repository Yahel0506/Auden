package com.music.bitchord.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.ui.components.ServiceLogo
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.components.serviceLabelRes
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.library.Service
import dev.auden.transfer.ImportStage
import dev.auden.transfer.ImportStep
import dev.auden.transfer.TransferSession

internal fun <T> transferSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 300f)

/** A service's mark on a disc, with an arc going round it for as long as it is being read. */
@Composable
internal fun ServiceBadge(service: Service, busy: Boolean, size: Dp = 56.dp) {
    val accent = accentColor()
    val ring = animateFloatAsState(if (busy) 1f else 0f, transferSpring(), label = "badge-ring")
    // Turned only while there is an arc to see.
    val turn = if (busy) rememberInfiniteTransition(label = "badge").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "badge-turn",
    ) else null
    Box(
        Modifier
            .size(size)
            .drawBehind {
                if (ring.value <= 0f) return@drawBehind
                val line = 2.5.dp.toPx()
                drawArc(
                    accent, startAngle = (turn?.value ?: 0f) - 90f, sweepAngle = 100f, useCenter = false,
                    topLeft = Offset(line / 2f, line / 2f), size = Size(this.size.width - line, this.size.height - line),
                    alpha = ring.value, style = Stroke(line, cap = StrokeCap.Round),
                )
            }
            .padding(5.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) { ServiceLogo(service, Modifier.size(size * 0.46f)) }
}

/** A tile of the chooser before what goes in it has been read. */
@Composable
internal fun TransferTileSkeleton(round: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        ShimmerBox(Modifier.fillMaxWidth().aspectRatio(1f), if (round) CircleShape else RoundedCornerShape(10.dp))
        ShimmerBox(
            Modifier
                .padding(top = 8.dp, bottom = 6.dp)
                .fillMaxWidth(0.7f)
                .height(10.dp)
                .align(if (round) Alignment.CenterHorizontally else Alignment.Start),
            RoundedCornerShape(5.dp),
        )
    }
}

/**
 * The transfer under way: the cover being brought over with the mark of where it comes from, what is happening to it, and
 * the kinds that were ticked, each checked off as it is done. How far the whole of it is goes in the bar under the page.
 */
@Composable
internal fun TransferRunning(state: TransferSession.State.Running, modifier: Modifier = Modifier) {
    val p = state.progress
    val ink = MaterialTheme.colorScheme.onSurface
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val step = p?.step ?: state.plan.firstOrNull()?.first
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 12.dp, bottom = 26.dp)) {
            AnimatedContent(
                Triple(step, p?.title, state.cover),
                transitionSpec = {
                    (fadeIn(transferSpring()) + scaleIn(transferSpring(), initialScale = 0.88f)) togetherWith
                        (fadeOut(transferSpring()) + scaleOut(transferSpring(), targetScale = 1.06f))
                },
                contentAlignment = Alignment.Center,
                label = "transfer-cover",
            ) { (of, _, cover) -> Cover(of, cover) }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(16.dp, 16.dp)
                    .background(MaterialTheme.colorScheme.background, CircleShape)
                    .padding(3.dp),
            ) { ServiceBadge(state.service, busy = true) }
        }
        Text(
            p?.title ?: stringResource(step?.label ?: R.string.transfer_running),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        val stage = when (p?.stage) {
            ImportStage.MATCHING -> R.string.transfer_stage_matching
            ImportStage.STORING -> R.string.transfer_stage_storing
            else -> R.string.transfer_stage_reading
        }
        val songs = if (p != null && p.total > 0) stringResource(R.string.transfer_unit_of, p.done, p.total) else null
        Text(
            listOfNotNull(stringResource(stage), songs).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = quiet,
            modifier = Modifier.padding(top = 4.dp),
        )
        SettingsGroup {
            var before = 0
            val at = state.plan.indexOfFirst { it.first == step }
            state.plan.forEachIndexed { index, (of, count) ->
                if (index > 0) RowDivider()
                val within = (state.unit - before).coerceIn(1, count.coerceAtLeast(1))
                before += if (of == ImportStep.ARTISTS) 1 else count
                val name = stringResource(of.label)
                SettingsRow(
                    icon = of.icon,
                    title = name,
                    trailing = {
                        when {
                            index < at -> Icon(SfIcons.Check, null, tint = accentColor(), modifier = Modifier.size(18.dp))
                            of != ImportStep.LIKES -> Text(
                                if (index == at && of != ImportStep.ARTISTS) stringResource(R.string.transfer_unit_of, within, count) else "$count",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (index == at) accentColor() else quiet,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Cover(step: ImportStep?, url: String?) {
    val shape = if (step == ImportStep.ARTISTS) CircleShape else RoundedCornerShape(18.dp)
    Box(
        Modifier
            .size(176.dp)
            .shadow(18.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(step?.icon ?: SfIcons.MusicNote, null, tint = accentColor(), modifier = Modifier.size(64.dp))
        }
    }
}

/** What a transfer brought, under the mark of where it came from. */
@Composable
internal fun TransferSource(service: Service, title: String, busy: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ServiceBadge(service, busy, 52.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                stringResource(serviceLabelRes(service)),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            AnimatedContent(title, transitionSpec = { fadeIn(transferSpring()) togetherWith fadeOut(transferSpring()) }, label = "source") {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val ImportStep.label: Int
    get() = when (this) {
        ImportStep.LIKES -> R.string.transfer_likes
        ImportStep.PLAYLIST -> R.string.transfer_playlists
        ImportStep.ALBUM -> R.string.transfer_albums
        ImportStep.ARTISTS -> R.string.transfer_artists
    }

private val ImportStep.icon: ImageVector
    get() = when (this) {
        ImportStep.LIKES -> SfIcons.HeartFill
        ImportStep.PLAYLIST -> SfIcons.PlaylistPlay
        ImportStep.ALBUM -> SfIcons.Album
        ImportStep.ARTISTS -> SfIcons.Artist
    }
