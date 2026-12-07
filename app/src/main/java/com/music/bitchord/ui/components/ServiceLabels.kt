package com.music.bitchord.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.sharedui.resources.ytmusic_logo
import com.music.bitchord.ui.icons.ServiceGlyphs
import org.jetbrains.compose.resources.painterResource
import com.music.bitchord.R
import dev.auden.library.Service

/** The name a service goes by on screen. */
@StringRes
fun serviceLabelRes(service: Service): Int = when (service) {
    Service.SPOTIFY -> R.string.spotify
    Service.YT_MUSIC -> R.string.transfer_yt_music
    Service.APPLE_MUSIC -> R.string.apple_music
    Service.TIDAL -> R.string.tidal
}

/** A service's own mark, sized to sit where a menu row's icon does. */
@Composable
fun ServiceLogo(service: Service, modifier: Modifier = Modifier) {
    val size = modifier.size(21.dp)
    when (service) {
        Service.YT_MUSIC -> Image(painterResource(Res.drawable.ytmusic_logo), null, size)
        Service.SPOTIFY -> Image(painterResource(Res.drawable.spotify_logo), null, size)
        Service.APPLE_MUSIC -> Image(androidx.compose.ui.res.painterResource(R.drawable.apple_music_logo), null, size)
        Service.TIDAL -> Icon(ServiceGlyphs.Tidal, null, size)
    }
}
