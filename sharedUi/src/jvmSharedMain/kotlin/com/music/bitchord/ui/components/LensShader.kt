package com.music.bitchord.ui.components

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush

/** A shader over what a layer drew, which it reads as `content`. */
interface LensShader {
    fun set(name: String, vararg values: Float)

    /** The effect as the values stand now. */
    fun effect(): RenderEffect

    /** For one that reads no `content`: what it draws, as something to paint with. One brush, that goes by the values as they are set. */
    val brush: ShaderBrush
}

/** Null where there are no such shaders: Android before 13, and the desktop. */
expect fun lensShader(code: String): LensShader?
