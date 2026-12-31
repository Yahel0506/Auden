package com.music.bitchord.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.profile.ProfilePhoto
import dev.auden.profile.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Auden profile: its photo — or its initial — and its name, on the same plain card as the rest of the page. Touched,
 * the card itself becomes the place to change both, with what to save or drop them at its foot: nothing is kept until
 * it is saved, and going back drops it. The name is what people see in parties and in Connect. Nothing here belongs to
 * YouTube Music or Spotify.
 */
@Composable
internal fun AudenProfileCard() {
    val profile by ProfileStore.profile.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var editing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = editing) { editing = false }
    AnimatedContent(
        targetState = editing,
        transitionSpec = {
            fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(90)) using SizeTransform { _, _ -> tween(260) }
        },
        label = "profileCard",
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .clip(GroupShape)
            .background(scheme.surfaceVariant),
    ) { edits ->
        if (edits) ProfileEditor(onDone = { editing = false }) else ProfileRow(onEdit = { editing = true })
    }
    // Renaming moves the local room of someone with no Google account and nothing frozen: say so, only then.
    // Never on a phone, whose Connect room is its own (see dev.auden.connect.link).
    val current = profile
    val movesRoom = com.music.bitchord.BuildConfig.CONNECT_PLATFORM != "android" &&
        current != null && current.connectRoom == null
    Text(
        text = stringResource(if (movesRoom) R.string.profile_name_footer_room else R.string.profile_name_footer),
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET + 4.dp, top = 8.dp),
    )
}

/** The profile as it is: all of it opens the editor. */
@Composable
private fun ProfileRow(onEdit: () -> Unit) {
    val shown = dev.auden.profile.rememberProfileDisplay()
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.profile_edit), onClick = onEdit)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfilePortrait(ProfilePhoto.model(shown.photo), shown.name.takeUnless { shown.isPlaceholder }, 64.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                shown.name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.auden_account),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center,
        ) { Icon(SfIcons.Pencil, null, tint = scheme.onSurface, modifier = Modifier.size(16.dp)) }
    }
}

/** What the photo is to become once saved. */
private sealed interface PhotoEdit {
    data object Kept : PhotoEdit
    data object Removed : PhotoEdit
    class Picked(val picture: Bitmap) : PhotoEdit
}

/** The photo and the name to change, and the way out of it: saved with one button, dropped with the other. */
@Composable
private fun ProfileEditor(onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shown = dev.auden.profile.rememberProfileDisplay()
    // Empty for a profile still under its default name, which is then only suggested.
    val before = remember {
        ListenTogether.nickname().ifBlank { ProfileStore.profile.value?.takeUnless { it.nameIsDefault }?.name.orEmpty() }
    }
    var name by rememberSaveable { mutableStateOf(before) }
    var photo by remember { mutableStateOf<PhotoEdit>(PhotoEdit.Kept) }
    var saving by remember { mutableStateOf(false) }
    val pickPhoto = dev.auden.profile.rememberProfilePhotoPicker(onFramed = { photo = PhotoEdit.Picked(it) })
    // A name can be changed but not taken off: the profile always has one.
    val canSave = !saving && (name.isNotBlank() || before.isBlank())
    val save: () -> Unit = {
        if (canSave) {
            saving = true
            scope.launch {
                // Seen through even if the page is left meanwhile: half a save would lose the photo there was.
                val saved = withContext(NonCancellable) {
                    val kept = when (val edit = photo) {
                        PhotoEdit.Kept -> true
                        PhotoEdit.Removed -> {
                            ProfileStore.setPhoto(null)
                            withContext(Dispatchers.IO) { ProfilePhoto.clear(context) }
                            true
                        }
                        is PhotoEdit.Picked ->
                            withContext(Dispatchers.IO) { ProfilePhoto.save(context, edit.picture) }?.let(ProfileStore::setPhoto) != null
                    }
                    val wanted = name.trim()
                    if (kept && wanted.isNotEmpty() && wanted != before) ProfileStore.setName(wanted)
                    kept
                }
                saving = false
                if (saved) onDone() else Toast.makeText(context, R.string.setup_photo_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val picture: Any? = when (val edit = photo) {
        PhotoEdit.Kept -> ProfilePhoto.model(shown.photo)
        PhotoEdit.Removed -> null
        is PhotoEdit.Picked -> edit.picture
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.profile_photo_change), onClick = pickPhoto)) {
            ProfilePortrait(picture, name.takeIf { it.isNotBlank() } ?: shown.name.takeUnless { shown.isPlaceholder }, 96.dp)
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PhotoAction(stringResource(R.string.profile_photo_change), scheme.primary, pickPhoto)
            if (picture != null) {
                PhotoAction(stringResource(R.string.profile_photo_remove), scheme.onSurfaceVariant) { photo = PhotoEdit.Removed }
            }
        }
        Text(
            stringResource(R.string.name),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
        )
        PillTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            placeholder = shown.name,
            container = scheme.onSurface.copy(alpha = 0.08f),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EditorButton(
                label = stringResource(R.string.cancel),
                fill = scheme.onSurface.copy(alpha = 0.1f),
                ink = scheme.onSurface,
                enabled = !saving,
                modifier = Modifier.weight(1f),
                onClick = onDone,
            )
            EditorButton(
                label = stringResource(R.string.save),
                fill = scheme.primary,
                ink = scheme.onPrimary,
                enabled = canSave,
                modifier = Modifier.weight(1f),
                onClick = save,
            )
        }
    }
}

@Composable
private fun PhotoAction(label: String, color: Color, onClick: () -> Unit) = Text(
    label,
    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
    color = color,
    modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
)

@Composable
private fun EditorButton(label: String, fill: Color, ink: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier
        .alpha(if (enabled) 1f else 0.4f)
        .heightIn(min = 44.dp)
        .clip(CircleShape)
        .background(fill)
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
) {
    Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The photo in its round, or the [name]'s initial, or no one in particular. */
@Composable
private fun ProfilePortrait(photo: Any?, name: String?, side: Dp) {
    val scheme = MaterialTheme.colorScheme
    val round = Modifier.size(side).clip(CircleShape)
    if (photo != null) {
        AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = round)
        return
    }
    Box(round.background(scheme.outline), contentAlignment = Alignment.Center) {
        if (name == null) {
            Icon(SfIcons.Person, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(side * 0.44f))
        } else {
            Text(
                name.trim().take(1).uppercase(),
                color = scheme.onSurface,
                style = if (side > 80.dp) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineMedium,
            )
        }
    }
}
