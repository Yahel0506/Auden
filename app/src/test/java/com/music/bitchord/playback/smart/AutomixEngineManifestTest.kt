package com.music.bitchord.playback.smart

import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class AutomixEngineManifestTest {
    private val manifest = AutomixEngine.parse(File("src/main/assets/automix-engine.json").readText())

    @Test
    fun theManifestNamesTheReleaseAndBothModels() {
        assertEquals("automix-engine-${manifest.version}", manifest.tag)
        assertEquals(setOf("beat_this_final0_q8.onnx", "vocals_umxhq_int8.onnx"), manifest.models.map { it.name }.toSet())
        // The models in the repo are what the manifest pins.
        for (model in manifest.models) assertEquals(model.bytes, File("src/main/assets/${model.name}").length())
    }

    @Test
    fun everyAbiTheAppIsBuiltForHasTheThreeLibraries() {
        assertEquals(setOf("arm64-v8a", "armeabi-v7a", "x86_64"), manifest.natives.keys)
        for ((_, natives) in manifest.natives) {
            assertEquals(
                setOf("libonnxruntime.so", "libbitchord_analysis.so", "libbitchord_loopmix.so"),
                natives.libs.map { it.name }.toSet(),
            )
            assertTrue(natives.archive.sha256.length == 64)
            assertTrue(natives.libs.all { it.sha256.length == 64 && it.bytes > 0 })
        }
    }
}
