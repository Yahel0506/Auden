package com.music.bitchord.ui.replay.year

import android.content.Intent
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.R
import androidx.compose.ui.text.style.TextAlign
import com.music.bitchord.ui.components.ShareAlert
import com.music.bitchord.ui.components.ShareCapsule
import com.music.bitchord.ui.components.animatedExit
import com.music.bitchord.ui.components.continuous
import dev.chrisbanes.haze.HazeState
import com.music.bitchord.ui.replay.cacheForSharing
import com.music.bitchord.ui.replay.saveToGallery
import com.music.bitchord.ui.replay.sendIntent
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException

/**
 * Sharing a card of the year story: that card, over its own liquid, drawn as a
 * picture ([renderYearPoster]) and not as one of the ordinary Replay's posters.
 */
@Composable
internal fun ReplayYearShareAlert(
    hazeState: HazeState,
    year: ReplayYear,
    slide: YearSlide,
    holder: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picture by remember(year, slide) { mutableStateOf<Bitmap?>(null) }
    var saved by remember(year, slide) { mutableStateOf(false) }
    var busy by remember(year, slide) { mutableStateOf(false) }
    var failed by remember(year, slide) { mutableStateOf(false) }
    var attempt by remember(year, slide) { mutableStateOf(0) }
    // The same film the story plays over: the card's backdrop is its still.
    val film = remember(year) { ReplayBackdropFilms.forYear(context, year) }
    val index = remember(year, slide) { year.slides.indexOf(slide) }

    LaunchedEffect(year, slide, holder, attempt) {
        picture = null
        failed = false
        val filmed = withTimeoutOrNull(BACKDROP_WAIT_MS) {
            snapshotFlow { film.stills[index] != null || film.done }.first { it }
        }
        if (filmed == null) {
            failed = true
            return@LaunchedEffect
        }
        picture = try {
            renderYearPoster(context, year, slide, holder, film.stills[index]?.asAndroidBitmap())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
            null
        }
    }

    ShareAlert(
        hazeState = hazeState,
        title = stringResource(R.string.share_my_rewind),
        onDismiss = onDismiss,
        dark = true,
        previewHeight = PREVIEW_SCREEN_SHARE,
        options = if (failed) {
            {
                Text(
                    text = stringResource(R.string.something_went_wrong) + " · " + stringResource(R.string.retry),
                    modifier = Modifier.fillMaxWidth().clickable { attempt++ }.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            null
        },
        actions = {
            val close = animatedExit(onDismiss)
            val ready = picture != null
            ShareCapsule(
                label = stringResource(R.string.share),
                icon = SfIcons.Share,
                emphasised = true,
                enabled = ready && !busy,
                onClick = onClick@{
                    if (busy) return@onClick
                    val image = picture ?: return@onClick
                    busy = true
                    scope.launch {
                        try {
                            val uri = cacheForSharing(
                                context,
                                image,
                                fileName = "auden-rewind-${year.year}-${slide.name.lowercase()}.png",
                            ) ?: run {
                                Toast.makeText(context, R.string.something_went_wrong, Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            try {
                                context.startActivity(
                                    Intent.createChooser(sendIntent(uri), context.getString(R.string.share_your_rewind)),
                                )
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, R.string.something_went_wrong, Toast.LENGTH_SHORT).show()
                                return@launch
                            } catch (_: SecurityException) {
                                Toast.makeText(context, R.string.something_went_wrong, Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            close()
                        } finally {
                            busy = false
                        }
                    }
                },
            )
            ShareCapsule(
                label = stringResource(R.string.save),
                icon = SfIcons.Download,
                emphasised = false,
                enabled = ready && !saved && !busy,
                done = saved,
                doneLabel = stringResource(R.string.saved),
                onClick = {
                    val image = picture
                    if (!busy && image != null) {
                        busy = true
                        scope.launch {
                            try {
                                saved = saveToGallery(context, image, "${year.year}-${slide.name.lowercase()}", prefix = "auden-rewind")
                                if (!saved) Toast.makeText(context, R.string.something_went_wrong, Toast.LENGTH_SHORT).show()
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
            )
        },
    ) {
        Box(
            Modifier
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(18.dp).continuous())
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val drawn = picture
            if (drawn != null) {
                Image(
                    bitmap = drawn.asImageBitmap(),
                    contentDescription = stringResource(R.string.your_rewind),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (!failed) {
                CircularProgressIndicator()
            }
        }
    }
}

/** The preview's height, as a share of the screen's. */
private const val PREVIEW_SCREEN_SHARE = 0.46f

private const val BACKDROP_WAIT_MS = 6_000L
