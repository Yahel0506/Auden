package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.icons.SfIcons

/**
 * The note shown once, on the first launch after the update that merged Local music and Cached songs into Downloads: the
 * point first (it is simpler, and all that plays offline is in one folder), then three short ones on why (offline mode), on
 * where the artists and albums went and on the filter, a line on where to take the folders back, and the two answers — go on
 * with it, or separate them again.
 */
@Composable
fun LibraryNotice(onDone: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    GlassAlertDialog(
        onDismissRequest = {
            AppSettings.markLibraryNoticeSeen()
            onDone()
        },
        title = {
            Text(
                stringResource(R.string.library_notice_title),
                color = onSurface,
                textAlign = TextAlign.Center,
                fontSize = 19.sp,
                fontWeight = FontWeight.W700,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Point(SfIcons.CloudOff, stringResource(R.string.library_notice_h1), stringResource(R.string.library_notice_t1))
                Point(SfIcons.Artist, stringResource(R.string.library_notice_h2), stringResource(R.string.library_notice_t2))
                Point(Icons.Rounded.FilterList, stringResource(R.string.library_notice_h3), stringResource(R.string.library_notice_t3))
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.library_notice_foot),
                    color = onSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        solidConfirm = true,
        confirmButton = {
            val accent = accentColor()
            AlertButton(
                stringResource(R.string.library_notice_ok),
                bold = true,
                color = if (accent.luminance() > 0.5f) Color.Black else Color.White,
            ) {
                AppSettings.markLibraryNoticeSeen()
                onDone()
            }
        },
        dismissButton = {
            AlertButton(stringResource(R.string.library_notice_separate), bold = false) {
                AppSettings.setSeparateLocalFolders(true)
                AppSettings.markLibraryNoticeSeen()
                onDone()
            }
        },
    )
}

/** One point: a round accent glyph, a short bold line, and a line under it. */
@Composable
private fun Point(icon: ImageVector, heading: String, text: String) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accentColor())
                .padding(7.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(heading, color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.W600, textAlign = TextAlign.Start)
            Text(
                text,
                color = onSurface.copy(alpha = 0.72f),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun AlertButton(label: String, bold: Boolean, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Text(
        text = label,
        modifier = Modifier.fillMaxWidth().clickable(onClick = animatedExit(onClick)).padding(vertical = 13.dp),
        textAlign = TextAlign.Center,
        fontSize = 16.sp,
        fontWeight = if (bold) FontWeight.W600 else FontWeight.W400,
        color = color,
    )
}
