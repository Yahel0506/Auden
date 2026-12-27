package com.music.bitchord.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song

/**
 * Picks the right YouTube Music song for a Spotify track whose automatic match was wrong or missing.
 * Searches as the listener types and hands back the song they tap; the choice is kept, so it survives
 * every later open and sync.
 */
@Composable
fun SpotifyMatchSheet(
    row: Song,
    onDismiss: () -> Unit,
    onPick: (Song) -> Unit,
) {
    var query by remember { mutableStateOf("${row.title} ${row.artist}".trim()) }
    var results by remember { mutableStateOf<List<Song>?>(null) }
    var search by remember { mutableIntStateOf(0) }

    LaunchedEffect(search) {
        results = null
        results = YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull()
            ?.filterIsInstance<SearchResult.Track>()?.map { it.song }.orEmpty()
    }

    FloatingSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.spotify_fix_match),
        subtitle = stringResource(R.string.spotify_fix_match_hint, row.title),
    ) {
        val exit = LocalPopupExit.current
        SearchField(
            query = query,
            onQueryChange = { query = it },
            onSubmit = { search++ },
            placeholder = stringResource(R.string.spotify_search_hint),
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        val list = results
        when {
            list == null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            }
            list.isEmpty() -> SheetNote(stringResource(R.string.spotify_no_results))
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(list, key = { _, song -> song.videoId }) { index, song ->
                    Column(Modifier.sheetBlockRow(index, list.size)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { exit?.invoke { onPick(song) } ?: onPick(song) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = song.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(song.artist, song.durationText).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (index < list.lastIndex) SheetRule(start = 70.dp)
                    }
                }
            }
        }
    }
}
