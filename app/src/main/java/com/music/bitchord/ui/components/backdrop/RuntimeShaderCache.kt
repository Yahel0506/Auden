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

import org.intellij.lang.annotations.Language

sealed interface RuntimeShaderCache {

    fun obtainRuntimeShader(key: String, @Language("AGSL") string: String): RuntimeShader
}

/**
 * Vendored change: one of each for the whole app. Making one compiles it, and every surface made its own. A shader's
 * uniforms are copied as it is drawn with or made an effect of, so whoever is given one sets all of them, on the main
 * thread, right before that.
 */
internal object SharedRuntimeShaders {

    private val shaders = java.util.concurrent.ConcurrentHashMap<String, RuntimeShader>()

    fun obtain(@Language("AGSL") code: String): RuntimeShader = shaders[code] ?: RuntimeShader(code).let {
        shaders.putIfAbsent(code, it) ?: it
    }
}

internal class RuntimeShaderCacheImpl : RuntimeShaderCache {

    override fun obtainRuntimeShader(key: String, string: String): RuntimeShader = SharedRuntimeShaders.obtain(string)
}
