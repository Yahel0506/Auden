/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package com.music.bitchord.ui.components.backdrop

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density

interface Backdrop {

    val isCoordinatesDependent: Boolean

    fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)? = null
    )

    /**
     * Whether it is only ever seen blurred, or is small already: glass that grows over it keeps half the pixels of it each
     * way, which for a panel is most of the memory there is for it.
     */
    val isCoarse: Boolean get() = false

    /**
     * What [drawBackdrop] would draw at [coordinates], as something to compare: while it equals the last, what was
     * recorded and blurred of it still stands. Null where that can't be told, as of a page that is live.
     */
    fun picture(coordinates: LayoutCoordinates?): Any? = null
}
