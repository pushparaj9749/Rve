package com.ankitmotion.core.effect

import com.ankitmotion.core.model.ElementType
import com.ankitmotion.core.model.EffectType
import com.ankitmotion.core.model.ParameterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AeTextureEffectCatalogTest {
    private val approvedNames = setOf(
        "S_TextureCells", "S_TextureChromaSpiral", "S_TextureFlux", "S_TextureFolded",
        "S_TextureLoops", "S_TextureMicro", "S_TextureMoire", "S_TextureNeurons",
        "S_TextureNoiseEmboss", "S_TextureNoisePaint", "S_TexturePlasma", "S_TextureSpots",
        "S_TextureTiles", "S_TextureWeave", "S_Caustics", "S_Clouds", "S_CloudsColorSmooth",
        "S_CloudsMultColor", "S_CloudsPerspective", "S_CloudsPsyko", "S_CloudsVortex",
        "S_Gradient", "S_GradientMulti", "S_GradientRadial", "S_Grid", "S_Grunge",
        "S_HalfTone", "S_HalfToneColor", "S_HalfToneRings", "S_NightSky", "S_PsykoBlobs",
        "S_PsykoStripes", "S_RomanTile", "S_Sparkles", "S_SparklesColor", "S_Grain",
        "S_GrainStatic", "S_FilmDamage", "S_TVDamage", "S_ScanLines", "S_ScanLinesMono"
    )

    @Test
    fun catalogContainsExactlyTheFortyOneApprovedNames() {
        assertEquals(41, AeTextureEffectCatalog.specs.size)
        assertEquals(approvedNames, AeTextureEffectCatalog.specs.map { it.name }.toSet())
        assertEquals(41, AeTextureEffectCatalog.specs.map { it.id }.toSet().size)
        assertTrue(AeTextureEffectCatalog.specs.all { it.id.startsWith("ae.") })
    }

    @Test
    fun registryExposesAllEffectsAndSharedShader() {
        val all = EffectRegistry.all()
        assertEquals(1_161, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        val registered = all.filter { it.category == "AE Effects" }
        assertEquals(41, registered.size)
        assertNotNull(EffectRegistry.shaders()["shader_ae_texture"])
        registered.forEachIndexed { index, definition ->
            val instance = EffectRegistry.createInstance(definition.id, index.toLong())
            assertNotNull(instance)
            assertEquals(definition.presets.single().properties, instance?.properties)
        }
    }

    @Test
    fun definitionsHaveUniqueControlsRangesAndImageVideoAffinity() {
        assertEquals(41, AeTextureEffectCatalog.definitions.size)
        AeTextureEffectCatalog.definitions.forEach { definition ->
            assertEquals("AE Effects", definition.category)
            assertEquals(EffectType.SHADER, definition.type)
            assertEquals(setOf(ElementType.IMAGE, ElementType.VIDEO), definition.affinity)
            assertFalse(definition.parameters.isEmpty())
            assertEquals(definition.parameters.size, definition.parameters.map { it.id }.toSet().size)
            assertNotNull(definition.renderPasses.singleOrNull { it.shaderId == "shader_ae_texture" })
            val defaults = definition.presets.single().properties
            definition.parameters.forEach { parameter ->
                assertFalse(parameter.defaultValue.isBlank())
                assertEquals(parameter.defaultValue, defaults[parameter.id])
                if (parameter.type == ParameterType.FLOAT) {
                    val value = parameter.defaultValue.toFloat()
                    assertTrue(value >= parameter.minValue!!)
                    assertTrue(value <= parameter.maxValue!!)
                }
            }
        }
    }
}
