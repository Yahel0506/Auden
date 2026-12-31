package dev.auden.metadata.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.SheetBlock
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.metadata.SongField
import dev.auden.metadata.SuggestionSearch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val TYPING_PAUSE_MS = 450L

/** The editor's second page: covers for whatever words are typed. It opens on the song's own; one tap takes a cover. */
@Composable
internal fun CoverSearch(session: SongEditorSession, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    val query = session.coverQuery.orEmpty()
    var looking by remember { mutableStateOf(false) }

    LaunchedEffect(session) {
        if (session.coverQuery == null) {
            session.coverQuery = listOf(session.fields[SongField.ARTIST], session.fields[SongField.ALBUM].ifBlank { session.fields[SongField.TITLE] })
                .filter { it.isNotBlank() }.joinToString(" ")
        }
        var first = true
        snapshotFlow { session.coverQuery.orEmpty().trim() }.collectLatest { words ->
            if (words == session.coversFor) {
                looking = false
                return@collectLatest
            }
            looking = words.isNotEmpty()
            if (!first) delay(TYPING_PAUSE_MS)
            first = false
            session.covers = if (words.isEmpty()) null else SuggestionSearch.covers(words)
            session.coversFor = words.takeIf { !session.covers.isNullOrEmpty() }
            looking = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        SheetBlock {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(com.music.bitchord.ui.icons.BitChordIcons.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                val style = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurface)
                BasicTextField(
                    value = query,
                    onValueChange = { session.coverQuery = it },
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(accentColor()),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier.weight(1f).focusRequester(field),
                    decorationBox = { line ->
                        Box(Modifier.padding(horizontal = 10.dp, vertical = 14.dp)) {
                            if (query.isEmpty()) {
                                Text(
                                    stringResource(R.string.cover_search_hint),
                                    style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            line()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) {
                            session.coverQuery = ""
                            field.requestFocus()
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(SfIcons.Close, stringResource(R.string.clear_search), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
        val covers = session.covers.orEmpty()
        when {
            covers.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(covers, key = { it }) { url ->
                    val full = url.artworkAt(1000) ?: url
                    val chosen = (session.picked as? PickedCover.Address)?.url == full
                    val shape = RoundedCornerShape(14.dp)
                    AsyncImage(
                        // The size it is drawn at: the large one is only fetched for the cover taken.
                        model = url.artworkAt(320),
                        contentDescription = stringResource(R.string.cover_search),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(2.dp, if (chosen) accentColor() else Color.Transparent, shape)
                            .clickable(role = Role.Button) {
                                session.picked = PickedCover.Address(full)
                                onDone()
                            },
                    )
                }
            }
            looking -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            session.covers != null -> Text(
                stringResource(R.string.no_results),
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 40.dp),
            )
        }
    }
}
