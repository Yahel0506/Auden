package dev.auden.metadata.ui

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.AlertTextButton
import com.music.bitchord.ui.components.CoverCropper
import com.music.bitchord.ui.components.DropMenu
import com.music.bitchord.ui.components.FullSheet
import com.music.bitchord.ui.components.GlassAlertDialog
import com.music.bitchord.ui.components.IosMenuRow
import com.music.bitchord.ui.components.LocalPopupExit
import com.music.bitchord.ui.components.LocalSheetRecording
import com.music.bitchord.ui.components.SheetAction
import com.music.bitchord.ui.components.SheetBlock
import com.music.bitchord.ui.components.SheetRule
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.metadata.SongField
import dev.auden.metadata.SongFiles
import dev.auden.metadata.SuggestionSearch
import dev.auden.metadata.WriteAccess
import dev.auden.metadata.bestMatch
import dev.auden.metadata.fieldSuggestions
import dev.auden.metadata.filledFrom
import dev.auden.metadata.suggestionQuery
import dev.auden.profile.Profiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SUGGEST_DEBOUNCE_MS = 400L
private const val COVER_OFFERS = 8

/** About as long as the sheet takes to come up: what is read for it lands after that. */
private const val SHEET_UP_MS = 350L

private val COVER_SIDE = 180.dp
private val OFFER_SIDE = 64.dp

/**
 * The "Edit info" sheet, over whatever it was opened from, the player included.
 *
 * @param onRewritten a file was written: its address, and whether its audio stayed where it was.
 */
@Composable
fun SongEditorHost(onRewritten: (uri: String, audioInPlace: Boolean) -> Unit) {
    val session = SongEditorRequest.pending ?: return
    key(session) { SongEditorSheet(session, onRewritten) }
}

@Composable
private fun SongEditorSheet(session: SongEditorSession, onRewritten: (String, Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    val activity = LocalContext.current
    val scope = rememberCoroutineScope()
    val rewritten by rememberUpdatedState(onRewritten)
    var menu by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<android.net.Uri?>(null) }
    // Taken from inside the sheet, whose window has its own focus.
    val clearFocus = remember { arrayOf<(() -> Unit)?>(null) }

    LaunchedEffect(session) {
        if (session.loaded != null) return@LaunchedEffect
        val read = async(Dispatchers.IO) { session.read(context) }
        delay(SHEET_UP_MS)
        session.show(context, read.await())
    }
    LaunchedEffect(session) {
        snapshotFlow { session.loaded?.let { suggestionQuery(session.fields.form) } }.collectLatest { query ->
            if (query == null) return@collectLatest
            // Not for every letter; what is there as the sheet opens is asked for at once.
            if (session.matches != null) delay(SUGGEST_DEBOUNCE_MS)
            session.matches = SuggestionSearch.matches(query)
        }
    }

    // Written here, outside the sheet's window, so the answer finds its way back after the activity is made again.
    var awaitingGrant by rememberSaveable { mutableStateOf(false) }
    fun write() = session.saveInFile(context) { uri, inPlace -> rewritten(uri, inPlace) }
    fun refused() {
        session.busy = false
        session.failure = R.string.edit_info_write_refused
    }
    val systemGrant = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (!awaitingGrant) return@rememberLauncherForActivityResult
        awaitingGrant = false
        if (result.resultCode == Activity.RESULT_OK) write() else refused()
    }
    val storageGrant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) write() else refused()
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { cropping = it }

    fun writeToFile() {
        val file = session.loaded?.file ?: return
        session.busy = true
        scope.launch {
            runCatching {
                when (val access = withContext(Dispatchers.IO) { SongFiles.access(activity, file) }) {
                    WriteAccess.Granted -> write()
                    WriteAccess.NeedsStoragePermission -> storageGrant.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    is WriteAccess.Ask -> {
                        awaitingGrant = true
                        systemGrant.launch(IntentSenderRequest.Builder(access.sender).build())
                    }
                }
            }.onFailure {
                session.busy = false
                session.failure = R.string.edit_info_write_failed
            }
        }
    }

    val choices by remember(session) { derivedStateOf { session.choices() } }
    val unsaved by remember(session) { derivedStateOf { session.unsaved } }

    FullSheet(
        onDismiss = SongEditorRequest::close,
        title = stringResource(R.string.edit_info),
        done = SheetAction(
            label = stringResource(R.string.save),
            icon = null,
            enabled = !session.busy && choices.any,
            closes = false,
            busy = session.busy,
            opensMenu = true,
            onClick = {
                clearFocus[0]?.invoke()
                // With no file to write there is nothing to choose.
                if (session.loaded?.file == null) session.saveInAuden(context) else menu = true
            },
        ),
        unsaved = unsaved,
        over = {
            SaveMenu(
                open = menu,
                choices = { choices },
                onDismiss = { menu = false },
                onAuden = { menu = false; session.saveInAuden(context) },
                onFile = { menu = false; writeToFile() },
            )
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
                        session.failure = R.string.edit_info_cover_failed
                    },
                )
            }
            session.failure?.let { message ->
                GlassAlertDialog(
                    onDismissRequest = { session.failure = null },
                    text = { Text(stringResource(message)) },
                    confirmButton = {
                        AlertTextButton(onClick = { session.failure = null }) { Text(stringResource(android.R.string.ok)) }
                    },
                )
            }
        },
    ) {
        val focus = LocalFocusManager.current
        clearFocus[0] = { focus.clearFocus() }
        val exit = LocalPopupExit.current
        LaunchedEffect(session.done) {
            if (session.done) exit?.invoke(SongEditorRequest::close) ?: SongEditorRequest.close()
        }
        val focused = remember { mutableStateOf<SongField?>(null) }
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
                Cover(session) {
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                CoverOffers(session)
                Spacer(Modifier.height(20.dp))
                Fields(session, focused, listOf(SongField.TITLE, SongField.ARTIST, SongField.ALBUM, SongField.ALBUM_ARTIST))
                Spacer(Modifier.height(16.dp))
                Fields(session, focused, listOf(SongField.GENRE))
                Spacer(Modifier.height(16.dp))
                Numbers(session, focused)
                if (session.loaded?.restorable == true) {
                    Spacer(Modifier.height(16.dp))
                    SheetBlock {
                        Text(
                            stringResource(R.string.edit_info_restore),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !session.busy, role = Role.Button) { session.restore(context) }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                        )
                    }
                }
            }
            // While it works nothing on the sheet is to be touched.
            if (session.busy) Box(Modifier.fillMaxSize().swallowTouches())
        }
    }
}

private fun Modifier.swallowTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** The two ways of saving, out of the Save button, in the sheet's own window and over its own glass. */
@Composable
private fun SaveMenu(
    open: Boolean,
    choices: () -> dev.auden.metadata.SaveChoices,
    onDismiss: () -> Unit,
    onAuden: () -> Unit,
    onFile: () -> Unit,
) {
    val recording = LocalSheetRecording.current ?: return
    // The sheet is recorded from the first time the menu is asked for, its way back included.
    var wanted by remember { mutableStateOf(false) }
    if (open) wanted = true
    if (!wanted) return
    DisposableEffect(recording) {
        recording.readers++
        onDispose { recording.readers-- }
    }
    DropMenu(open = open, onDismiss = onDismiss, backdrop = recording.backdrop, menuWidth = 300.dp) {
        IosMenuRow(
            label = stringResource(R.string.edit_info_only_auden),
            description = stringResource(R.string.edit_info_only_auden_note),
            icon = SfIcons.LibraryMusic,
            enabled = choices().onlyAuden,
            onClick = onAuden,
        )
        IosMenuRow(
            label = stringResource(R.string.edit_info_in_file),
            description = stringResource(R.string.edit_info_in_file_note),
            icon = SfIcons.FileUpload,
            enabled = choices().inFile,
            onClick = onFile,
        )
    }
}

@Composable
private fun Cover(session: SongEditorSession, onChoosePhoto: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(COVER_SIDE).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            when (val picked = session.picked) {
                is PickedCover.Photo -> Image(
                    bitmap = remember(picked) { picked.bitmap.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> AsyncImage(
                    model = ((picked as? PickedCover.Address)?.url ?: session.fields.cover).artworkAt(600),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            stringResource(R.string.cover_choose_photo),
            fontSize = 15.sp,
            color = accentColor(),
            modifier = Modifier
                .padding(top = 12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(role = Role.Button, onClick = onChoosePhoto)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** The covers the sources have, a strip running off both edges. Its room is kept while they are on their way. */
@Composable
private fun CoverOffers(session: SongEditorSession) {
    val matches = session.matches
    val offers = remember(matches) {
        matches.orEmpty().mapNotNull { it.thumbnailUrl }.distinctBy { it.artworkAt(1000) }.take(COVER_OFFERS)
    }
    val online = remember { Profiles.answers.artworkOnline }
    Box(Modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 1f, stiffness = 300f))) {
        if (online && (matches == null || offers.isNotEmpty())) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(OFFER_SIDE),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(offers, key = { it }) { url ->
                    val full = url.artworkAt(1000) ?: url
                    val chosen = (session.picked as? PickedCover.Address)?.url == full
                    val shape = RoundedCornerShape(12.dp)
                    AsyncImage(
                        model = url.artworkAt(200),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(OFFER_SIDE)
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(2.dp, if (chosen) accentColor() else Color.Transparent, shape)
                            .clickable { session.picked = PickedCover.Address(full) },
                    )
                }
            }
        }
    }
}

@StringRes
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
private fun Fields(session: SongEditorSession, focused: MutableState<SongField?>, fields: List<SongField>) {
    SheetBlock {
        fields.forEachIndexed { index, field ->
            if (index > 0) SheetRule()
            Suggested(session, focused, listOf(field)) { Field(session, focused, field) }
        }
    }
}

@Composable
private fun Numbers(session: SongEditorSession, focused: MutableState<SongField?>) {
    val fields = listOf(SongField.YEAR, SongField.TRACK, SongField.DISC)
    SheetBlock {
        Suggested(session, focused, fields) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                fields.forEachIndexed { index, field ->
                    if (index > 0) {
                        Box(Modifier.width(0.5.dp).height(34.dp).background(MaterialTheme.colorScheme.outline))
                    }
                    Box(Modifier.weight(1f)) { Field(session, focused, field) }
                }
            }
        }
    }
}

/** [content], with what is suggested for whichever of [fields] has the focus under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Suggested(
    session: SongEditorSession,
    focused: MutableState<SongField?>,
    fields: List<SongField>,
    content: @Composable () -> Unit,
) {
    val here by remember(fields) { derivedStateOf { focused.value?.takeIf { it in fields } } }
    val into = remember { BringIntoViewRequester() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(into)) {
        content()
        here?.let { Chips(session, it) }
    }
    // Once, when the keyboard is up: the field and what is suggested for it, not only the line being typed in.
    LaunchedEffect(here) {
        if (here == null) return@LaunchedEffect
        delay(SHEET_UP_MS)
        into.bringIntoView()
    }
}

@Composable
private fun Field(session: SongEditorSession, focused: MutableState<SongField?>, field: SongField) {
    val text = session.fields[field]
    var typed by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // Filled from outside (a suggestion, the tags), the cursor goes to the end.
    val value = if (typed.text == text) typed else TextFieldValue(text, TextRange(text.length))
    val style = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value = value,
        onValueChange = {
            typed = it
            session.fields.type(field, it.text)
        },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(accentColor()),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            keyboardType = if (field.number) KeyboardType.Number else KeyboardType.Text,
        ),
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (it.isFocused) focused.value = field else if (focused.value == field) focused.value = null
        },
        // The name is part of the field, so touching it starts typing.
        decorationBox = { line ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    stringResource(label(field)),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.padding(top = 2.dp).heightIn(min = 22.dp)) { line() }
            }
        },
    )
}

/** What the matches say for [field], and everything the best of them says, each one tap away. */
@Composable
private fun Chips(session: SongEditorSession, field: SongField) {
    val matches = session.matches.orEmpty()
    if (matches.isEmpty()) return
    val values = fieldSuggestions(matches, field, session.fields[field])
    val best: Song = bestMatch(matches, session.fields[SongField.TITLE]) ?: return
    val cover = best.thumbnailUrl?.artworkAt(1000)
    val adds by remember(best, session) {
        derivedStateOf {
            val form = session.fields.form
            form.filledFrom(best) != form || (cover != null && (session.picked as? PickedCover.Address)?.url != cover)
        }
    }
    if (values.isEmpty() && !adds) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        values.forEach { value ->
            Chip(value, MaterialTheme.colorScheme.onSurface) { session.fields.type(field, value) }
        }
        if (adds) {
            Chip(stringResource(R.string.edit_info_fill_all), accentColor()) {
                session.fields.fill(session.fields.form.filledFrom(best))
                cover?.let { session.picked = PickedCover.Address(it) }
            }
        }
    }
}

@Composable
private fun Chip(label: String, ink: Color, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 14.sp,
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 240.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
