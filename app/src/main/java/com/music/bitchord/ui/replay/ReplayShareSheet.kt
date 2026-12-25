package com.music.bitchord.ui.replay

import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.R

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.ui.components.ShareAlert
import com.music.bitchord.ui.components.ShareCapsule
import com.music.bitchord.ui.components.animatedExit
import com.music.bitchord.ui.components.continuous
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * The picture, and the two things to do with it, as one of the app's alerts ([ShareAlert]).
 *
 * The picture is in it at all because nobody shares a Replay they have not looked at. Sharing goes
 * through the system chooser, which is kept up to date and ordered by what this user actually shares to.
 */
@Composable
internal fun ReplayShareAlert(
    hazeState: HazeState,
    summary: ReplaySummary,
    holder: String,
    /** The card being sent, or null for the whole Replay. */
    page: ReplayStoryPage?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var poster by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(summary, page) {
        poster = runCatching { renderReplayPoster(context, summary, holder, page) }
            .onFailure { failed = true }
            .getOrNull()
    }

    ShareAlert(
        hazeState = hazeState,
        title = stringResource(R.string.share_my_stats),
        onDismiss = onDismiss,
        // Dark over a story card, as the story is; the theme's own from the page.
        dark = page != null,
        previewHeight = PREVIEW_SCREEN_SHARE,
        actions = {
            val close = animatedExit(onDismiss)
            // Disabled rather than hidden while the poster renders, so nothing moves under a finger.
            val ready = poster != null
            ShareCapsule(
                label = stringResource(R.string.share),
                icon = SfIcons.Share,
                emphasised = true,
                enabled = ready,
                onClick = {
                    val image = poster
                    if (image != null) {
                        scope.launch {
                            val uri = cacheForSharing(context, image) ?: return@launch
                            context.startActivity(
                                Intent.createChooser(sendIntent(uri), context.getString(R.string.share_your_stats)),
                            )
                            close()
                        }
                    }
                },
            )
            ShareCapsule(
                label = stringResource(R.string.save),
                icon = SfIcons.Download,
                emphasised = false,
                enabled = ready && !saved,
                done = saved,
                doneLabel = stringResource(R.string.saved),
                onClick = {
                    val image = poster
                    if (image != null) scope.launch { saved = saveToGallery(context, image, summary.label) }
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
            val image = poster
            when {
                image != null -> Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = stringResource(R.string.your_stats),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
                failed -> Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                else -> CircularProgressIndicator()
            }
        }
    }
}

/** The preview's height, as a share of the screen's. */
private const val PREVIEW_SCREEN_SHARE = 0.46f

internal fun sendIntent(uri: Uri) = Intent(Intent.ACTION_SEND)
    .setType(MIME)
    .putExtra(Intent.EXTRA_STREAM, uri)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/**
 * Writes the poster somewhere another app can read it.
 *
 * The app's own cache, exposed through a [FileProvider] rather than by handing
 * out a `file://` path: that has been illegal since API 24, and a content URI is
 * what lets the read grant travel with the intent and expire with it — the other
 * app gets this one picture and nothing else in the folder.
 *
 * Shared with the lyrics card, which writes under its own [fileName] so the two
 * hand-offs can't overwrite each other while the receiving app is still reading.
 */
internal suspend fun cacheForSharing(
    context: Context,
    bitmap: Bitmap,
    fileName: String = "auden-stats.png",
): Uri? = withContext(Dispatchers.IO) {
    runCatching {
        val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
        // One name, overwritten: the folder is a hand-off point, not an album,
        // and a file per share would accumulate megabytes nobody ever looks at.
        val file = File(folder, fileName)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}

/**
 * Saves the poster to the device's pictures, where a gallery will find it.
 *
 * Through MediaStore, which from API 29 needs no permission at all for a row the
 * app created. Below that it writes into the public Pictures folder directly,
 * which is why the legacy branch exists — and why saving is offered rather than
 * assumed: on an older device it can fail on a permission this app doesn't ask
 * for until a download is started.
 */
internal suspend fun saveToGallery(
    context: Context,
    bitmap: Bitmap,
    label: String,
    prefix: String = "auden-stats",
): Boolean = withContext(Dispatchers.IO) {
    val name = "$prefix-${label.replace(' ', '-').lowercase(Locale.ROOT)}.png"
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, MIME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/Auden",
                )
            }
        }
        val uri = context.contentResolver
            .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("no row")
        context.contentResolver.openOutputStream(uri)?.use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        } ?: error("no stream")
        true
    }.getOrDefault(false)
}

private const val MIME = "image/png"
private const val SHARE_FOLDER = "shared"
