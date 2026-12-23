package com.ankitmotion.core.effect

import com.ankitmotion.core.model.EffectDefinition
import com.ankitmotion.core.model.EffectPreset
import com.ankitmotion.core.model.EffectType
import com.ankitmotion.core.model.ElementType
import com.ankitmotion.core.model.ParameterSchema
import com.ankitmotion.core.model.ParameterType
import com.ankitmotion.core.model.PresetTiming
import com.ankitmotion.core.model.RenderPass

/** Procedural, clean-room texture and pattern effects exposed in the AE Effects section. */
object AeTextureEffectCatalog {
    enum class Style {
        CELLS, CHROMA_SPIRAL, FLUX, FOLDED, LOOPS, MICRO, MOIRE, NEURONS,
        NOISE_EMBOSS, NOISE_PAINT, PLASMA, SPOTS, TILES, WEAVE,
        CAUSTICS, CLOUDS, CLOUDS_COLOR_SMOOTH, CLOUDS_MULTI_COLOR,
        CLOUDS_PERSPECTIVE, CLOUDS_PSYKO, CLOUDS_VORTEX,
        GRADIENT, GRADIENT_MULTI, GRADIENT_RADIAL, GRID, GRUNGE,
        HALFTONE, HALFTONE_COLOR, HALFTONE_RINGS, NIGHT_SKY,
        PSYKO_BLOBS, PSYKO_STRIPES, ROMAN_TILE, SPARKLES, SPARKLES_COLOR,
        GRAIN, GRAIN_STATIC, FILM_DAMAGE, TV_DAMAGE, SCAN_LINES, SCAN_LINES_MONO
    }

    data class Spec(
        val name: String,
        val id: String,
        val style: Style,
        val description: String,
        val parameters: List<ParameterSchema>
    )

    private fun amount(default: Float = 0.65f) = float("amount", "Amount", default, 0f, 1f)
    private fun scale(default: Float = 1f) = float("scale", "Scale", default, 0.25f, 4f)
    private fun detail(default: Float = 4f) = float("detail", "Detail", default, 1f, 8f)
    private fun angle(default: Float = 0f) = float("angle", "Angle", default, 0f, 360f)
    private fun color(id: String, label: String, default: String) =
        ParameterSchema(id, label, ParameterType.COLOR, default)
    private fun bool(id: String, label: String, default: Boolean) =
        ParameterSchema(id, label, ParameterType.BOOLEAN, default.toString())
    private fun float(id: String, label: String, default: Float, min: Float, max: Float) =
        ParameterSchema(id, label, ParameterType.FLOAT, default.toString(), minValue = min, maxValue = max)

    private fun spec(
        name: String,
        style: Style,
        description: String,
        vararg parameters: ParameterSchema
    ): Spec {
        val idPart = name.removePrefix("S_")
            .replace(Regex("([a-z0-9])([A-Z])"), "\$1.\$2")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), ".")
            .trim('.')
        return Spec(name, "ae.$idPart", style, description, parameters.toList())
    }

    val specs: List<Spec> = listOf(
        spec("S_TextureCells", Style.CELLS, "A softly shaded cell texture with adjustable density and palette.",
            amount(0.55f), float("frequency", "Cell count", 12f, 3f, 48f), float("softness", "Edge softness", 0.25f, 0f, 1f),
            color("color1", "Cell color", "#38D7E8"), color("color2", "Edge color", "#142C54")),
        spec("S_TextureChromaSpiral", Style.CHROMA_SPIRAL, "A chromatic spiral pattern controlled by twist and frequency.",
            amount(0.65f), float("frequency", "Rings", 10f, 2f, 32f), float("twist", "Twist", 2f, -6f, 6f), angle(),
            color("color1", "Inner color", "#FF4E9B"), color("color2", "Outer color", "#32D7FF")),
        spec("S_TextureFlux", Style.FLUX, "Layered flowing bands with adjustable scale and detail.",
            amount(0.55f), scale(1.2f), detail(5f), float("flow", "Flow", 0.65f, 0f, 2f),
            color("color1", "Low color", "#172D79"), color("color2", "High color", "#42E8D1")),
        spec("S_TextureFolded", Style.FOLDED, "Folded geometric waves with variable fold count and angle.",
            amount(0.55f), float("folds", "Folds", 8f, 2f, 32f), float("depth", "Fold depth", 0.55f, 0f, 1f), angle(),
            color("color1", "Light fold", "#F4B85B"), color("color2", "Shadow fold", "#3D245C")),
        spec("S_TextureLoops", Style.LOOPS, "Nested luminous loops with ring width and count controls.",
            amount(0.65f), float("rings", "Ring count", 8f, 2f, 28f), float("thickness", "Thickness", 0.12f, 0.02f, 0.45f),
            color("color1", "Loop color", "#52E6FF"), color("color2", "Background color", "#15254D")),
        spec("S_TextureMicro", Style.MICRO, "Fine-grain micro texture with scale and detail controls.",
            amount(0.4f), scale(2f), detail(6f), float("contrast", "Texture contrast", 1.2f, 0f, 3f),
            color("color1", "Tint", "#B5E8FF")),
        spec("S_TextureMoire", Style.MOIRE, "Interference bands with editable frequency, angle, and line weight.",
            amount(0.55f), float("frequency", "Frequency", 42f, 8f, 120f), angle(15f), float("thickness", "Line width", 0.12f, 0.02f, 0.45f),
            color("color1", "Line color", "#E7F4FF")),
        spec("S_TextureNeurons", Style.NEURONS, "A branching node network with adjustable cell count and glow.",
            amount(0.65f), float("cellCount", "Node density", 12f, 3f, 36f), float("branchWidth", "Branch width", 0.08f, 0.02f, 0.3f),
            float("glow", "Glow", 0.45f, 0f, 1f), color("color1", "Node color", "#8B6CFF"), color("color2", "Branch color", "#37E4FF")),
        spec("S_TextureNoiseEmboss", Style.NOISE_EMBOSS, "A raised noise texture with controls for scale, height, and detail.",
            amount(0.6f), scale(2.3f), float("height", "Emboss height", 0.7f, 0f, 2f), detail(5f),
            color("color1", "Emboss tint", "#C7D7E8")),
        spec("S_TextureNoisePaint", Style.NOISE_PAINT, "Swirled, brush-like noise with adjustable brush size and detail.",
            amount(0.55f), float("brushSize", "Brush size", 0.5f, 0.1f, 2f), detail(5f), float("swirl", "Swirl", 0.6f, 0f, 2f),
            color("color1", "Paint color A", "#F47D59"), color("color2", "Paint color B", "#593AA8")),
        spec("S_TexturePlasma", Style.PLASMA, "A colorful plasma field with adjustable wave frequency and swirl.",
            amount(0.5f), float("frequency", "Frequency", 5f, 1f, 16f), float("swirl", "Swirl", 1f, 0f, 4f),
            color("color1", "Plasma color A", "#FF4FA3"), color("color2", "Plasma color B", "#42D9FF")),
        spec("S_TextureSpots", Style.SPOTS, "A field of soft spots with density, size, and edge softness controls.",
            amount(0.55f), float("frequency", "Spot density", 14f, 3f, 40f), float("size", "Spot size", 0.42f, 0.08f, 0.9f), float("softness", "Softness", 0.3f, 0f, 1f),
            color("color1", "Spot color", "#FFB54A"), color("color2", "Background tint", "#252B62")),
        spec("S_TextureTiles", Style.TILES, "A beveled repeating tile texture with row, column, and bevel controls.",
            amount(0.5f), float("columns", "Columns", 10f, 2f, 32f), float("rows", "Rows", 14f, 2f, 40f), float("bevel", "Bevel", 0.2f, 0f, 0.5f),
            color("color1", "Tile color", "#3B7197"), color("color2", "Grout color", "#132039")),
        spec("S_TextureWeave", Style.WEAVE, "Crossing woven threads with editable thread count and thickness.",
            amount(0.5f), float("threadCount", "Thread count", 18f, 4f, 48f), float("thickness", "Thread thickness", 0.18f, 0.03f, 0.45f), angle(),
            color("color1", "Thread color A", "#E7C889"), color("color2", "Thread color B", "#4A5B73")),

        spec("S_Caustics", Style.CAUSTICS, "Water-like caustic contours controlled by scale and distortion.",
            amount(0.55f), scale(1.6f), float("distortion", "Distortion", 0.8f, 0f, 2f), float("contrast", "Contrast", 1.2f, 0f, 3f),
            color("color1", "Caustic color", "#59F2D1"), color("color2", "Shadow color", "#123E73")),
        spec("S_Clouds", Style.CLOUDS, "Soft multi-octave clouds with adjustable scale and detail.",
            amount(0.5f), scale(1.2f), detail(5f), float("softness", "Softness", 0.5f, 0f, 1f),
            color("color1", "Cloud shadow", "#34539A"), color("color2", "Cloud highlight", "#D5E7FF")),
        spec("S_CloudsColorSmooth", Style.CLOUDS_COLOR_SMOOTH, "Smooth colored cloud forms with a soft transition control.",
            amount(0.55f), scale(1.4f), float("smoothness", "Smoothness", 0.65f, 0f, 1f),
            color("color1", "Cloud color A", "#34B7D3"), color("color2", "Cloud color B", "#A76CF1")),
        spec("S_CloudsMultColor", Style.CLOUDS_MULTI_COLOR, "Layered clouds mapped across a three-color palette.",
            amount(0.55f), scale(1.3f), detail(6f), color("color1", "Color A", "#2048B0"),
            color("color2", "Color B", "#F45B9A"), color("color3", "Color C", "#FFD46A")),
        spec("S_CloudsPerspective", Style.CLOUDS_PERSPECTIVE, "Cloud bands receding toward a horizon with perspective control.",
            amount(0.5f), scale(1.2f), float("perspective", "Perspective", 0.65f, 0f, 1.5f), detail(4f),
            color("color1", "Horizon color", "#242B74"), color("color2", "Cloud color", "#A9D5F6")),
        spec("S_CloudsPsyko", Style.CLOUDS_PSYKO, "High-energy cloud contours with turbulence and threshold controls.",
            amount(0.6f), scale(2f), float("turbulence", "Turbulence", 1.2f, 0f, 3f), float("threshold", "Threshold", 0.5f, 0f, 1f),
            color("color1", "Low color", "#FF3FA4"), color("color2", "High color", "#35D9F2")),
        spec("S_CloudsVortex", Style.CLOUDS_VORTEX, "Clouds twisted around a vortex with adjustable radius and twist.",
            amount(0.55f), scale(1.4f), float("twist", "Twist", 2.5f, -6f, 6f), float("radius", "Vortex radius", 0.65f, 0.1f, 1.5f),
            color("color1", "Vortex color A", "#2E57A8"), color("color2", "Vortex color B", "#F270D5")),
        spec("S_Gradient", Style.GRADIENT, "A two-color linear gradient with angle and blend controls.",
            amount(0.45f), angle(45f), float("blend", "Blend", 0.7f, 0f, 1f),
            color("color1", "Start color", "#2358D8"), color("color2", "End color", "#F768B4")),
        spec("S_GradientMulti", Style.GRADIENT_MULTI, "A three-stop gradient with adjustable angle and banding.",
            amount(0.5f), angle(90f), float("banding", "Banding", 0f, 0f, 1f),
            color("color1", "Color A", "#40D6D0"), color("color2", "Color B", "#8A5CF6"), color("color3", "Color C", "#FFB45E")),
        spec("S_GradientRadial", Style.GRADIENT_RADIAL, "A radial color falloff with radius and softness controls.",
            amount(0.45f), float("radius", "Radius", 0.7f, 0.1f, 1.5f), float("softness", "Softness", 0.55f, 0f, 1f),
            color("color1", "Center color", "#FFE67A"), color("color2", "Edge color", "#5545C9")),
        spec("S_Grid", Style.GRID, "A clean adjustable grid with independent row and column spacing.",
            amount(0.5f), float("columns", "Columns", 12f, 2f, 50f), float("rows", "Rows", 18f, 2f, 64f), float("lineWidth", "Line width", 0.08f, 0.01f, 0.4f),
            color("color1", "Grid color", "#65D9FF")),
        spec("S_Grunge", Style.GRUNGE, "Distressed flecks and scratches with scale and roughness controls.",
            amount(0.55f), scale(2f), float("roughness", "Roughness", 0.65f, 0f, 1f), float("contrast", "Contrast", 1.4f, 0f, 3f),
            color("color1", "Distress color", "#D6C2A4")),
        spec("S_HalfTone", Style.HALFTONE, "Monochrome halftone dots with editable size, angle, and threshold.",
            amount(0.7f), float("dotSize", "Dot size", 0.35f, 0.08f, 0.9f), angle(45f), float("threshold", "Threshold", 0.5f, 0f, 1f),
            color("color1", "Ink color", "#20232C")),
        spec("S_HalfToneColor", Style.HALFTONE_COLOR, "Color halftone dots with adjustable size and screen angle.",
            amount(0.7f), float("dotSize", "Dot size", 0.35f, 0.08f, 0.9f), angle(30f),
            color("color1", "Dot color A", "#FF4C61"), color("color2", "Dot color B", "#3B6CE1")),
        spec("S_HalfToneRings", Style.HALFTONE_RINGS, "Concentric halftone rings with count, width, and contrast controls.",
            amount(0.65f), float("ringCount", "Ring count", 18f, 3f, 48f), float("ringWidth", "Ring width", 0.16f, 0.03f, 0.45f), float("contrast", "Contrast", 1.2f, 0f, 3f),
            color("color1", "Ring color", "#F3EBD7")),
        spec("S_NightSky", Style.NIGHT_SKY, "A sparse star field with density, star size, and glow controls.",
            amount(0.8f), float("density", "Star density", 0.25f, 0.05f, 0.8f), float("starSize", "Star size", 0.22f, 0.05f, 0.6f), float("glow", "Glow", 0.45f, 0f, 1f),
            color("color1", "Star color", "#FFF5C2"), color("color2", "Nebula tint", "#927AF2")),
        spec("S_PsykoBlobs", Style.PSYKO_BLOBS, "Organic blobs shaped from turbulence with threshold controls.",
            amount(0.55f), scale(1.5f), float("turbulence", "Turbulence", 1.1f, 0f, 3f), float("threshold", "Threshold", 0.48f, 0f, 1f),
            color("color1", "Blob color A", "#F545A6"), color("color2", "Blob color B", "#6E4FF2")),
        spec("S_PsykoStripes", Style.PSYKO_STRIPES, "Warped psychedelic stripes with adjustable frequency, angle, and warp.",
            amount(0.6f), float("frequency", "Frequency", 14f, 2f, 48f), angle(20f), float("warp", "Warp", 0.7f, 0f, 2f),
            color("color1", "Stripe color A", "#FFE05C"), color("color2", "Stripe color B", "#E546B3")),
        spec("S_RomanTile", Style.ROMAN_TILE, "Offset stone-like tiles with grout and surface variation controls.",
            amount(0.55f), float("tileSize", "Tile size", 8f, 2f, 24f), float("grout", "Grout width", 0.12f, 0.02f, 0.4f), float("variation", "Variation", 0.35f, 0f, 1f),
            color("color1", "Stone color A", "#D6A973"), color("color2", "Stone color B", "#75513F")),
        spec("S_Sparkles", Style.SPARKLES, "A crisp sparkle field with controls for density, size, and glow.",
            amount(0.7f), float("density", "Density", 0.28f, 0.05f, 0.8f), float("size", "Sparkle size", 0.24f, 0.05f, 0.7f), float("glow", "Glow", 0.4f, 0f, 1f),
            color("color1", "Sparkle color", "#FFF2B3")),
        spec("S_SparklesColor", Style.SPARKLES_COLOR, "Multicolor sparkles with adjustable density and star size.",
            amount(0.7f), float("density", "Density", 0.3f, 0.05f, 0.85f), float("size", "Sparkle size", 0.25f, 0.05f, 0.7f),
            color("color1", "Sparkle color A", "#46E6FF"), color("color2", "Sparkle color B", "#FF62B6")),
        spec("S_Grain", Style.GRAIN, "Fine film grain with adjustable amount and monochrome or colored grain.",
            amount(0.25f), float("grainSize", "Grain size", 0.55f, 0.1f, 1.5f), bool("monochrome", "Monochrome grain", true),
            color("color1", "Grain tint", "#EAE4D6"), color("color2", "Chroma tint", "#77A9FF")),
        spec("S_GrainStatic", Style.GRAIN_STATIC, "Coarser static noise with density and chroma controls.",
            amount(0.35f), float("density", "Noise density", 0.65f, 0.1f, 1f), float("chroma", "Color noise", 0.2f, 0f, 1f),
            color("color1", "Noise tint", "#E7F0FF"), color("color2", "Chroma tint", "#FF648C")),
        spec("S_FilmDamage", Style.FILM_DAMAGE, "Dust, scratches, and gate wear with separate damage controls.",
            amount(0.55f), float("scratches", "Scratches", 0.35f, 0f, 1f), float("dust", "Dust", 0.45f, 0f, 1f), float("flicker", "Flicker", 0.15f, 0f, 1f),
            color("color1", "Damage tint", "#E7D6AD")),
        spec("S_TVDamage", Style.TV_DAMAGE, "A damaged-screen texture with noise, horizontal tearing, and color shift.",
            amount(0.55f), float("distortion", "Distortion", 0.45f, 0f, 1f), float("noise", "Noise", 0.5f, 0f, 1f), float("tearBands", "Tear bands", 4f, 1f, 14f),
            color("color1", "Signal tint", "#53E6FF")),
        spec("S_ScanLines", Style.SCAN_LINES, "Soft colored scan lines with editable spacing and thickness.",
            amount(0.45f), float("spacing", "Line spacing", 5f, 2f, 18f), float("thickness", "Line thickness", 0.35f, 0.05f, 0.9f), float("softness", "Softness", 0.35f, 0f, 1f),
            color("color1", "Line tint", "#8DDCFF")),
        spec("S_ScanLinesMono", Style.SCAN_LINES_MONO, "A monochrome CRT scan-line pattern with spacing and contrast controls.",
            amount(0.45f), float("spacing", "Line spacing", 5f, 2f, 18f), float("thickness", "Line thickness", 0.35f, 0.05f, 0.9f), float("contrast", "Contrast", 1.3f, 0f, 3f),
            color("color1", "Line color", "#E6E6E6"))
    )

    private val specsById: Map<String, Spec> = specs.associateBy { it.id }
    private val definitionsById: Map<String, EffectDefinition> = specs.associate { spec ->
        val defaults = spec.parameters.associate { it.id to it.defaultValue }
        spec.id to EffectDefinition(
            id = spec.id,
            name = spec.name,
            type = EffectType.SHADER,
            parameters = spec.parameters,
            renderPasses = listOf(RenderPass("shader_ae_texture")),
            presets = listOf(
                EffectPreset(
                    id = "${spec.id}.default",
                    label = "Default",
                    properties = defaults,
                    timing = PresetTiming.STRETCH
                )
            ),
            affinity = setOf(ElementType.IMAGE, ElementType.VIDEO),
            category = "AE Effects",
            tags = listOf("AE Effects", "texture", "pattern", "procedural"),
            description = spec.description
        )
    }

    val definitions: List<EffectDefinition> = specs.mapNotNull { definitionsById[it.id] }

    fun specForId(id: String): Spec? = specsById[id]
    fun definitionForId(id: String): EffectDefinition? = definitionsById[id]
    fun isAeTextureEffect(id: String): Boolean = id in specsById
}
