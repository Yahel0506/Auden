package dev.auden.connect.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.music.bitchord.R
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.connect.link.LinkCode
import dev.auden.connect.link.LinkFailure

/** The page that adds a device: scan the code it shows, type it, or show one here for it to read. */
@Composable
internal fun LinkScreen(session: LinkSession) {
    // Closing clears the session at once; the page on its way out keeps drawing where it was.
    var last by remember { mutableStateOf(session.state) }
    session.state?.let { last = it }
    val state = session.state ?: last ?: return
    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var granted by remember { mutableStateOf(cameraGranted(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        session.cameraDenied = !allowed
        session.cameraDeniedForGood = !allowed &&
            context.activity()?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
        if (!allowed) session.typeInstead()
    }
    // Back from the system's settings, where the camera may just have been allowed.
    LifecycleResumeEffect(Unit) {
        granted = cameraGranted(context)
        if (granted) session.cameraDenied = false
        onPauseOrDispose {}
    }
    val scanning = state.step == LinkStep.Entry && !state.typing && !state.showing
    LaunchedEffect(scanning, granted) {
        when {
            !scanning -> Unit
            !hasCamera || session.cameraBroken -> session.typeInstead()
            !granted && !session.askedCamera -> {
                session.askedCamera = true
                permission.launch(Manifest.permission.CAMERA)
            }
            !granted && session.cameraDenied -> session.typeInstead()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            IconButton(onClick = session::close, modifier = Modifier.padding(start = 8.dp)) {
                Icon(SfIcons.ArrowBack, contentDescription = stringResource(R.string.close))
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedContent(
                    targetState = state,
                    contentKey = { Triple(it.step::class, it.typing, it.showing) },
                    transitionSpec = {
                        fadeIn(spring(dampingRatio = 1f, stiffness = 300f)) togetherWith
                            fadeOut(spring(dampingRatio = 1f, stiffness = 300f))
                    },
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(bottom = 24.dp),
                    label = "linkStep",
                ) { shown ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when (val step = shown.step) {
                            LinkStep.Entry -> if (shown.showing) {
                                ShowStep(session, session.state?.shownCode ?: shown.shownCode, canScan = hasCamera && !session.cameraBroken)
                            } else if (shown.typing) {
                                TypeStep(
                                    session = session,
                                    typed = session.state?.typed ?: shown.typed,
                                    canScan = hasCamera && !session.cameraBroken,
                                    onScan = {
                                        session.scanInstead()
                                        // Asked again, unless Android would not show the question.
                                        if (!granted) session.askedCamera = false
                                        session.cameraDenied = false
                                    },
                                )
                            } else {
                                ScanStep(session, granted)
                            }
                            is LinkStep.Confirm -> {
                                Title(stringResource(R.string.link_confirm_title))
                                Message(stringResource(R.string.link_confirm_message))
                                Spacer(Modifier.height(24.dp))
                                AlertAction(stringResource(R.string.link_confirm_action), emphasised = true, onClick = session::confirm)
                                AlertAction(stringResource(R.string.cancel), emphasised = false, onClick = session::close)
                            }
                            LinkStep.Linking -> {
                                Spacer(Modifier.height(48.dp))
                                CircularProgressIndicator()
                                Spacer(Modifier.height(20.dp))
                                Message(stringResource(R.string.link_linking), announce = true)
                            }
                            is LinkStep.Linked -> LinkedStep(step.name, session::close)
                            is LinkStep.Failed -> {
                                Title(stringResource(R.string.link_failed_title))
                                Message(stringResource(step.reason.message()), announce = true)
                                Spacer(Modifier.height(24.dp))
                                if (step.reason == LinkFailure.TOO_MANY) {
                                    AlertAction(stringResource(R.string.close), emphasised = true, onClick = session::close)
                                } else {
                                    AlertAction(stringResource(R.string.link_try_again), emphasised = true, onClick = session::retry)
                                    if (!shown.typing || shown.showing) {
                                        AlertAction(
                                            stringResource(R.string.link_type_instead),
                                            emphasised = false,
                                            onClick = session::typeAnother,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanStep(session: LinkSession, granted: Boolean) {
    Title(stringResource(R.string.link_computer))
    Message(stringResource(R.string.link_scan_instructions))
    Spacer(Modifier.height(20.dp))
    val description = stringResource(R.string.link_camera_description)
    Box(
        Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black)
            .semantics { contentDescription = description },
    ) {
        if (granted) {
            QrCameraPreview(
                onText = session::scanned,
                onUnavailable = {
                    session.cameraBroken = true
                    session.typeInstead()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    Spacer(Modifier.height(20.dp))
    AlertAction(stringResource(R.string.link_show_here), emphasised = false, onClick = session::showHere)
    AlertAction(stringResource(R.string.link_type_instead), emphasised = false, onClick = session::typeInstead)
}

/** The code of this device, as a QR and in letters, for as long as it takes the other to read it. */
@Composable
private fun ShowStep(session: LinkSession, code: String?, canScan: Boolean) {
    Title(stringResource(R.string.link_show_title))
    Message(stringResource(R.string.link_show_instructions))
    Spacer(Modifier.height(20.dp))
    val description = stringResource(R.string.link_qr_description)
    // White whatever the theme is: a camera wants the dark on the light.
    Box(
        Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 260.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (code == null) {
            CircularProgressIndicator(color = Color.Black)
        } else {
            val modules = remember(code) { qrOf(linkAddress(code)) }
            Canvas(Modifier.fillMaxSize().padding(22.dp)) {
                val side = size.minDimension / modules.width
                for (y in 0 until modules.height) for (x in 0 until modules.width) {
                    // A hair over its square, so that no light shows between two that touch.
                    if (modules.get(x, y)) drawRect(Color.Black, Offset(x * side, y * side), Size(side + 0.5f, side + 0.5f))
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Text(
        text = code?.let { it.take(4) + " " + it.drop(4) }.orEmpty(),
        style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 4.sp, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(20.dp))
    if (canScan) AlertAction(stringResource(R.string.link_scan_instead), emphasised = false, onClick = session::scanInstead)
    AlertAction(stringResource(R.string.link_type_instead), emphasised = false, onClick = session::typeInstead)
}

@Composable
private fun TypeStep(session: LinkSession, typed: String, canScan: Boolean, onScan: () -> Unit) {
    val context = LocalContext.current
    Title(stringResource(R.string.link_computer))
    Message(stringResource(R.string.link_type_instructions))
    if (session.cameraDenied) {
        Spacer(Modifier.height(8.dp))
        Message(stringResource(R.string.link_camera_denied))
    }
    Spacer(Modifier.height(20.dp))
    val label = stringResource(R.string.link_code_label)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = typed,
        onValueChange = session::type,
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            letterSpacing = 4.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { session.submit() }),
        visualTransformation = FourAndFour,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 16.dp)
            .focusRequester(focus)
            .semantics { contentDescription = label },
    )
    Spacer(Modifier.height(20.dp))
    AlertAction(
        stringResource(R.string.link_confirm_action),
        emphasised = true,
        enabled = LinkCode.parse(typed) != null,
        onClick = session::submit,
    )
    if (session.cameraDenied && session.cameraDeniedForGood) {
        AlertAction(
            stringResource(R.string.link_open_settings),
            emphasised = false,
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
        )
    } else if (canScan) {
        AlertAction(stringResource(R.string.link_scan_instead), emphasised = false, onClick = onScan)
    }
    AlertAction(stringResource(R.string.link_show_here), emphasised = false, onClick = session::showHere)
}

@Composable
private fun LinkedStep(name: String, onDone: () -> Unit) {
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) { haptics.play(Haptic.ToggleOn) }
    Spacer(Modifier.height(48.dp))
    Icon(
        SfIcons.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(56.dp),
    )
    Spacer(Modifier.height(16.dp))
    Title(stringResource(R.string.link_linked, name), announce = true)
    Spacer(Modifier.height(24.dp))
    AlertAction(stringResource(R.string.done), emphasised = true, onClick = onDone)
}

@Composable
private fun Title(text: String, announce: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 24.dp).semantics {
            heading()
            if (announce) liveRegion = LiveRegionMode.Polite
        },
    )
}

@Composable
private fun Message(text: String, announce: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).semantics {
            if (announce) liveRegion = LiveRegionMode.Polite
        },
    )
}

private fun LinkFailure.message(): Int = when (this) {
    LinkFailure.BAD_CODE -> R.string.link_error_bad_code
    LinkFailure.NOT_FOUND -> R.string.link_error_not_found
    LinkFailure.NO_ANSWER -> R.string.link_error_no_answer
    LinkFailure.OFFLINE -> R.string.link_error_offline
    LinkFailure.UNSUPPORTED -> R.string.link_error_unsupported
    LinkFailure.TOO_MANY -> R.string.link_error_too_many
}

/** The code as it is shown, in two halves. */
private val FourAndFour = VisualTransformation { text ->
    val raw = text.text
    val shown = if (raw.length > 4) raw.substring(0, 4) + " " + raw.substring(4) else raw
    TransformedText(
        AnnotatedString(shown),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset > 4) offset + 1 else offset
            override fun transformedToOriginal(offset: Int) = if (offset > 4) offset - 1 else offset
        },
    )
}

private fun cameraGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

internal fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
