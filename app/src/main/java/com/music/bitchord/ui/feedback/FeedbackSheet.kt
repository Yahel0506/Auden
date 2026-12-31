package com.music.bitchord.ui.feedback

import androidx.compose.ui.text.style.TextOverflow
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.feedback.FeedbackClient
import com.music.bitchord.data.feedback.FeedbackReport
import com.music.bitchord.data.feedback.FeedbackResult
import com.music.bitchord.data.feedback.FeedbackTag
import com.music.bitchord.data.feedback.FeedbackVideo
import com.music.bitchord.ui.components.FullSheet
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.LocalPopupExit
import com.music.bitchord.ui.components.SheetAction
import com.music.bitchord.ui.components.SheetBlock
import com.music.bitchord.ui.components.SheetLabel
import com.music.bitchord.ui.components.SheetNote
import com.music.bitchord.ui.components.SheetRule
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMAGES = 4
private const val MAX_DESCRIPTION = 4_000

/** A report to the developer. A description and at least one tag are what it takes to send one; the rest is optional. */
@Composable
fun FeedbackSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var tags by remember { mutableStateOf(emptySet<FeedbackTag>()) }
    var description by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var images by remember { mutableStateOf(emptyList<android.net.Uri>()) }
    var video by remember { mutableStateOf<android.net.Uri?>(null) }
    var videoTooLong by remember { mutableStateOf(false) }
    var logs by remember { mutableStateOf(true) }
    var device by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<FeedbackResult?>(null) }
    // The sheet's way out, taken from inside it: it goes down before it is gone.
    val leave = remember { arrayOf<((() -> Unit) -> Unit)?>(null) }

    // One picker for both: the pictures go to their places, and the first video short enough to its own.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_IMAGES + 1)) { picked ->
        scope.launch {
            val (videos, pictures) = picked.partition { context.contentResolver.getType(it)?.startsWith("video/") == true }
            images = (images + pictures).distinct().take(MAX_IMAGES)
            if (videos.isNotEmpty()) {
                val short = withContext(Dispatchers.IO) {
                    videos.firstOrNull { uri -> FeedbackVideo.durationMs(context, uri)?.let(FeedbackVideo::fits) == true }
                }
                videoTooLong = short == null
                if (short != null) video = short
            }
        }
    }
    val thumbnail by produceState<android.graphics.Bitmap?>(null, video) {
        value = video?.let { withContext(Dispatchers.IO) { FeedbackVideo.thumbnail(context, it) } }
    }

    fun send() {
        if (sending) return
        sending = true
        failure = null
        scope.launch {
            val result = FeedbackClient.send(context, FeedbackReport(description, tags, contact, images, video, logs, device))
            if (result == FeedbackResult.SENT) {
                Toast.makeText(context, R.string.feedback_sent, Toast.LENGTH_SHORT).show()
                leave[0]?.invoke(onDismiss) ?: onDismiss()
            } else {
                failure = result
                sending = false
            }
        }
    }

    FullSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.feedback_title),
        done = SheetAction(
            label = stringResource(R.string.feedback_send),
            icon = null,
            enabled = !sending && description.isNotBlank() && tags.isNotEmpty(),
            closes = false,
            onClick = ::send,
        ),
        unsaved = description.isNotBlank() || images.isNotEmpty() || video != null,
    ) {
        leave[0] = LocalPopupExit.current
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (sending) {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            failure?.let {
                SheetNote(
                    stringResource(
                        when (it) {
                            FeedbackResult.TOO_MANY -> R.string.feedback_error_too_many
                            FeedbackResult.TOO_LARGE -> R.string.feedback_error_too_large
                            FeedbackResult.IMAGE_UNREADABLE -> R.string.feedback_error_image
                            FeedbackResult.VIDEO_UNREADABLE -> R.string.feedback_error_video
                            else -> R.string.feedback_error
                        },
                    ),
                )
            }

            SheetLabel(stringResource(R.string.feedback_type))
            // A carousel: it runs off the edge of the sheet, past its gutters.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FeedbackTag.entries.forEach { tag ->
                    TagChip(stringResource(tag.label), tag.color, selected = tag in tags) {
                        tags = if (tag in tags) tags - tag else tags + tag
                    }
                }
            }

            SheetLabel(stringResource(R.string.feedback_description))
            SheetBlock {
                Field(
                    value = description,
                    onValueChange = { description = it.take(MAX_DESCRIPTION) },
                    hint = stringResource(R.string.feedback_description_hint),
                    modifier = Modifier.heightIn(min = 140.dp),
                )
            }

            SheetLabel(stringResource(R.string.feedback_images))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                video?.let {
                    Attachment(thumbnail, onRemove = { video = null }) {
                        Box(
                            Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(SfIcons.Play, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
                images.forEach { uri -> Attachment(uri, onRemove = { images = images - uri }) }
                if (images.size < MAX_IMAGES || video == null) {
                    Box(
                        Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(role = Role.Button) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(SfIcons.Add, stringResource(R.string.feedback_add_image), tint = accentColor(), modifier = Modifier.size(24.dp))
                    }
                }
            }

            if (videoTooLong) SheetNote(stringResource(R.string.feedback_video_too_long))

            SheetLabel(stringResource(R.string.feedback_include))
            SheetBlock {
                SwitchRow(stringResource(R.string.feedback_logs), stringResource(R.string.feedback_logs_note), logs) { logs = it }
                SheetRule()
                SwitchRow(stringResource(R.string.feedback_device), stringResource(R.string.feedback_device_note), device) { device = it }
            }

            SheetLabel(stringResource(R.string.feedback_contact))
            SheetBlock {
                Field(contact, { contact = it.take(100) }, stringResource(R.string.feedback_contact_hint), singleLine = true)
            }
        }
    }
}

/** A picked picture or video in the strip, with the cross that takes it off. */
@Composable
private fun Attachment(model: Any?, onRemove: () -> Unit, over: @Composable BoxScope.() -> Unit = {}) {
    Box(
        Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        AsyncImage(model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(84.dp))
        over()
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(role = Role.Button, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SfIcons.Close, stringResource(R.string.feedback_remove_image), tint = Color.White, modifier = Modifier.size(10.dp))
        }
    }
}

private val FeedbackTag.label: Int
    @StringRes get() = when (this) {
        FeedbackTag.BUG -> R.string.feedback_tag_bug
        FeedbackTag.IDEA -> R.string.feedback_tag_idea
        FeedbackTag.DESIGN -> R.string.feedback_tag_design
        FeedbackTag.PERFORMANCE -> R.string.feedback_tag_performance
        FeedbackTag.PLAYBACK -> R.string.feedback_tag_playback
        FeedbackTag.OTHER -> R.string.feedback_tag_other
    }

/** Each tag's own colour, on its outline and, once picked, washed over it. */
private val FeedbackTag.color: Color
    get() = when (this) {
        FeedbackTag.BUG -> Color(0xFFF2A7A2)
        FeedbackTag.IDEA -> Color(0xFFF2D99B)
        FeedbackTag.DESIGN -> Color(0xFFCDB4E8)
        FeedbackTag.PERFORMANCE -> Color(0xFFAEDCB9)
        FeedbackTag.PLAYBACK -> Color(0xFFA9CBEF)
        FeedbackTag.OTHER -> Color(0xFFC4C4CA)
    }

@Composable
private fun TagChip(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .background(if (selected) color.copy(alpha = 0.32f) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, color, CircleShape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .heightIn(min = 40.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
) {
    val style = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().padding(16.dp),
        textStyle = style,
        singleLine = singleLine,
        cursorBrush = SolidColor(accentColor()),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Text(hint, style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                field()
            }
        },
    )
}

@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(note, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        IosSwitch(checked = checked, onCheckedChange = onChange)
    }
}
