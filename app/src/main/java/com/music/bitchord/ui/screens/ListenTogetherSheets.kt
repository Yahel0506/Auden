package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.GlassStepper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertBody
import com.music.bitchord.ui.components.AlertBox
import com.music.bitchord.ui.components.AlertError
import com.music.bitchord.ui.components.AlertHeader
import com.music.bitchord.ui.components.AlertWindow
import com.music.bitchord.ui.components.LocalPopupExit
import com.music.bitchord.ui.components.animatedExit
import com.music.bitchord.ui.components.SquirclePillShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.listentogether.PartyPreview
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.components.QrCode

/**
 * Which of the party alerts is up, if any.
 *
 * One nullable value rather than a boolean each: they are alternatives — a
 * create alert and a join one can never both be open — and a set of flags
 * that must not both be true is a bug waiting for the one path that sets the
 * second without clearing the first.
 */
internal sealed interface PartySheet {
    /** Name and size, then create. */
    data object Create : PartySheet

    /** Six cells, to look a party up. */
    data object JoinCode : PartySheet

    /**
     * Who is in the party this device is about to commit a slot to.
     *
     * [server] rides along because an invite may point at somebody's own
     * server, and the join that follows has to go to the same place the
     * preview came from.
     */
    data class Confirm(val preview: PartyPreview, val server: String?) : PartySheet

    /** A link and a square, for getting somebody else in. */
    data object Invite : PartySheet
}

/**
 * This device's own face, lit from behind.
 *
 * The glow is the whole of the decoration on the landing screen, and it is one
 * blurred circle rather than a pattern: the listener's picture is the subject,
 * and a field of shapes around it — the obvious thing to reach for — competes
 * with the one element that is actually about them.
 *
 * It breathes on a long, offset pair of animations so the rise and the fade do
 * not turn over together, which is what a single looping scale reads as: a
 * pulse rather than something lit.
 */
@Composable
internal fun GlowingAvatar(
    url: String?,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    glow: Color = MaterialTheme.colorScheme.primary,
) {
    val breathe = rememberInfiniteTransition(label = "partyGlow")
    val spread by breathe.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "partyGlowSpread",
    )
    val intensity by breathe.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            // Deliberately not the spread's period: equal periods make the
            // brightest frame always the widest one, which reads as one object
            // throbbing instead of light moving.
            animation = tween(3_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "partyGlowIntensity",
    )

    Box(
        modifier = modifier.size(size * 2.1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 1.75f)
                .scale(spread)
                // Blurred as well as faded to transparent: a radial gradient
                // alone bands visibly on the dark background at this size.
                //
                // Unbounded, which is the whole point: the default edge
                // treatment clips the blur to the layout rectangle, so a glow
                // that grows past its own box gets a straight edge sliced
                // across it — a round light inside a visible square, breathing
                // in and out of its own corners.
                .blur(28.dp, BlurredEdgeTreatment.Unbounded)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glow.copy(alpha = intensity),
                            glow.copy(alpha = intensity * 0.35f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
        )
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(size * 0.45f),
                )
            }
        }
    }
}

/**
 * What the screen is when there is no party yet.
 *
 * Two doors rather than one, and they are not equals: creating is the common
 * case and gets the filled button; joining is what somebody does who already
 * has a code, and a text button is enough for a person who arrived looking for
 * it.
 */
@Composable
internal fun PartyLanding(
    avatarUrl: String?,
    enabled: Boolean,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        GlowingAvatar(url = avatarUrl)
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.listen_together_landing_title),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.listen_together_landing_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onCreate,
            enabled = enabled,
            shape = SquirclePillShape(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                text = stringResource(R.string.listen_together_create_action),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = onJoin,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(
                text = stringResource(R.string.listen_together_join_existing),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The card each of these is on. [closing] is what to do once it has gone, for the ones that end by themselves: a party that
 * was made, a code that was found.
 */
@Composable
private fun PartyAlert(closing: (() -> Unit)?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertWindow(onDismiss = onDismiss, width = 320.dp) {
        val exit = LocalPopupExit.current
        LaunchedEffect(closing) { if (closing != null) exit?.invoke(closing) ?: closing() }
        content()
    }
}

/**
 * Name and size, asked once, before a party exists. Both can be changed afterwards from the party's own page.
 */
@Composable
internal fun CreatePartyAlert(
    avatarUrl: String?,
    /** Who the party will know this device as: set in Account and integrations, not here. */
    name: String,
    maxMembers: Int,
    onMaxMembersChange: (Int) -> Unit,
    busy: Boolean,
    enabled: Boolean,
    error: String?,
    closing: (() -> Unit)?,
    onDismiss: () -> Unit,
    onCreate: () -> Unit,
) {
    PartyAlert(closing, onDismiss) {
        AlertHeader(
            title = stringResource(R.string.listen_together_create),
            message = stringResource(R.string.listen_together_create_sheet_subtitle),
        )
        AlertBody {
            AlertBox { PartySheetName(avatarUrl, name) }
            AlertBox {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.listen_together_party_size),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "$maxMembers",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    GlassStepper(maxMembers, 2..10, onMaxMembersChange, enabled = enabled)
                }
            }
        }
        AlertError(error)
        AlertAction(
            label = stringResource(if (busy) R.string.listen_together_creating else R.string.listen_together_create_action),
            emphasised = true,
            enabled = enabled && !busy,
            onClick = onCreate,
        )
        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
    }
}

/** Who the party will know this device as, with where to change it. */
@Composable
private fun PartySheetName(avatarUrl: String?, name: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PartySheetAvatar(url = avatarUrl)
        Spacer(Modifier.width(ICON_GAP))
        Column {
            Text(
                text = stringResource(R.string.listen_together_as, name),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.listen_together_as_where),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The avatar as the sheets draw it — larger than a settings row's glyph. */
@Composable
private fun PartySheetAvatar(url: String?, size: Dp = 40.dp) {
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.5f),
            )
        }
    }
}

/**
 * Six characters, and the button that looks them up: what comes back is a party to *consider*, and [JoinConfirmAlert] is
 * where the slot is actually taken.
 */
@Composable
internal fun JoinPartyAlert(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    enabled: Boolean,
    error: String?,
    closing: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    PartyAlert(closing, onDismiss) {
        AlertHeader(
            title = stringResource(R.string.listen_together_join),
            message = stringResource(R.string.listen_together_code_hint),
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            PartyCodeField(
                code = code,
                onCodeChange = onCodeChange,
                enabled = enabled && !busy,
                onSubmit = onSubmit,
            )
        }
        Spacer(Modifier.height(16.dp))
        AlertError(error)
        AlertAction(
            label = stringResource(if (busy) R.string.listen_together_joining else R.string.listen_together_join_action),
            emphasised = true,
            enabled = enabled && !busy && code.length == ListenTogether.CODE_LENGTH,
            onClick = onSubmit,
        )
        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
    }
}

/**
 * The faces already in a party, overlapped, with a count for the rest.
 *
 * Three and a number rather than all of them: the row has to stay the same
 * width at two members and at ten, and past three faces nobody is identifying
 * anyone — they are reading "a few people", which the number says better.
 */
@Composable
internal fun MemberAvatarStack(
    members: List<Pair<String, String?>>,
    total: Int,
    modifier: Modifier = Modifier,
    faceSize: Dp = 52.dp,
    shown: Int = 3,
) {
    val faces = members.take(shown)
    val extra = (total - faces.size).coerceAtLeast(0)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy((-12).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        faces.forEach { (name, avatar) ->
            Box(
                modifier = Modifier
                    .size(faceSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar != null) {
                    AsyncImage(
                        model = avatar,
                        contentDescription = null,
                        modifier = Modifier.size(faceSize).clip(CircleShape),
                    )
                } else {
                    Text(
                        text = name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .size(faceSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extra",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/** The last step before a device slot is committed: who is in there. */
@Composable
internal fun JoinConfirmAlert(
    preview: PartyPreview,
    avatarUrl: String?,
    name: String,
    busy: Boolean,
    error: String?,
    closing: (() -> Unit)?,
    onDismiss: () -> Unit,
    onJoin: () -> Unit,
) {
    PartyAlert(closing, onDismiss) {
        MemberAvatarStack(
            members = preview.members.map { it.displayName to it.avatarUrl },
            total = preview.memberCount,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 22.dp),
        )
        AlertHeader(
            title = preview.hostName.takeIf { it.isNotBlank() }
                ?.let { stringResource(R.string.listen_together_join_question, it) }
                ?: stringResource(R.string.listen_together_join_question_unnamed),
            // Only when the server told us: one with no preview endpoint gives a code and nothing else, and "0 of 5
            // listening" would be made up. See ListenTogether.previewParty.
            message = if (preview.memberCount > 0) {
                stringResource(R.string.listen_together_listening, preview.memberCount, preview.maxMembers)
            } else {
                null
            },
        )
        AlertBody { AlertBox { PartySheetName(avatarUrl, name) } }
        Text(
            text = stringResource(R.string.listen_together_preview_footer),
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        AlertError(error)
        AlertAction(
            label = stringResource(
                when {
                    preview.isFull -> R.string.listen_together_full
                    busy -> R.string.listen_together_joining
                    else -> R.string.listen_together_join_action
                },
            ),
            emphasised = true,
            enabled = !busy && !preview.isFull,
            onClick = onJoin,
        )
        AlertAction(label = stringResource(R.string.listen_together_not_now), emphasised = false, onClick = animatedExit(onDismiss))
    }
}

/** How somebody else gets in: a square to point a camera at, a code to read aloud, or a link to send. */
@Composable
internal fun InviteAlert(
    code: String,
    link: String,
    onDismiss: () -> Unit,
    onShareLink: () -> Unit,
    onCopyCode: () -> Unit,
) {
    PartyAlert(closing = null, onDismiss = onDismiss) {
        AlertHeader(
            title = stringResource(R.string.listen_together_invite_title),
            message = stringResource(R.string.listen_together_scan_qr_subtitle),
        )
        QrCode(content = link, size = 172.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(
            text = code,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 6.dp, bottom = 8.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onCopyCode)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 3.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        AlertAction(
            label = stringResource(R.string.listen_together_share_link),
            emphasised = true,
            onClick = animatedExit(onShareLink),
        )
        AlertAction(label = stringResource(R.string.done), emphasised = false, onClick = animatedExit(onDismiss))
    }
}

/** @see ListenTogether.myAvatarUrl */
@Composable
internal fun rememberMyAvatar(): String? = ListenTogether.myAvatarUrl()
