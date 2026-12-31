package com.music.bitchord.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.CustomFonts
import com.music.bitchord.ui.components.DeleteRequest
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.theme.BuiltInFont
import com.music.bitchord.ui.theme.appFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The name of the face saved as [id], as the settings show it. */
@Composable
internal fun appFontName(context: Context, id: String): String {
    val builtIn = BuiltInFont.entries.firstOrNull { it.id == id }
    return when {
        builtIn == BuiltInFont.SYSTEM -> stringResource(R.string.font_system)
        builtIn != null -> builtIn.label.orEmpty()
        else -> CustomFonts.list(context).firstOrNull { it.id == id }?.name ?: BuiltInFont.INTER.label.orEmpty()
    }
}

/**
 * The body of the Font page: a few words in the face in use, the faces to choose from, and the switch for the heavy weights.
 */
@Composable
internal fun FontSettings(onConfirmDelete: (DeleteRequest) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected by AppSettings.appFont.collectAsStateWithLifecycle()
    val bold by AppSettings.appFontBold.collectAsStateWithLifecycle()
    var imported by remember { mutableStateOf(CustomFonts.list(context)) }
    val failed = stringResource(R.string.font_import_failed)
    val deleteMessage = stringResource(R.string.font_delete_message)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val id = withContext(Dispatchers.IO) { CustomFonts.import(context, uri) }
            if (id == null) {
                Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
            } else {
                imported = CustomFonts.list(context)
                AppSettings.setAppFont(id)
            }
        }
    }

    SettingsGroup(topSpacing = 0.dp) {
        FontSample()
        // Opens on the face in use, however far along the row it sits.
        val carousel = rememberLazyListState(
            initialFirstVisibleItemIndex = remember {
                (BuiltInFont.entries.map { it.id } + imported.map { it.id }).indexOf(selected).coerceAtLeast(0)
            },
        )
        LazyRow(
            state = carousel,
            contentPadding = PaddingValues(start = ROW_INSET, end = ROW_INSET, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(BuiltInFont.entries.toList(), key = { it.id }) { font ->
                FontTile(
                    family = remember(font, bold) { appFontFamily(context, font.id, bold) },
                    name = font.label ?: stringResource(R.string.font_system),
                    colors = CARD_COLORS.getValue(font.id),
                    selected = selected == font.id,
                    onClick = { AppSettings.setAppFont(font.id) },
                )
            }
            items(imported, key = { it.id }) { font ->
                val deleteTitle = stringResource(R.string.font_delete_title, font.name)
                FontTile(
                    family = remember(font, bold) { appFontFamily(context, font.id, bold) },
                    name = font.name,
                    colors = importedColors(imported.indexOf(font)),
                    note = stringResource(R.string.font_custom),
                    selected = selected == font.id,
                    onClick = { AppSettings.setAppFont(font.id) },
                    onLongClick = {
                        onConfirmDelete(
                            DeleteRequest(deleteTitle, deleteMessage) {
                                if (AppSettings.appFont.value == font.id) AppSettings.setAppFont(BuiltInFont.INTER.id)
                                CustomFonts.delete(context, font.id)
                                imported = CustomFonts.list(context)
                            },
                        )
                    },
                )
            }
            item(key = "add") {
                // Font files are reported under all sorts of types, so any file may be picked and is then checked.
                FontTile(
                    family = null,
                    name = stringResource(R.string.font_add),
                    colors = null,
                    selected = false,
                    onClick = { picker.launch(arrayOf("*/*")) },
                )
            }
        }
        RowDivider(start = ROW_INSET)
        SettingsRow(
            title = stringResource(R.string.font_bold),
            subtitle = stringResource(R.string.font_bold_subtitle),
            onClick = { AppSettings.setAppFontBold(!bold) },
            trailing = { IosSwitch(checked = bold, onCheckedChange = AppSettings::setAppFontBold) },
        )
    }
}

/** The colours each face is shown on: the ground, then the blobs melted into it. */
private val CARD_COLORS = mapOf(
    BuiltInFont.SYSTEM.id to listOf(Color(0xFF8D919A), Color(0xFFC8D2DE), Color(0xFFA1ADC0), Color(0xFFE4E9F0)),
    BuiltInFont.INTER.id to listOf(Color(0xFF7B90D6), Color(0xFF97DCFF), Color(0xFFAA97FF), Color(0xFF7AABFF)),
    BuiltInFont.GOOGLE_SANS.id to listOf(Color(0xFF73A999), Color(0xFFABF5C7), Color(0xFF70DBD0), Color(0xFFDCF7A0)),
    BuiltInFont.GOOGLE_SANS_FLEX.id to listOf(Color(0xFFDC9676), Color(0xFFFFE29D), Color(0xFFFFAA95), Color(0xFFFFC26E)),
    BuiltInFont.OUTFIT.id to listOf(Color(0xFF9781D1), Color(0xFFDBBFFF), Color(0xFFFFAAE7), Color(0xFFA2ABFF)),
    BuiltInFont.PLUS_JAKARTA.id to listOf(Color(0xFF719FB1), Color(0xFFA3F5EB), Color(0xFF81C2FF), Color(0xFF73DCD7)),
    BuiltInFont.PLAYFAIR.id to listOf(Color(0xFFBD7B8D), Color(0xFFFFCCB4), Color(0xFFFF92A3), Color(0xFFE596C2)),
    BuiltInFont.POPPINS.id to listOf(Color(0xFFCA80B3), Color(0xFFFFC6E5), Color(0xFFFFA0B5), Color(0xFFCCA0FF)),
    BuiltInFont.SPACE_MONO.id to listOf(Color(0xFF96A976), Color(0xFFF0F7AA), Color(0xFFABE595), Color(0xFFF7DC8C)),
)

private val IMPORTED_COLORS = listOf(
    listOf(Color(0xFF8686BE), Color(0xFFC0CEFF), Color(0xFFD7B5FF), Color(0xFF95DCFC)),
    listOf(Color(0xFFB2867C), Color(0xFFFFD8C3), Color(0xFFFFADA0), Color(0xFFF7CD97)),
    listOf(Color(0xFF789B97), Color(0xFFC6F5E3), Color(0xFF97DBE5), Color(0xFFB7E8AA)),
    listOf(Color(0xFF9F80B1), Color(0xFFF5D0FF), Color(0xFFFFB7D7), Color(0xFFB5ABFF)),
)

private fun importedColors(index: Int) = IMPORTED_COLORS[index.coerceAtLeast(0) % IMPORTED_COLORS.size]

private val TILE_SIZE_DP = 92.dp
private val TILE_CORNER = 22.dp

/**
 * One face of the carousel: "Aa" in it on a dark plate over the face's own gradient, and its name. The one in use
 * draws in a little and a ring of the app's accent closes round it. With no [family], the tile that adds one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FontTile(
    family: FontFamily?,
    name: String,
    colors: List<Color>?,
    selected: Boolean,
    onClick: () -> Unit,
    note: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = accentColor()
    val chosen by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 1f, stiffness = 300f), label = "fontTile")
    Column(
        modifier = Modifier.width(TILE_SIZE_DP).semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(TILE_SIZE_DP)
                .drawBehind {
                    val stroke = 2.5.dp.toPx()
                    drawRoundRect(
                        color = accent.copy(alpha = accent.alpha * chosen),
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(TILE_CORNER.toPx()),
                        style = Stroke(stroke),
                    )
                }
                .graphicsLayer {
                    val scale = 1f - 0.12f * chosen
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(TILE_CORNER))
                .background(scheme.onSurface.copy(alpha = 0.12f))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            if (colors != null) Blobs(colors, Modifier.matchParentSize())
            val plate = RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .size(60.dp)
                    .clip(plate)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(0.7.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.08f))), plate),
                contentAlignment = Alignment.Center,
            ) {
                if (family == null) {
                    Icon(Icons.Rounded.Add, contentDescription = name, tint = Color.White, modifier = Modifier.size(26.dp))
                } else {
                    Text("Aa", fontFamily = family, fontWeight = FontWeight.W600, fontSize = 26.sp, color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = name,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (note != null) {
            Text(note, fontSize = 11.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Blobs of colour melted together, as the player's backdrop is. */
@Composable
private fun Blobs(colors: List<Color>, modifier: Modifier) {
    Canvas(modifier.background(colors[0]).blur(13.dp, BlurredEdgeTreatment.Rectangle)) {
        fun blob(color: Color, x: Float, y: Float, wide: Float, tall: Float) = drawOval(
            color,
            topLeft = Offset(size.width * (x - wide / 2), size.height * (y - tall / 2)),
            size = Size(size.width * wide, size.height * tall),
        )
        drawRect(colors[0])
        blob(colors[3], 0.85f, 0.75f, 0.85f, 0.6f)
        blob(colors[2], 0.2f, 0.95f, 0.75f, 0.55f)
        blob(colors[1], 0.22f, 0.15f, 0.8f, 0.55f)
        blob(colors[2], 0.95f, 0.1f, 0.4f, 0.45f)
    }
}

/** A title and a line under it, in the face in use: a choice applies at once, so they need no type of their own. */
@Composable
private fun FontSample() {
    Column(
        Modifier
            .padding(ROW_INSET)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.font_sample_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            stringResource(R.string.font_sample_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
