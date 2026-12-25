package com.music.bitchord.ui.components

import androidx.compose.ui.graphics.RenderEffect

/** A shader over what a layer drew, which it reads as `content`. */
interface LensShader {
    fun set(name: String, vararg values: Float)

    /** The effect as the values stand now. */
    fun effect(): RenderEffect
}

/** Null where there are no such shaders: Android before 13, and the desktop. */
expect fun lensShader(code: String): LensShader?
