package com.music.bitchord.ui.replay.year

import android.content.Intent
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.replay.ShareAction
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
fun ReplayYearShareSheet(year: ReplayYear, slide: YearSlide, holder: String, onDismiss: () -> Unit) {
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

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.share_my_rewind),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.replay_share_card_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Box(
            Modifier
                .fillMaxWidth(0.42f)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(18.dp))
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

        Spacer(Modifier.height(22.dp))

        if (failed) {
            Text(
                text = stringResource(R.string.something_went_wrong) + " · " + stringResource(R.string.retry),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.CenterHorizontally).clickable { attempt++ },
            )
            Spacer(Modifier.height(12.dp))
        }

        val ready = picture != null
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShareAction(
                label = if (saved) stringResource(R.string.saved) else stringResource(R.string.save),
                icon = Icons.Rounded.Download,
                accent = false,
                enabled = ready && !saved && !busy,
                modifier = Modifier.weight(1f),
            ) {
                if (busy) return@ShareAction
                val image = picture ?: return@ShareAction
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
            ShareAction(
                label = stringResource(R.string.share),
                icon = Icons.Rounded.IosShare,
                accent = true,
                enabled = ready && !busy,
                modifier = Modifier.weight(1f),
            ) {
                if (busy) return@ShareAction
                val image = picture ?: return@ShareAction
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
                        onDismiss()
                    } finally {
                        busy = false
                    }
                }
            }
        }
    }
}

private const val BACKDROP_WAIT_MS = 6_000L
