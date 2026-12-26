package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.Backdrop

/**
 * A short menu a page asks for and the app draws, over the page: its glass is taken from the page, and drawn inside it
 * it would be sampling itself. It grows out of the button that was pressed, which has to carry [menuAnchor].
 */
object AppMenu {
    class Request(val anchor: Rect?, val content: @Composable ColumnScope.() -> Unit)

    var request by mutableStateOf<Request?>(null)
        private set

    /** To be called from the button's own click. What [content] shows of a setting it has to read itself. */
    fun open(content: @Composable ColumnScope.() -> Unit) {
        request = Request(MenuAnchor.consume(), content)
    }

    fun close() {
        request = null
    }
}

@Composable
fun AppMenuHost(backdrop: Backdrop) {
    val request = AppMenu.request
    IosMenuPopover(
        item = request,
        anchor = request?.anchor,
        onDismiss = AppMenu::close,
        backdrop = backdrop,
    ) { shown -> Column(Modifier.padding(vertical = 8.dp)) { shown.content(this) } }
}

/** A menu whose being up is its caller's own state, out of the button pressed just before [open] turned true. */
@Composable
fun DropMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    backdrop: Backdrop,
    menuWidth: Dp = IosMenuWidth,
    content: @Composable ColumnScope.() -> Unit,
) {
    val anchor = remember(open) { if (open) MenuAnchor.latest() else null }
    IosMenuPopover(
        item = if (open) Unit else null,
        anchor = anchor,
        onDismiss = onDismiss,
        backdrop = backdrop,
        menuWidth = menuWidth,
    ) { Column(Modifier.padding(vertical = 8.dp), content = content) }
}

/** One of several to choose from: ticked if it is the one in use. */
@Composable
fun MenuChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    IosMenuRow(label = label, icon = if (selected) Icons.Rounded.Check else null, onClick = onClick)
}
