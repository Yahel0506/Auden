package com.music.bitchord.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect

actual fun lensShader(code: String): LensShader? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // A phone whose compiler turns it down gets the plain thumb, not a crash.
        runCatching { AgslLensShader(code) }.onFailure { Log.e("LensShader", "not compiled", it) }.getOrNull()
    } else {
        null
    }

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslLensShader(code: String) : LensShader {
    private val shader = RuntimeShader(code)

    override fun set(name: String, vararg values: Float) = shader.setFloatUniform(name, values)

    override val brush by lazy { ShaderBrush(shader) }

    override fun effect(): RenderEffect =
        android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
}
