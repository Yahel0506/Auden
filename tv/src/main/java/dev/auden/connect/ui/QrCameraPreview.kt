package dev.auden.connect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/** A TV links no computers and has no camera: this stands in for the phone's scanner, which the build leaves out. */
@Composable
internal fun QrCameraPreview(onText: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onUnavailable() }
}
