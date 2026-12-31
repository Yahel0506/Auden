package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.screens.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import dev.auden.metadata.SongEdits

/** How many of the heaviest downloads are set apart at the top. */
private const val LARGEST = 5

private class DownloadItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnail: String?,
    val bytes: Long,
)

/**
 * Every download with its size, searchable. The heaviest few lead the list on their own, apart from the rest; tapping
 * rows picks them and the button at the foot removes the pick. After Mochy Music's Manage downloads sheet (GPLv3).
 */
@Composable
fun ManageDownloadsSheet(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val items by produceState<List<DownloadItem>?>(null, saved) {
        value = withContext(Dispatchers.IO) {
            val meta = Downloads.savedMetadata.value
            saved.map { (id, uri) ->
                val m = meta[id]
                val edit = SongEdits.of(id)
                DownloadItem(
                    videoId = id,
                    title = edit?.title ?: m?.title?.takeIf { it.isNotBlank() } ?: id,
                    artist = edit?.artist ?: m?.artist.orEmpty(),
                    thumbnail = edit?.cover ?: m?.thumbnailUrl,
                    bytes = runCatching { DownloadStore.sizeOf(context, uri.toUri()) }.getOrDefault(0L),
                )
            }
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val picks = remember { mutableStateListOf<String>() }
    var confirming by remember { mutableStateOf(false) }

    val all = items
    val needle = query.trim()
    val bySize = remember(all) { all.orEmpty().sortedByDescending { it.bytes } }
    val largest = remember(bySize) { if (bySize.size > LARGEST) bySize.take(LARGEST) else emptyList() }
    val rest = remember(bySize, largest) {
        bySize.drop(largest.size).sortedBy { it.title.lowercase(Locale.ROOT) }
    }
    val matches = remember(bySize, needle) {
        if (needle.isEmpty()) emptyList()
        else bySize.filter { it.title.contains(needle, true) || it.artist.contains(needle, true) }
    }
    val picked = bySize.filter { it.videoId in picks }

    FullSheet(
        onDismiss = onDone,
        title = stringResource(R.string.manage_downloads),
        subtitle = all?.let { stringResource(R.string.manage_downloads_summary, it.size, formatBytes(it.sumOf { d -> d.bytes })) },
    ) {
        SearchField(
            query = query,
            onQueryChange = { query = it },
            onSubmit = {},
            placeholder = stringResource(R.string.manage_downloads_search),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
            val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = foot + if (picked.isEmpty()) 16.dp else 84.dp),
            ) {
                fun block(of: List<DownloadItem>, key: String) = itemsIndexed(of, key = { _, item -> "$key-${item.videoId}" }) { index, item ->
                    Column(Modifier.sheetBlockRow(index, of.size)) {
                        Row(item, item.videoId in picks) { toggle(picks, item.videoId) }
                        if (index < of.lastIndex) SheetRule(start = 70.dp)
                    }
                }
                when {
                    all == null -> Unit
                    all.isEmpty() -> item { SheetNote(stringResource(R.string.manage_downloads_empty)) }
                    needle.isNotEmpty() ->
                        if (matches.isEmpty()) item { SheetNote(stringResource(R.string.manage_downloads_no_match, needle)) }
                        else block(matches, "m")
                    else -> {
                        if (largest.isNotEmpty()) {
                            item { SheetLabel(stringResource(R.string.manage_downloads_largest)) }
                            block(largest, "l")
                            item { SheetLabel(stringResource(R.string.manage_downloads_all)) }
                        }
                        block(rest, "r")
                    }
                }
            }
            // Only there is something to remove: closing the sheet is its bar's.
            androidx.compose.animation.AnimatedVisibility(
                visible = picked.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(spring(1f, 300f)) { it } + fadeIn(spring(1f, 300f)),
                exit = slideOutVertically(spring(1f, 300f)) { it } + fadeOut(spring(1f, 300f)),
            ) {
                // As it was while it leaves, when there is nothing picked any more.
                val label = stringResource(R.string.manage_downloads_remove, picked.size, formatBytes(picked.sumOf { it.bytes }))
                var last by remember { mutableStateOf(label) }
                if (picked.isNotEmpty()) last = label
                Box(
                    Modifier
                        .padding(start = 16.dp, end = 16.dp, bottom = foot + 12.dp)
                        .fillMaxWidth()
                        .clip(SquirclePillShape())
                        .background(RemoveRed)
                        .menuAnchor()
                        .clickable(enabled = picked.isNotEmpty()) { confirming = true }
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(last, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
        if (confirming) ConfirmRemoval(
            count = picked.size,
            onDismiss = { confirming = false },
            onConfirm = {
                confirming = false
                val ids = picked.map { it.videoId }
                picks.clear()
                scope.launch { ids.forEach { Downloads.delete(context, it) } }
            },
        )
    }
}

@Composable
private fun ConfirmRemoval(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_downloads_confirm_title, count)) },
        text = { Text(stringResource(R.string.manage_downloads_confirm_message)) },
        confirmButton = { AlertTextButton(onClick = onConfirm) { Text(stringResource(R.string.manage_downloads_confirm_action)) } },
        dismissButton = { AlertTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

internal val RemoveRed = androidx.compose.ui.graphics.Color(0xFFFF453A)

private fun toggle(picks: MutableList<String>, id: String) {
    if (!picks.remove(id)) picks.add(id)
}

@Composable
private fun Row(item: DownloadItem, picked: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        AsyncImage(
            model = item.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.artist.isNotBlank()) {
                Text(item.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(formatBytes(item.bytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(22.dp),
        )
    }
}
