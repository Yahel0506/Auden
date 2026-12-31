package com.music.bitchord.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.local.FolderRef
import com.music.bitchord.data.local.LocalMusicFilter
import com.music.bitchord.data.local.LocalMusicRules
import com.music.bitchord.data.local.LocalMusicSettings
import com.music.bitchord.data.local.LocalReadingRules
import com.music.bitchord.data.local.Verdict
import com.music.bitchord.data.local.foundFolders
import com.music.bitchord.data.local.pickedFolderPath
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.LargePageTitle
import com.music.bitchord.ui.components.rememberPageTitle
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val MIN_SECONDS = listOf(0, 15, 30, 60, 120, 180, 300)
private val MIN_SIZES_KB = listOf(0, 100, 500, 1024, 3072)

/** Each switch of "characters between artists", with what it splits on. */
private val SEPARATORS = listOf(
    "&" to listOf("&"),
    "," to listOf(","),
    ";" to listOf(";"),
    "/" to listOf("/"),
    "//" to listOf("//"),
    "feat. · ft. · featuring" to listOf(" ft. ", " feat. ", " featuring "),
    "x" to listOf(" x "),
    "+" to listOf("+"),
)

/** The words the Settings search finds "Music on this device" by, besides its title. */
@Composable
internal fun localMusicSearchWords(): Array<String> = arrayOf(
    "folder", "files", "offline", "podcast", "recording", "ringtone", "whatsapp", "telegram", "format", "artist",
    stringResource(R.string.local_music_device_about),
    stringResource(R.string.settings_block_local_folders),
    stringResource(R.string.local_music_left_out),
    stringResource(R.string.local_music_non_music),
    stringResource(R.string.local_music_non_music_about),
    stringResource(R.string.local_music_min_length),
    stringResource(R.string.local_music_min_size),
    stringResource(R.string.local_music_formats),
    stringResource(R.string.local_music_file_names),
    stringResource(R.string.local_music_album_artist),
    stringResource(R.string.local_music_articles),
    stringResource(R.string.local_music_separators),
    stringResource(R.string.local_music_read_again),
    stringResource(R.string.local_music_downloads),
)

/** "Music on this device" and the two lists opened from it. Lists, since a phone can hold thousands of files. */
@Composable
internal fun LocalMusicPage(
    section: SettingsCategory,
    contentPadding: PaddingValues,
    onOpenSection: (SettingsCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val rules by LocalMusicSettings.rules.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    val permitted = remember(refresh) { LocalMediaRepository.hasStoragePermission(context) }
    // The last answer stays up while the next one is read.
    val scan by produceState<LocalMediaRepository.LocalScan?>(null, rules, refresh) {
        value = LocalMediaRepository.scan(app)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val title = rememberPageTitle(stringResource(section.title))

    val unusable = stringResource(R.string.local_music_folder_unusable)
    fun picked(uri: Uri, keep: Boolean, add: (LocalMusicRules, FolderRef) -> LocalMusicRules) {
        val path = runCatching { pickedFolderPath(uri.authority, DocumentsContract.getTreeDocumentId(uri)) }.getOrNull()
        if (path == null) {
            Toast.makeText(context, unusable, Toast.LENGTH_SHORT).show()
            return
        }
        // Held on to for the folders that are read, whose cover and lyrics files are opened through it.
        if (keep) runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        LocalMusicSettings.update { add(it, FolderRef(path, uri.toString().takeIf { keep })) }
    }
    val include = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            picked(uri, keep = true) { r, folder ->
                r.copy(folders = r.folders.copy(included = r.folders.included.without(folder.path) + folder))
            }
        }
    }
    val exclude = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            picked(uri, keep = false) { r, folder ->
                r.copy(folders = r.folders.copy(excluded = r.folders.excluded.without(folder.path) + folder))
            }
        }
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { LargePageTitle(title) }
        when (section) {
            SettingsCategory.LOCAL_MUSIC_FOLDERS -> foundFolderRows(rules, scan)
            SettingsCategory.LOCAL_MUSIC_LEFT_OUT -> leftOutRows(rules, scan)
            else -> {
                item {
                    SettingsGroup(topSpacing = 0.dp) {
                        val found = scan
                        if (!permitted) {
                            SettingsRow(
                                title = stringResource(R.string.storage_required_read),
                                onClick = {
                                    permission.launch(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            Manifest.permission.READ_MEDIA_AUDIO
                                        } else {
                                            Manifest.permission.READ_EXTERNAL_STORAGE
                                        },
                                    )
                                },
                            )
                        } else {
                            SettingsRow(
                                title = if (found == null) {
                                    stringResource(R.string.local_music_reading)
                                } else {
                                    stringResource(R.string.local_music_count, found.songs.size, found.files.count { it.verdict != Verdict.SHOWN })
                                },
                            )
                        }
                        RowDivider(start = ROW_INSET)
                        SettingsRow(
                            title = stringResource(R.string.local_music_left_out),
                            onClick = { onOpenSection(SettingsCategory.LOCAL_MUSIC_LEFT_OUT) },
                        )
                        RowDivider(start = ROW_INSET)
                        SettingsRow(
                            title = stringResource(R.string.local_music_read_again),
                            trailing = {},
                            onClick = {
                                LocalMediaRepository.forgetScan()
                                refresh++
                                scope.launch { dev.auden.library.LibraryIndexer.sync(app) }
                            },
                        )
                    }
                }
                item {
                    FolderGroup(
                        header = stringResource(R.string.local_music_include),
                        folders = rules.folders.included,
                        empty = stringResource(R.string.local_music_include_none),
                        onAdd = { include.launch(null) },
                        onRemove = { gone ->
                            LocalMusicSettings.update { it.copy(folders = it.folders.copy(included = it.folders.included - gone)) }
                        },
                    )
                    FolderGroup(
                        header = stringResource(R.string.local_music_exclude),
                        folders = rules.folders.excluded,
                        empty = null,
                        onAdd = { exclude.launch(null) },
                        onRemove = { gone ->
                            LocalMusicSettings.update { it.copy(folders = it.folders.copy(excluded = it.folders.excluded - gone)) }
                        },
                    )
                    SettingsGroup(topSpacing = 14.dp) {
                        SwitchRow(
                            title = stringResource(R.string.local_music_downloads),
                            subtitle = stringResource(R.string.local_music_downloads_about),
                            checked = rules.folders.alwaysShowDownloads,
                            onChange = { on ->
                                LocalMusicSettings.update { it.copy(folders = it.folders.copy(alwaysShowDownloads = on)) }
                            },
                        )
                        RowDivider(start = ROW_INSET)
                        SettingsRow(
                            title = stringResource(R.string.local_music_found),
                            onClick = { onOpenSection(SettingsCategory.LOCAL_MUSIC_FOLDERS) },
                        )
                    }
                }
                item { LeaveOutGroup(rules.reading) }
                item {
                    val present = remember(scan) {
                        scan?.files.orEmpty().groupingBy { it.row.format }.eachCount().filterKeys { it.isNotEmpty() }.toSortedMap()
                    }
                    if (present.isNotEmpty()) {
                        SettingsGroup(header = stringResource(R.string.local_music_formats)) {
                            present.entries.forEachIndexed { index, (format, count) ->
                                if (index > 0) RowDivider(start = ROW_INSET)
                                val shown = LocalMusicFilter.showsFormat(rules.reading, format)
                                SwitchRow(
                                    title = format.uppercase(Locale.ROOT),
                                    subtitle = pluralStringResource(R.plurals.song_count_plural, count, count),
                                    checked = shown,
                                    onChange = { on ->
                                        reading {
                                            it.copy(
                                                formatsOn = if (on) it.formatsOn + format else it.formatsOn - format,
                                                formatsOff = if (on) it.formatsOff - format else it.formatsOff + format,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                item { ReadingGroups(rules.reading) }
            }
        }
    }
}

private fun reading(change: (LocalReadingRules) -> LocalReadingRules) =
    LocalMusicSettings.update { it.copy(reading = change(it.reading)) }

private fun List<FolderRef>.without(path: String) =
    filterNot { LocalMusicFilter.normalized(it.path) == LocalMusicFilter.normalized(path) }

/** `/storage/emulated/0/Music/Rock` as `Music/Rock`; a memory card keeps its name. */
private fun readable(path: String): String = path.removePrefix("/storage/emulated/0/").removePrefix("/storage/")

@Composable
private fun FolderGroup(
    header: String,
    folders: List<FolderRef>,
    empty: String?,
    onAdd: () -> Unit,
    onRemove: (FolderRef) -> Unit,
) {
    SettingsGroup(header = header) {
        if (folders.isEmpty() && empty != null) {
            SettingsRow(title = empty)
            RowDivider(start = ROW_INSET)
        }
        folders.forEach { folder ->
            SettingsRow(
                title = folder.path.substringAfterLast('/'),
                subtitle = readable(folder.path),
                trailing = { TextButton(onClick = { onRemove(folder) }) { Text(stringResource(R.string.local_music_remove)) } },
            )
            RowDivider(start = ROW_INSET)
        }
        SettingsRow(title = stringResource(R.string.local_music_add_folder), onClick = onAdd)
    }
}

@Composable
private fun LeaveOutGroup(reading: LocalReadingRules) {
    val off = stringResource(R.string.local_music_off)
    SettingsGroup(header = stringResource(R.string.local_music_leave)) {
        SwitchRow(
            title = stringResource(R.string.local_music_non_music),
            subtitle = stringResource(R.string.local_music_non_music_about),
            checked = reading.leaveOutNonMusic,
            onChange = { on -> reading { it.copy(leaveOutNonMusic = on) } },
        )
        RowDivider(start = ROW_INSET)
        StepSlider(
            title = stringResource(R.string.local_music_min_length),
            steps = MIN_SECONDS,
            current = reading.minSeconds,
            label = { if (it == 0) off else if (it < 60) "$it s" else "${it / 60} min" },
            onPick = { seconds -> reading { it.copy(minSeconds = seconds) } },
        )
        RowDivider(start = ROW_INSET)
        StepSlider(
            title = stringResource(R.string.local_music_min_size),
            steps = MIN_SIZES_KB,
            current = reading.minSizeKb,
            label = { if (it == 0) off else if (it < 1024) "$it KB" else "${it / 1024} MB" },
            onPick = { size -> reading { it.copy(minSizeKb = size) } },
        )
    }
}

/** A slider over a few set values. */
@Composable
private fun StepSlider(title: String, steps: List<Int>, current: Int, label: (Int) -> String, onPick: (Int) -> Unit) {
    val index = steps.indexOfLast { it <= current }.coerceAtLeast(0)
    SliderRow(
        title = title,
        value = label(current),
        sliderValue = index.toFloat(),
        onSliderValue = { value ->
            val next = steps[value.roundToInt().coerceIn(steps.indices)]
            if (next != current) onPick(next)
        },
        valueRange = 0f..(steps.size - 1).toFloat(),
        steps = steps.size - 2,
    )
}

@Composable
private fun ReadingGroups(reading: LocalReadingRules) {
    SettingsGroup(header = stringResource(R.string.local_music_how)) {
        SwitchRow(stringResource(R.string.local_music_file_names), null, reading.fileNameTags) { on ->
            reading { it.copy(fileNameTags = on) }
        }
        // The scanner only reads album artists from Android 11.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.local_music_album_artist), null, reading.albumArtist) { on ->
                reading { it.copy(albumArtist = on) }
            }
        }
        RowDivider(start = ROW_INSET)
        SwitchRow(stringResource(R.string.local_music_articles), null, reading.ignoreArticles) { on ->
            reading { it.copy(ignoreArticles = on) }
        }
    }
    SettingsGroup(header = stringResource(R.string.local_music_separators)) {
        SEPARATORS.forEachIndexed { index, (name, tokens) ->
            if (index > 0) RowDivider(start = ROW_INSET)
            SwitchRow(name, null, reading.separators.containsAll(tokens)) { on ->
                reading { it.copy(separators = if (on) (it.separators + tokens).distinct() else it.separators - tokens.toSet()) }
            }
        }
    }
}

private fun LazyListScope.foundFolderRows(rules: LocalMusicRules, scan: LocalMediaRepository.LocalScan?) {
    if (scan == null) {
        item { Note(stringResource(R.string.local_music_reading)) }
        return
    }
    val folders = foundFolders(rules, scan.files.map { it.row })
    itemsIndexed(folders, key = { _, folder -> folder.path }) { index, folder ->
        CardRow(index, folders.size) {
            SettingsRow(
                title = folder.path.substringAfterLast('/'),
                subtitle = readable(folder.path) + " · " +
                    pluralStringResource(R.plurals.song_count_plural, folder.songs, folder.songs),
                trailing = {
                    IosSwitch(
                        checked = !folder.excluded,
                        enabled = !folder.byParent,
                        onCheckedChange = { on ->
                            LocalMusicSettings.update {
                                val others = it.folders.excluded.without(folder.path)
                                it.copy(folders = it.folders.copy(excluded = if (on) others else others + FolderRef(folder.path)))
                            }
                        },
                    )
                },
            )
        }
    }
}

private fun LazyListScope.leftOutRows(rules: LocalMusicRules, scan: LocalMediaRepository.LocalScan?) {
    if (scan == null) {
        item { Note(stringResource(R.string.local_music_reading)) }
        return
    }
    val back = rules.folders.broughtBack.sorted()
    val left = scan.files.filter { it.verdict != Verdict.SHOWN }
    if (left.isEmpty()) item { Note(stringResource(R.string.local_music_nothing_left_out)) }
    itemsIndexed(left, key = { _, file -> file.row.uri }) { index, file ->
        CardRow(index, left.size) {
            val reason = if (file.verdict == Verdict.FORMAT) {
                stringResource(R.string.local_music_reason_format, file.row.format.uppercase(Locale.ROOT))
            } else {
                stringResource(file.verdict.reason)
            }
            SettingsRow(
                title = file.row.displayName.ifBlank { file.row.key.substringAfterLast('/') },
                subtitle = listOfNotNull(reason, file.row.path?.let { readable(it.substringBeforeLast('/')) }).joinToString(" · "),
                trailing = {
                    TextButton(
                        onClick = {
                            LocalMusicSettings.update { it.copy(folders = it.folders.copy(broughtBack = it.folders.broughtBack + file.row.key)) }
                        },
                    ) { Text(stringResource(R.string.local_music_bring_back)) }
                },
            )
        }
    }
    if (back.isNotEmpty()) {
        item { Header(stringResource(R.string.local_music_brought_back)) }
        itemsIndexed(back, key = { _, key -> "back:$key" }) { index, key ->
            CardRow(index, back.size) {
                SettingsRow(
                    title = key.substringAfterLast('/'),
                    subtitle = if (key.startsWith("/")) readable(key.substringBeforeLast('/')) else null,
                    trailing = {
                        TextButton(
                            onClick = {
                                LocalMusicSettings.update { it.copy(folders = it.folders.copy(broughtBack = it.folders.broughtBack - key)) }
                            },
                        ) { Text(stringResource(R.string.local_music_leave_out)) }
                    },
                )
            }
        }
    }
}

private val Verdict.reason: Int
    get() = when (this) {
        Verdict.EXCLUDED_FOLDER -> R.string.local_music_reason_excluded
        Verdict.OUTSIDE_FOLDERS -> R.string.local_music_reason_outside
        Verdict.RINGTONE -> R.string.local_music_reason_ringtone
        Verdict.NOTIFICATION -> R.string.local_music_reason_notification
        Verdict.ALARM -> R.string.local_music_reason_alarm
        Verdict.PODCAST -> R.string.local_music_reason_podcast
        Verdict.AUDIOBOOK -> R.string.local_music_reason_audiobook
        Verdict.RECORDING -> R.string.local_music_reason_recording
        Verdict.MESSAGING -> R.string.local_music_reason_messaging
        Verdict.TOO_SHORT -> R.string.local_music_reason_short
        Verdict.TOO_SMALL -> R.string.local_music_reason_small
        // FORMAT names the format, and is worded where it is drawn.
        Verdict.NOT_MUSIC, Verdict.FORMAT, Verdict.SHOWN -> R.string.local_music_reason_not_music
    }

/** One row of a card too long to be composed whole: the card's corners go to its first and last rows. */
@Composable
private fun CardRow(index: Int, count: Int, content: @Composable () -> Unit) {
    val top = if (index == 0) 24.dp else 0.dp
    val bottom = if (index == count - 1) 24.dp else 0.dp
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        content()
        if (index < count - 1) RowDivider(start = ROW_INSET)
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET, top = 26.dp, bottom = 8.dp),
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = GROUP_INSET + 4.dp),
    )
}
