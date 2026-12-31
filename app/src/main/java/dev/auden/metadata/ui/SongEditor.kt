package dev.auden.metadata.ui

import dev.auden.metadata.keeping
import dev.auden.metadata.SongFile
import dev.auden.library.db.TrackEditEntity
import android.content.Context
import android.Manifest
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.AlertTextButton
import com.music.bitchord.ui.components.CoverCropper
import com.music.bitchord.ui.components.GlassAlertDialog
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.screens.GROUP_INSET
import com.music.bitchord.ui.screens.ROW_INSET
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SettingsGroup
import dev.auden.metadata.CoverImages
import dev.auden.metadata.FileLeftDamaged
import dev.auden.metadata.SongEditStore
import dev.auden.metadata.SongField
import dev.auden.metadata.SongFiles
import dev.auden.metadata.SongForm
import dev.auden.metadata.SuggestionSearch
import dev.auden.metadata.WriteAccess
import dev.auden.metadata.fieldSuggestions
import dev.auden.metadata.filledFrom
import dev.auden.metadata.suggestionFor
import dev.auden.metadata.suggestionQuery
import dev.auden.metadata.tagChanges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SUGGEST_DEBOUNCE_MS = 400L
private const val COVER_OFFERS = 8

/**
 * The "Edit info" page, over whatever it was opened from.
 *
 * @param onRewritten a file was written: its address, and whether its audio stayed where it was.
 */
@Composable
fun SongEditorHost(onRewritten: (uri: String, audioInPlace: Boolean) -> Unit) {
    val session = SongEditorRequest.pending ?: return
    key(session) {
        val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
        // The grouped look of the settings pages: grey behind white cards in the light theme.
        MaterialTheme(
            colorScheme = if (light) {
                MaterialTheme.colorScheme.copy(background = Color(0xFFF2F2F7), surfaceVariant = Color.White)
            } else {
                MaterialTheme.colorScheme
            },
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
            SongEditorPage(session, onRewritten)
        }
    }
}

@Composable
private fun SongEditorPage(session: SongEditorSession, onRewritten: (String, Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf<SongField?>(null) }
    var matches by remember { mutableStateOf(emptyList<Song>()) }
    var cropping by remember { mutableStateOf<android.net.Uri?>(null) }
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<Int?>(null) }
    val entry = remember { Animatable(0f) }

    LaunchedEffect(Unit) { entry.animateTo(1f, spring(dampingRatio = 1f, stiffness = 300f)) }
    LaunchedEffect(session) {
        if (session.loaded != null) return@LaunchedEffect
        val song = session.song
        SongFiles.recoverPending(context)
        val file = SongFiles.of(context, song)
        val tags = file?.let { SongFiles.tags(context, it) }
        val original = SongForm.of(song, tags?.albumArtist, tags?.genre, tags?.year, tags?.disc)
        val stored = SongEditStore.rowFor(context, song)
        session.form = stored?.let {
            original.with(SongEditStore.editOf(context, it))
        } ?: original
        val restorable = stored != null && !(file != null && fileSays(context, file, stored))
        session.loaded = SongEditorSession.Loaded(original, stored, file, restorable)
    }

    val query = suggestionQuery(session.form)
    // Only once a field has been touched, and not for every letter.
    LaunchedEffect(query, focused != null) {
        if (focused == null) return@LaunchedEffect
        delay(SUGGEST_DEBOUNCE_MS)
        matches = SuggestionSearch.matches(query)
    }
    // The covers offered are there as the page opens, not only once something is typed.
    LaunchedEffect(session.loaded != null) {
        if (session.loaded != null && matches.isEmpty()) matches = SuggestionSearch.matches(suggestionQuery(session.form))
    }

    fun leave() {
        focus.clearFocus()
        scope.launch {
            entry.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f))
            SongEditorRequest.close()
        }
    }

    fun back() {
        if (busy) return
        if (session.changed) asking = true else leave()
    }

    /** The reference the chosen cover is stored under, keeping a new one first; null is the song's own. */
    suspend fun keptCover(): String? {
        val bitmap = when (val picked = session.picked) {
            null -> return session.storedCover
            is PickedCover.Photo -> picked.bitmap
            is PickedCover.Address -> requireNotNull(CoverImages.load(context, picked.url)) { "cover unavailable" }
        }
        return SongEditStore.keepCover(context, CoverImages.squareJpeg(bitmap))
    }

    fun save() {
        if (busy) return
        busy = true
        scope.launch {
            val cover = runCatching { keptCover() }
            if (cover.isFailure) {
                failure = R.string.edit_info_cover_failed
            } else {
                SongEditStore.store(context, session.song, session.row(cover.getOrNull()))
                leave()
            }
            busy = false
        }
    }

    fun write() {
        val file = session.loaded?.file ?: return
        busy = true
        // Not to be cut off by the page going: it ends with the file either whole or restored.
        scope.launch {
            withContext(NonCancellable) {
                val cover = runCatching { keptCover() }
                if (cover.isFailure) {
                    failure = R.string.edit_info_cover_failed
                    return@withContext
                }
                val row = session.row(cover.getOrNull()) ?: return@withContext
                val result = runCatching {
                    val bytes = withContext(Dispatchers.IO) {
                        SongEditStore.coverFile(context, row.cover)?.takeIf { it.isFile }?.readBytes()
                    }
                    check(row.cover == null || bytes != null) { "cover missing" }
                    val original = requireNotNull(session.loaded).original
                    SongFiles.write(context, file) { tagChanges(row, bytes).keeping(it, original) }
                }
                result.onSuccess { inPlace ->
                    SongEditStore.store(context, session.song, row)
                    onRewritten(file.uri.toString(), inPlace)
                    Toast.makeText(context, R.string.edit_info_updated, Toast.LENGTH_SHORT).show()
                    leave()
                }.onFailure {
                    android.util.Log.w("SongEditor", "could not write ${file.uri}", it)
                    failure = if (it is FileLeftDamaged) R.string.edit_info_write_damaged else R.string.edit_info_write_failed
                }
            }
            busy = false
        }
    }

    var awaitingGrant by rememberSaveable { mutableStateOf(false) }
    val systemGrant = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (!awaitingGrant) return@rememberLauncherForActivityResult
        awaitingGrant = false
        if (result.resultCode == Activity.RESULT_OK) write() else failure = R.string.edit_info_write_refused
    }
    val storageGrant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) write() else failure = R.string.edit_info_write_refused
    }

    fun updateSong() {
        val file = session.loaded?.file ?: return
        if (busy) return
        focus.clearFocus()
        when (val access = SongFiles.access(context, file)) {
            WriteAccess.Granted -> write()
            WriteAccess.NeedsStoragePermission -> storageGrant.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            is WriteAccess.Ask -> {
                awaitingGrant = true
                systemGrant.launch(IntentSenderRequest.Builder(access.sender).build())
            }
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { cropping = it }

    PlayerBackHandler(enabled = true, onBack = ::back)

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (1f - entry.value) * size.height * 0.08f
                alpha = entry.value.coerceIn(0f, 1f)
            }
            .background(MaterialTheme.colorScheme.background)
            // Nothing under the page is touched through it.
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { focus.clearFocus() },
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::back) {
                    Icon(SfIcons.ArrowBack, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(
                    text = stringResource(R.string.edit_info),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            val loaded = session.loaded
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (loaded == null) {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Cover(session, matches, onChoosePhoto = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                    for (group in listOf(
                        listOf(SongField.TITLE, SongField.ARTIST, SongField.ALBUM, SongField.ALBUM_ARTIST),
                        listOf(SongField.GENRE, SongField.YEAR, SongField.TRACK, SongField.DISC),
                    )) {
                        SettingsGroup {
                            group.forEachIndexed { index, field ->
                                if (index > 0) RowDivider(ROW_INSET)
                                FieldRow(
                                    field = field,
                                    value = session.form.value(field),
                                    onChange = { session.form = session.form.with(field, it) },
                                    onFocus = { has ->
                                        if (has) focused = field else if (focused == field) focused = null
                                    },
                                )
                                if (focused == field) {
                                    Suggestions(session, field, matches)
                                }
                            }
                        }
                    }
                    if (loaded.restorable) {
                        SettingsGroup {
                            Text(
                                text = stringResource(R.string.edit_info_restore),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) {
                                        scope.launch {
                                            SongEditStore.store(context, session.song, null)
                                            leave()
                                        }
                                    }
                                    .padding(horizontal = ROW_INSET, vertical = 15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = GROUP_INSET, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ready = loaded != null && !busy && session.form.isValid
                if (loaded?.file != null) {
                    OutlinedButton(
                        onClick = ::updateSong,
                        enabled = ready && session.differs,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.edit_info_update_song), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Button(
                    onClick = ::save,
                    enabled = ready && session.changed,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.save), maxLines = 1)
                    }
                }
            }
        }
    }

    cropping?.let { uri ->
        CoverCropper(
            uri = uri,
            outputSide = 1000,
            onCancel = { cropping = null },
            onCropped = {
                cropping = null
                session.picked = PickedCover.Photo(it)
            },
            onFailed = {
                cropping = null
                failure = R.string.edit_info_cover_failed
            },
        )
    }
    if (asking) {
        GlassAlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.sheet_discard_title)) },
            text = { Text(stringResource(R.string.sheet_discard_message)) },
            confirmButton = {
                AlertTextButton(onClick = { asking = false; leave() }) {
                    Text(stringResource(R.string.sheet_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { AlertTextButton(onClick = { asking = false }) { Text(stringResource(R.string.sheet_keep_editing)) } },
            glass = false,
        )
    }
    failure?.let { message ->
        GlassAlertDialog(
            onDismissRequest = { failure = null },
            text = { Text(stringResource(message)) },
            confirmButton = { AlertTextButton(onClick = { failure = null }) { Text(stringResource(android.R.string.ok)) } },
            glass = false,
        )
    }
}

@Composable
private fun Cover(session: SongEditorSession, matches: List<Song>, onChoosePhoto: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(196.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            when (val picked = session.picked) {
                is PickedCover.Photo -> androidx.compose.foundation.Image(
                    bitmap = remember(picked) { picked.bitmap.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> AsyncImage(
                    model = (picked as? PickedCover.Address)?.url ?: session.form.cover?.artworkAt(600),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        TextButton(onClick = onChoosePhoto) { Text(stringResource(R.string.cover_choose_photo)) }
        val offers = remember(matches) { matches.mapNotNull { it.thumbnailUrl?.artworkAt(1000) }.distinct().take(COVER_OFFERS) }
        if (offers.isNotEmpty()) {
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = GROUP_INSET),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(offers, key = { it }) { url ->
                    val chosen = (session.picked as? PickedCover.Address)?.url == url
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(2.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { session.picked = PickedCover.Address(url) },
                    )
                }
            }
        }
    }
}

private fun label(field: SongField): Int = when (field) {
    SongField.TITLE -> R.string.edit_info_title
    SongField.ARTIST -> R.string.edit_info_artist
    SongField.ALBUM -> R.string.edit_info_album
    SongField.ALBUM_ARTIST -> R.string.edit_info_album_artist
    SongField.GENRE -> R.string.edit_info_genre
    SongField.YEAR -> R.string.edit_info_year
    SongField.TRACK -> R.string.edit_info_track
    SongField.DISC -> R.string.edit_info_disc
}

@Composable
private fun FieldRow(field: SongField, value: String, onChange: (String) -> Unit, onFocus: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 10.dp)) {
        Text(
            text = stringResource(label(field)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                keyboardType = if (field.number) KeyboardType.Number else KeyboardType.Text,
            ),
            modifier = Modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) },
        )
    }
}

/** The values the matches give for the focused field. Each can also bring everything else its match says. */
@Composable
private fun Suggestions(session: SongEditorSession, field: SongField, matches: List<Song>) {
    for (value in fieldSuggestions(matches, field, session.form.value(field))) {
        val match = matches.first { it.suggestionFor(field) == value }
        RowDivider(ROW_INSET)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { session.form = session.form.with(field, value) }
                .padding(start = ROW_INSET + 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = listOfNotNull(match.title, match.artist, match.albumName).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = {
                session.form = session.form.filledFrom(match)
                match.thumbnailUrl?.artworkAt(1000)?.let { session.picked = PickedCover.Address(it) }
            }) { Text(stringResource(R.string.edit_info_fill_all), maxLines = 1) }
        }
    }
}

/** Whether [file] already carries the whole of [stored], so that Auden's own copy of it adds nothing. */
private suspend fun fileSays(context: Context, file: SongFile, stored: TrackEditEntity): Boolean {
    val cover = withContext(Dispatchers.IO) { SongEditStore.coverFile(context, stored.cover)?.readBytes() }
    if (stored.cover != null && cover == null) return false
    return SongFiles.alreadySays(context, file, tagChanges(stored, cover))
}
