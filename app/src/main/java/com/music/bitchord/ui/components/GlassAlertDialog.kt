package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.R
import com.music.bitchord.ui.components.backdrop.backdrops.rememberCombinedBackdrop
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Text

/**
 * The app's alert for a window of its own — the place of Material's AlertDialog, in the look of the alerts drawn
 * in the page ([AlertScaffold]): the nav bar's glass at the tint's own strength, a centred title and message, the
 * answers stacked full width under capsules.
 *
 * A window of its own cannot be blurred by Haze, so the glass here samples the app's recorded backdrop as the rest of
 * the glass does.
 */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    /** The answer to press in the accent at full strength, not tinted: for a note that wants its first answer seen. */
    solidConfirm: Boolean = false,
    /** False over something the glass can't see: a plain slab. */
    glass: Boolean = true,
) {
    AlertWindow(onDismiss = onDismissRequest, modifier = modifier, glass = glass) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            title?.let {
                ProvideTextStyle(
                    MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.W600,
                        textAlign = TextAlign.Center,
                    ),
                ) { it() }
            }
            text?.let {
                Box(Modifier.padding(top = if (title != null) 6.dp else 0.dp)) {
                    ProvideTextStyle(
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Center,
                        ),
                    ) { it() }
                }
            }
        }
        // Each answer its own capsule, as [AlertAction] draws them: the one to press tinted in the accent, the other
        // on a soft grey. The buttons themselves are the caller's.
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = ALERT_ACTION_INSET, vertical = 3.dp)
                .clip(SquirclePillShape())
                .background(if (solidConfirm) accentColor() else accentColor().copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) { confirmButton() }
        dismissButton?.let {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ALERT_ACTION_INSET, vertical = 3.dp)
                    .clip(SquirclePillShape())
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { it() }
        }
    }
}

/**
 * The card of [GlassAlertDialog] with anything on it: for an alert asked for from within a page, which the glass is a
 * picture of. Over a sheet the glass sees the sheet as well, and it stands clear of the keyboard.
 */
@Composable
internal fun AlertWindow(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = ALERT_WIDTH,
    glass: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = rememberAlertMotion()
    val page = LocalView.current
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val clear = glass && !reduceDynamicBlur && isGlassSupported()
    val sheet = LocalSheetRecording.current.takeIf { clear }
    if (sheet != null) {
        DisposableEffect(sheet) {
            sheet.readers++
            onDispose { sheet.readers-- }
        }
    }
    val under = LocalAppBackdrop.current
    val backdrop = if (sheet == null) under else rememberCombinedBackdrop(under, sheet.backdrop)
    Dialog(
        onDismissRequest = { motion.exit(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The whole window, so the card's place in it is its place on the screen and the glass samples the right part of
        // the page. The window dims the page itself.
        MorphAlert(
            motion = motion,
            onDismiss = onDismiss,
            width = width,
            margin = 16.dp,
            backdrop = backdrop.takeIf { clear },
            page = page,
            scrim = Color.Transparent,
            modifier = modifier.imePadding(),
            content = content,
        )
    }
}

/** The welcome's own: that a backup replaces what there is, and how bringing it in went. It is over the app and its glass. */
@Composable
fun OnboardingBackupAlerts(asking: Boolean, onAsked: () -> Unit, onChooseFile: () -> Unit, status: String?, onStatusSeen: () -> Unit) {
    if (asking) {
        GlassAlertDialog(
            onDismissRequest = onAsked,
            title = { Text(stringResource(R.string.import_backup_title)) },
            text = { Text(stringResource(R.string.import_backup_warning)) },
            confirmButton = { AlertTextButton(onClick = { onAsked(); onChooseFile() }) { Text(stringResource(R.string.choose_file)) } },
            dismissButton = { AlertTextButton(onClick = onAsked) { Text(stringResource(R.string.cancel)) } },
            glass = false,
        )
    }
    if (status != null) {
        GlassAlertDialog(
            onDismissRequest = onStatusSeen,
            title = { Text(stringResource(R.string.import_backup_title)) },
            text = { Text(status) },
            confirmButton = { AlertTextButton(onClick = onStatusSeen) { Text(stringResource(R.string.done)) } },
            glass = false,
        )
    }
}
