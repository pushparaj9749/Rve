package com.ankitmotion.core.effect

import android.graphics.Bitmap
import android.graphics.Color
import com.ankitmotion.core.model.EffectInstance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Clean-room procedural renderer shared by the editor preview and SDR export overlay. */
object AeTextureBitmapRenderer {
    private data class Layer(
        val spec: AeTextureEffectCatalog.Spec,
        val effect: EffectInstance,
        val colorA: Int,
        val colorB: Int,
        val colorC: Int
    ) {
        fun float(key: String, fallback: Float): Float = effect.properties[key]?.toFloatOrNull() ?: fallback
        fun bool(key: String, fallback: Boolean): Boolean = effect.properties[key]?.toBooleanStrictOrNull() ?: fallback
    }

    private data class Sample(val coverage: Float, val palette: Float = 0.5f)

    /** Returns an alpha overlay for the enabled AE texture effects, or null when none apply. */
    fun compositeOverlayBitmap(
        effects: List<EffectInstance>,
        width: Int,
        height: Int,
        shouldCancel: () -> Boolean = { false }
    ): Bitmap? {
        val layers = effects.asSequence().filter { it.enabled }.mapNotNull { effect ->
            val spec = AeTextureEffectCatalog.specForId(effect.definitionId) ?: return@mapNotNull null
            val props = effect.properties
            val c1 = parseColor(props["color1"], Color.rgb(89, 216, 232))
            val c2 = parseColor(props["color2"], c1)
            val c3 = parseColor(props["color3"], c2)
            Layer(spec, effect, c1, c2, c3)
        }.toList()
        if (layers.isEmpty()) return null

        val w = width.coerceIn(1, 1536)
        val h = height.coerceIn(1, 1536)
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            if (y % 8 == 0 && shouldCancel()) return null
            val v = (y + 0.5f) / h
            for (x in 0 until w) {
                val u = (x + 0.5f) / w
                var alpha = 0f
                var red = 0f
                var green = 0f
                var blue = 0f
                for (layer in layers) {
                    val props = layer.effect.properties
                    val strength = (props["amount"]?.toFloatOrNull() ?: 0.6f).coerceIn(0f, 1f)
                    val result = sample(layer, u, v, w, h)
                    val srcAlpha = (result.coverage * strength).coerceIn(0f, 0.96f)
                    if (srcAlpha <= 0.001f) continue
                    val color = palette(layer, result.palette)
                    val dstWeight = alpha * (1f - srcAlpha)
                    val nextAlpha = srcAlpha + dstWeight
                    red = (Color.red(color) / 255f * srcAlpha + red * dstWeight) / nextAlpha
                    green = (Color.green(color) / 255f * srcAlpha + green * dstWeight) / nextAlpha
                    blue = (Color.blue(color) / 255f * srcAlpha + blue * dstWeight) / nextAlpha
                    alpha = nextAlpha
                }
                pixels[y * w + x] = Color.argb(
                    (alpha * 255f).toInt().coerceIn(0, 255),
                    (red * 255f).toInt().coerceIn(0, 255),
                    (green * 255f).toInt().coerceIn(0, 255),
                    (blue * 255f).toInt().coerceIn(0, 255)
                )
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun sample(layer: Layer, u: Float, v: Float, width: Int, height: Int): Sample {
        val p = layer::float
        val scale = p("scale", 1f).coerceIn(0.1f, 8f)
        val angle = p("angle", 0f) * PI.toFloat() / 180f
        val cx = u - 0.5f
        val cy = v - 0.5f
        var x = cx * cos(angle) - cy * sin(angle) + 0.5f
        var y = cx * sin(angle) + cy * cos(angle) + 0.5f
        val frequency = (p("frequency", p("columns", p("cellCount", p("rings", 12f)))) * scale).coerceIn(1f, 192f)
        val detail = p("detail", 4f).toInt().coerceIn(1, 8)
        val seed = (layer.effect.instanceId % 997L).toFloat()
        val noise = fbm(x * scale * 6f, y * scale * 6f, detail, seed)
        val cellX = floor(x * frequency)
        val cellY = floor(y * frequency)
        val random = hash(cellX, cellY, seed)
        val localX = fract(x * frequency + random * 0.46f + 0.27f) - 0.5f
        val localY = fract(y * frequency + hash(cellX + 19f, cellY - 7f, seed) * 0.46f + 0.27f) - 0.5f
        val pointDistance = sqrt(localX * localX + localY * localY)
        val radius = sqrt(cx * cx + cy * cy)
        val edgeX = min(fract(x * frequency), 1f - fract(x * frequency))
        val edgeY = min(fract(y * frequency), 1f - fract(y * frequency))
        val softness = p("softness", 0.35f).coerceIn(0f, 1f) * 0.08f + 0.006f
        val lineWidth = p("lineWidth", p("thickness", p("grout", 0.08f))).coerceIn(0.01f, 0.48f)
        val density = p("density", 0.35f).coerceIn(0.02f, 1f)
        val size = p("size", p("dotSize", p("starSize", 0.3f))).coerceIn(0.02f, 1f)
        val paletteValue: Float
        val coverage: Float

        when (layer.spec.style) {
            AeTextureEffectCatalog.Style.CELLS -> {
                val bevel = p("softness", 0.25f) * 0.14f + 0.015f
                coverage = 0.1f + (1f - smoothstep(bevel, bevel + softness, min(edgeX, edgeY))) * 0.9f
                paletteValue = random
            }
            AeTextureEffectCatalog.Style.CHROMA_SPIRAL -> {
                val a = atan2(y - 0.5f, x - 0.5f)
                val r = sqrt((x - 0.5f) * (x - 0.5f) + (y - 0.5f) * (y - 0.5f))
                val phase = fract((a / (2f * PI.toFloat()) + r * p("twist", 2f) * 1.4f) * p("frequency", 10f) / 8f)
                coverage = 0.2f + 0.8f * abs(sin(phase * 2f * PI.toFloat()))
                paletteValue = phase
            }
            AeTextureEffectCatalog.Style.FLUX -> {
                val flow = p("flow", 0.65f)
                val field = 0.5f + 0.25f * sin((x * 8f + sin(y * 11f * flow)) * scale) + 0.25f * cos((y * 7f - x * 5f) * scale)
                coverage = 0.18f + 0.75f * field.coerceIn(0f, 1f)
                paletteValue = field
            }
            AeTextureEffectCatalog.Style.FOLDED -> {
                val folded = abs(fract((x * cos(angle) + y * sin(angle)) * p("folds", 8f)) * 2f - 1f)
                coverage = 0.2f + 0.8f * (1f - folded * p("depth", 0.55f)).coerceIn(0f, 1f)
                paletteValue = folded
            }
            AeTextureEffectCatalog.Style.LOOPS, AeTextureEffectCatalog.Style.HALFTONE_RINGS -> {
                val count = p("rings", p("ringCount", 12f))
                val phase = fract(radius * count * 2f)
                coverage = 1f - smoothstep(lineWidth * 0.35f, lineWidth * 0.35f + softness, min(phase, 1f - phase))
                paletteValue = phase
            }
            AeTextureEffectCatalog.Style.MICRO -> {
                coverage = 0.15f + 0.75f * noise
                paletteValue = noise
            }
            AeTextureEffectCatalog.Style.MOIRE -> {
                val f = p("frequency", 42f)
                val crossed = sin(x * f) * sin((x * cos(0.13f) + y * sin(0.13f)) * f)
                coverage = 1f - smoothstep(p("thickness", 0.12f), p("thickness", 0.12f) + softness, abs(crossed))
                paletteValue = 0.5f + crossed * 0.5f
            }
            AeTextureEffectCatalog.Style.NEURONS -> {
                val branches = 1f - smoothstep(p("branchWidth", 0.08f), p("branchWidth", 0.08f) + 0.035f, min(pointDistance, min(edgeX, abs(fract(x * frequency) - 0.5f))))
                val nodes = 1f - smoothstep(0.08f, 0.16f + p("glow", 0.45f) * 0.12f, pointDistance)
                coverage = max(branches * 0.65f, nodes)
                paletteValue = random
            }
            AeTextureEffectCatalog.Style.NOISE_EMBOSS -> {
                val relief = abs(noise - fbm((x + 0.02f) * scale * 7f, (y - 0.02f) * scale * 7f, detail, seed))
                coverage = (0.2f + relief * p("height", 0.7f) * 2f).coerceIn(0f, 1f)
                paletteValue = noise
            }
            AeTextureEffectCatalog.Style.NOISE_PAINT -> {
                val brush = p("brushSize", 0.5f)
                val swirl = p("swirl", 0.6f)
                val field = fbm((x + sin(y * frequency) * swirl * 0.035f) * scale * (5f + brush), (y + cos(x * frequency) * swirl * 0.035f) * scale * (5f + brush), detail, seed)
                val contour = abs(fract(field * (8f + brush * 6f)) - 0.5f) * 2f
                coverage = 0.18f + (1f - contour) * 0.75f
                paletteValue = field
            }
            AeTextureEffectCatalog.Style.PLASMA -> {
                val swirl = p("swirl", 1f)
                val field = 0.5f + 0.25f * sin((x * 9f + y * 5f + noise * swirl) * scale) + 0.25f * sin((y * 12f - x * 4f) * scale)
                coverage = 0.18f + 0.78f * field.coerceIn(0f, 1f)
                paletteValue = field
            }
            AeTextureEffectCatalog.Style.SPOTS -> {
                coverage = 1f - smoothstep(size * 0.34f, size * 0.34f + softness, pointDistance)
                paletteValue = random
            }
            AeTextureEffectCatalog.Style.TILES -> {
                val cols = p("columns", 10f).coerceIn(2f, 64f)
                val rows = p("rows", 14f).coerceIn(2f, 96f)
                val tx = fract(x * cols)
                val ty = fract(y * rows)
                val edge = min(min(tx, 1f - tx), min(ty, 1f - ty))
                val bevel = p("bevel", 0.2f)
                coverage = 0.15f + (1f - smoothstep(bevel * 0.14f, bevel * 0.14f + softness, edge)) * 0.8f
                paletteValue = (tx + ty) * 0.5f
            }
            AeTextureEffectCatalog.Style.WEAVE -> {
                val count = p("threadCount", 18f)
                val xLine = 1f - smoothstep(lineWidth, lineWidth + softness, min(fract(x * count), 1f - fract(x * count)))
                val yLine = 1f - smoothstep(lineWidth, lineWidth + softness, min(fract(y * count), 1f - fract(y * count)))
                val parity = fract(floor(x * count) + floor(y * count))
                coverage = max(xLine * (0.48f + parity * 0.35f), yLine * (0.48f + (1f - parity) * 0.35f))
                paletteValue = parity
            }
            AeTextureEffectCatalog.Style.CAUSTICS -> {
                val distortion = p("distortion", 0.8f)
                val field = sin((x * 12f + sin(y * 9f * distortion)) * scale) * cos((y * 13f + cos(x * 8f)) * scale)
                coverage = 1f - smoothstep(0.08f, 0.3f + softness, abs(field))
                paletteValue = 0.5f + field * 0.5f
            }
            AeTextureEffectCatalog.Style.CLOUDS,
            AeTextureEffectCatalog.Style.CLOUDS_COLOR_SMOOTH,
            AeTextureEffectCatalog.Style.CLOUDS_MULTI_COLOR,
            AeTextureEffectCatalog.Style.CLOUDS_PERSPECTIVE,
            AeTextureEffectCatalog.Style.CLOUDS_PSYKO,
            AeTextureEffectCatalog.Style.PSYKO_BLOBS,
            AeTextureEffectCatalog.Style.CLOUDS_VORTEX -> {
                val turbulence = p("turbulence", 1f)
                val perspective = p("perspective", 0f)
                if (layer.spec.style == AeTextureEffectCatalog.Style.CLOUDS_VORTEX) {
                    val twist = p("twist", 2.5f)
                    val a = atan2(cy, cx) + radius * twist * p("radius", 0.65f) * 0.12f
                    x = 0.5f + radius * cos(a)
                    y = 0.5f + radius * sin(a)
                }
                val field = if (layer.spec.style == AeTextureEffectCatalog.Style.PSYKO_BLOBS) {
                    fbm((x + noise * turbulence * 0.07f) * scale * 5f, (y + noise * turbulence * 0.07f) * scale * 5f, detail, seed)
                } else if (perspective > 0f) {
                    fbm(x * scale * 5f, y * scale * (3f + (1f - y) * perspective * 8f), detail, seed)
                } else {
                    fbm((x + noise * turbulence * 0.08f) * scale * 5f, (y + noise * turbulence * 0.08f) * scale * 5f, detail, seed)
                }
                val smoothness = p("smoothness", p("softness", 0.5f))
                val threshold = p("threshold", 0.46f)
                val mask = smoothstep(threshold - 0.35f * smoothness, threshold + 0.35f * (1f - smoothness) + 0.01f, field)
                coverage = 0.15f + mask * 0.8f
                paletteValue = field
            }
            AeTextureEffectCatalog.Style.GRADIENT -> {
                val projection = x * cos(angle) + y * sin(angle)
                coverage = 0.45f * p("blend", 0.7f)
                paletteValue = projection.coerceIn(0f, 1f)
            }
            AeTextureEffectCatalog.Style.GRADIENT_MULTI -> {
                val projection = x * cos(angle) + y * sin(angle)
                val banding = p("banding", 0f)
                coverage = 0.45f
                paletteValue = if (banding > 0f) fract(projection * (1f + banding * 16f)) else projection.coerceIn(0f, 1f)
            }
            AeTextureEffectCatalog.Style.GRADIENT_RADIAL -> {
                val radial = (radius / p("radius", 0.7f).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                coverage = 0.45f
                paletteValue = 1f - smoothstep(0f, p("softness", 0.55f).coerceAtLeast(0.02f), radial)
            }
            AeTextureEffectCatalog.Style.GRID -> {
                val cols = p("columns", 12f)
                val rows = p("rows", 18f)
                val d = min(min(fract(x * cols), 1f - fract(x * cols)), min(fract(y * rows), 1f - fract(y * rows)))
                coverage = 1f - smoothstep(p("lineWidth", 0.08f), p("lineWidth", 0.08f) + softness, d)
                paletteValue = 0.5f
            }
            AeTextureEffectCatalog.Style.GRUNGE -> {
                val rough = p("roughness", 0.65f)
                val flecks = if (hash(floor(x * 90f), floor(y * 70f), seed) > 0.94f - rough * 0.1f) 1f else 0f
                val scratches = if (fract(x * 97f + hash(3f, floor(y * 17f), seed)) < 0.018f) 0.8f else 0f
                coverage = max(flecks, max(scratches, if (noise > 0.78f) (noise - 0.7f) * 2.5f else 0f))
                paletteValue = noise
            }
            AeTextureEffectCatalog.Style.HALFTONE, AeTextureEffectCatalog.Style.HALFTONE_COLOR -> {
                val dot = p("dotSize", 0.35f) * (0.45f + p("threshold", 0.5f) * 0.9f) * 0.45f
                coverage = 1f - smoothstep(dot, dot + softness, pointDistance)
                paletteValue = if (layer.spec.style == AeTextureEffectCatalog.Style.HALFTONE_COLOR) random else 0.5f
            }
            AeTextureEffectCatalog.Style.NIGHT_SKY -> {
                val cells = 8f + density * 30f
                val starHash = hash(floor(x * cells), floor(y * cells), seed)
                val sx = fract(x * cells + hash(floor(x * cells) + 5f, floor(y * cells), seed)) - 0.5f
                val sy = fract(y * cells + hash(floor(x * cells), floor(y * cells) + 11f, seed)) - 0.5f
                val d = sqrt(sx * sx + sy * sy)
                coverage = if (starHash < density * 0.35f) 1f - smoothstep(size * 0.06f, size * 0.06f + 0.08f, d) else 0f
                paletteValue = starHash
            }
            AeTextureEffectCatalog.Style.PSYKO_STRIPES -> {
                val stripe = sin((x * cos(angle) + y * sin(angle) + sin(y * frequency * 0.5f) * p("warp", 0.7f) * 0.04f) * frequency * 2f * PI.toFloat())
                coverage = 1f - smoothstep(0.35f, 0.35f + softness, abs(stripe))
                paletteValue = 0.5f + stripe * 0.5f
            }
            AeTextureEffectCatalog.Style.ROMAN_TILE -> {
                val count = p("tileSize", 8f)
                val row = floor(y * count)
                val tx = fract(x * count + (row % 2f) * 0.5f)
                val ty = fract(y * count * 0.55f)
                val d = min(min(tx, 1f - tx), min(ty, 1f - ty))
                coverage = 0.12f + (1f - smoothstep(p("grout", 0.12f) * 0.08f, p("grout", 0.12f) * 0.08f + softness, d)) * 0.7f
                paletteValue = (random + p("variation", 0.35f) * 0.2f).coerceIn(0f, 1f)
            }
            AeTextureEffectCatalog.Style.SPARKLES, AeTextureEffectCatalog.Style.SPARKLES_COLOR -> {
                val cells = 10f + density * 24f
                val starHash = hash(floor(x * cells), floor(y * cells), seed)
                val sx = fract(x * cells + hash(floor(x * cells) + 13f, floor(y * cells), seed)) - 0.5f
                val sy = fract(y * cells + hash(floor(x * cells), floor(y * cells) + 17f, seed)) - 0.5f
                val glow = p("glow", 0.4f)
                val cross = max(1f - smoothstep(size * 0.18f, size * 0.18f + softness, abs(sx)), 1f - smoothstep(size * 0.18f, size * 0.18f + softness, abs(sy)))
                coverage = if (starHash < density * 0.65f) cross * (0.55f + glow * 0.35f) else 0f
                paletteValue = starHash
            }
            AeTextureEffectCatalog.Style.GRAIN, AeTextureEffectCatalog.Style.GRAIN_STATIC -> {
                val grainSize = p("grainSize", p("density", 0.55f)).coerceIn(0.05f, 2f)
                val n = hash(floor(x * width * grainSize), floor(y * height * grainSize), seed)
                coverage = (abs(n - 0.5f) * 2f * (0.45f + p("chroma", 0.2f))).coerceIn(0f, 1f)
                paletteValue = n
            }
            AeTextureEffectCatalog.Style.FILM_DAMAGE -> {
                val scratches = p("scratches", 0.35f)
                val dust = p("dust", 0.45f)
                val xHash = hash(floor(x * 140f), 2f, seed)
                val scratch = if (xHash > 1f - scratches * 0.12f && fract(y * 4f + xHash) > 0.08f) 0.9f else 0f
                val particle = if (hash(floor(x * 170f), floor(y * 120f), seed + 5f) > 1f - dust * 0.06f) 1f else 0f
                coverage = max(scratch, particle) * (0.75f + p("flicker", 0.15f) * 0.8f)
                paletteValue = xHash
            }
            AeTextureEffectCatalog.Style.TV_DAMAGE -> {
                val bands = fract(y * p("tearBands", 4f))
                val tear = if (bands < 0.07f + p("distortion", 0.45f) * 0.12f) 0.85f else 0f
                val staticNoise = abs(hash(floor(x * width * 0.7f), floor(y * height * 0.7f), seed) - 0.5f) * 2f
                coverage = max(tear, staticNoise * p("noise", 0.5f) * 0.65f)
                paletteValue = staticNoise
            }
            AeTextureEffectCatalog.Style.SCAN_LINES, AeTextureEffectCatalog.Style.SCAN_LINES_MONO -> {
                val spacing = p("spacing", 5f).coerceAtLeast(1f)
                val phase = fract(y * (360f / spacing))
                val band = 1f - smoothstep(p("thickness", 0.35f) * 0.5f, p("thickness", 0.35f) * 0.5f + softness, min(phase, 1f - phase))
                coverage = if (layer.spec.style == AeTextureEffectCatalog.Style.SCAN_LINES_MONO) band * (0.5f + p("contrast", 1.3f) * 0.18f) else band
                paletteValue = if (layer.spec.style == AeTextureEffectCatalog.Style.SCAN_LINES_MONO) 0.5f else phase
            }
        }

        val localContrast = p("contrast", 1f).coerceIn(0f, 3f)
        val contrastStyle = layer.spec.style == AeTextureEffectCatalog.Style.MICRO ||
            layer.spec.style == AeTextureEffectCatalog.Style.CAUSTICS ||
            layer.spec.style == AeTextureEffectCatalog.Style.GRUNGE ||
            layer.spec.style == AeTextureEffectCatalog.Style.HALFTONE_RINGS
        return if (contrastStyle && localContrast != 1f) {
            Sample(
                ((coverage - 0.5f) * localContrast + 0.5f).coerceIn(0f, 1f),
                ((paletteValue - 0.5f) * localContrast + 0.5f).coerceIn(0f, 1f)
            )
        } else Sample(coverage.coerceIn(0f, 1f), paletteValue.coerceIn(0f, 1f))
    }

    private fun palette(layer: Layer, t: Float): Int {
        if (layer.spec.style == AeTextureEffectCatalog.Style.GRAIN && layer.bool("monochrome", true)) return layer.colorA
        return if (layer.spec.style == AeTextureEffectCatalog.Style.CLOUDS_MULTI_COLOR || layer.spec.style == AeTextureEffectCatalog.Style.GRADIENT_MULTI) {
            if (t < 0.5f) mix(layer.colorA, layer.colorB, t * 2f) else mix(layer.colorB, layer.colorC, (t - 0.5f) * 2f)
        } else mix(layer.colorA, layer.colorB, t)
    }

    private fun mix(a: Int, b: Int, t0: Float): Int {
        val t = t0.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt().coerceIn(0, 255),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt().coerceIn(0, 255),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt().coerceIn(0, 255)
        )
    }

    private fun parseColor(value: String?, fallback: Int): Int =
        runCatching { if (value == null) fallback else Color.parseColor(value) }.getOrDefault(fallback)

    private fun fract(value: Float): Float = value - floor(value)
    private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
        val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    private fun hash(x: Float, y: Float, seed: Float): Float = fract(sin(x * 127.1f + y * 311.7f + seed * 74.7f) * 43_758.5453f)
    private fun valueNoise(x: Float, y: Float, seed: Float): Float {
        val ix = floor(x); val iy = floor(y)
        val fx = fract(x); val fy = fract(y)
        val sx = fx * fx * (3f - 2f * fx); val sy = fy * fy * (3f - 2f * fy)
        val a = hash(ix, iy, seed); val b = hash(ix + 1f, iy, seed)
        val c = hash(ix, iy + 1f, seed); val d = hash(ix + 1f, iy + 1f, seed)
        val top = a + (b - a) * sx; val bottom = c + (d - c) * sx
        return top + (bottom - top) * sy
    }
    private fun fbm(x: Float, y: Float, octaves: Int, seed: Float): Float {
        var f = 1f; var a = 0.5f; var sum = 0f; var norm = 0f
        repeat(octaves.coerceIn(1, 8)) { i ->
            sum += valueNoise(x * f, y * f, seed + i * 13.7f) * a
            norm += a; f *= 2f; a *= 0.5f
        }
        return if (norm == 0f) 0.5f else sum / norm
    }
}
