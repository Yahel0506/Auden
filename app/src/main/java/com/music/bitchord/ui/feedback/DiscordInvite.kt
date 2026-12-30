package com.music.bitchord.ui.feedback

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.music.bitchord.R
import com.music.bitchord.ui.components.AlertTextButton
import com.music.bitchord.ui.components.GlassAlertDialog
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.GROUP_INSET
import com.music.bitchord.ui.screens.GroupShape

private const val DISCORD_INVITE = "https://discord.gg/F5gzJRWMA"

/** Discord's own blurple. */
private val BLURPLE = Color(0xFF5865F2)

private const val PREFS = "auden_feedback"
private const val KEY_ASKED = "beta_discord_asked"

private fun openDiscord(context: Context) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, DISCORD_INVITE.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The banner at the foot of Settings. */
@Composable
fun DiscordBanner() {
    val context = LocalContext.current
    Row(
        Modifier
            .padding(horizontal = GROUP_INSET, vertical = 12.dp)
            .fillMaxWidth()
            .clip(GroupShape)
            .background(BLURPLE)
            .clickable(role = Role.Button) { openDiscord(context) }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_discord), contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.discord_banner_title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(stringResource(R.string.discord_banner_subtitle), fontSize = 13.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = 0.85f))
        }
        Spacer(Modifier.width(10.dp))
        Icon(SfIcons.ChevronRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/**
 * The invitation a listener gets on opening their first beta, and only that one: the answer is remembered, so later
 * betas don't ask again.
 */
@Composable
fun BetaDiscordAlert(enabled: Boolean) {
    if (!isBetaBuild || !enabled) return
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var asked by remember { mutableStateOf(prefs.getBoolean(KEY_ASKED, false)) }
    if (asked) return
    val answered = {
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        asked = true
    }
    GlassAlertDialog(
        onDismissRequest = answered,
        title = { Text(stringResource(R.string.discord_beta_title)) },
        text = { Text(stringResource(R.string.discord_beta_message)) },
        confirmButton = { AlertTextButton(onClick = { answered(); openDiscord(context) }) { Text(stringResource(R.string.discord_beta_join)) } },
        dismissButton = { AlertTextButton(onClick = answered) { Text(stringResource(R.string.discord_beta_later)) } },
        solidConfirm = true,
    )
}
