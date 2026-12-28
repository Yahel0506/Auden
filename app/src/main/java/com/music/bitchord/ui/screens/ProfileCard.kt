package com.music.bitchord.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.ui.components.AlertTextButton
import com.music.bitchord.ui.components.GlassAlertDialog
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.profile.ProfilePhoto
import dev.auden.profile.ProfileStore

/**
 * The Auden profile, seen and edited in the one place: its photo — or its initial — with the way to change it on its
 * rim, over a wash of its own colours, and its name under it, which a tap turns into the field it is written in. The
 * name is what people see in parties and in Connect; it cannot be left empty, as the profile always has one. Nothing
 * here belongs to YouTube Music or Spotify.
 */
@Composable
internal fun AudenProfileCard() {
    val profile by ProfileStore.profile.collectAsStateWithLifecycle()
    val shown = dev.auden.profile.rememberProfileDisplay()
    val current = profile
    val photo = ProfilePhoto.model(shown.photo)
    val scheme = MaterialTheme.colorScheme
    var renaming by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .clip(GroupShape)
            .background(scheme.surfaceVariant),
    ) {
        // Below Android 12 there is no blur to make a wash of the photo: the card stays plain.
        if (photo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(56.dp, BlurredEdgeTreatment.Rectangle),
            )
            Box(Modifier.matchParentSize().background(scheme.surfaceVariant.copy(alpha = 0.62f)))
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfilePortrait(photo, shown.name.takeUnless { shown.isPlaceholder })
            Spacer(Modifier.height(16.dp))
            if (renaming) {
                val focus = remember { FocusRequester() }
                var name by remember { mutableStateOf(ListenTogether.nickname().ifBlank { current?.takeUnless { it.nameIsDefault }?.name.orEmpty() }) }
                LaunchedEffect(Unit) { focus.requestFocus() }
                PillTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(80)
                        if (name.isNotBlank()) ProfileStore.setName(name)
                    },
                    placeholder = shown.name,
                    container = scheme.onSurface.copy(alpha = 0.1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { renaming = false }),
                    modifier = Modifier.widthIn(max = 320.dp).focusRequester(focus),
                )
            } else {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .clickable(onClickLabel = stringResource(R.string.rename)) { renaming = true }
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The pencil's width again on this side, so that it is the name that is centred.
                    Spacer(Modifier.width(23.dp))
                    Text(
                        shown.name,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(SfIcons.Pencil, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                }
            }
            Text(
                stringResource(R.string.auden_account),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
    // Renaming moves the local room of someone with no Google account and nothing frozen: say so, only then.
    // Never on a phone, whose Connect room is its own (see dev.auden.connect.link).
    val movesRoom = com.music.bitchord.BuildConfig.CONNECT_PLATFORM != "android" &&
        current != null && current.connectRoom == null
    Text(
        text = stringResource(if (movesRoom) R.string.profile_name_footer_room else R.string.profile_name_footer),
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET + 4.dp, top = 8.dp),
    )
}

/** The photo in its round, or the [name]'s initial. With one set, a tap asks whether to change it or take it off. */
@Composable
private fun ProfilePortrait(photo: Any?, name: String?) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val pickPhoto = dev.auden.profile.rememberProfilePhotoPicker()
    var asking by remember { mutableStateOf(false) }
    Box(
        Modifier
            .menuAnchor()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.profile_photo_change),
            ) { if (photo == null) pickPhoto() else asking = true },
    ) {
        val round = Modifier.size(108.dp).clip(CircleShape).border(1.dp, scheme.onSurface.copy(alpha = 0.14f), CircleShape)
        if (photo != null) {
            AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = round)
        } else {
            Box(round.background(scheme.outline), contentAlignment = Alignment.Center) {
                if (name == null) {
                    Icon(SfIcons.Person, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                } else {
                    Text(name.trim().take(1).uppercase(), color = scheme.onSurface, style = MaterialTheme.typography.displayMedium)
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).size(32.dp).clip(CircleShape).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(SfIcons.Pencil, null, tint = scheme.onPrimary, modifier = Modifier.size(15.dp)) }
    }
    if (asking) {
        GlassAlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.profile_photo)) },
            confirmButton = {
                AlertTextButton(onClick = { asking = false; pickPhoto() }) { Text(stringResource(R.string.profile_photo_change)) }
            },
            dismissButton = {
                AlertTextButton(onClick = {
                    asking = false
                    ProfilePhoto.clear(context)
                    ProfileStore.setPhoto(null)
                }) { Text(stringResource(R.string.profile_photo_remove)) }
            },
        )
    }
}
