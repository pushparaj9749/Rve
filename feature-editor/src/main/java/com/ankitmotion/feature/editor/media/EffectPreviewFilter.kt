package com.ankitmotion.feature.editor.media

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.ankitmotion.core.effect.AeTextureEffectCatalog
import com.ankitmotion.core.model.EffectInstance

/** Color-grade preview for legacy effects; AE procedural textures are composited separately. */
object EffectPreviewFilter {
    fun forEffects(effects: List<EffectInstance>): ColorFilter? {
        var saturation = 1f
        var contrast = 1f
        var brightness = 0f
        var tintRed = 1f
        var tintGreen = 1f
        var tintBlue = 1f
        var changed = false
        effects.filter { it.enabled && !AeTextureEffectCatalog.isAeTextureEffect(it.definitionId) }.forEach { effect ->
            val properties = effect.properties
            properties["saturation"]?.toFloatOrNull()?.let { saturation *= it; changed = true }
            properties["contrast"]?.toFloatOrNull()?.let { contrast *= it; changed = true }
            properties["brightness"]?.toFloatOrNull()?.let { brightness += it; changed = true }
            properties["tint"]?.let { value ->
                val color = runCatching { AndroidColor.parseColor(value) }.getOrDefault(AndroidColor.WHITE)
                tintRed *= 0.5f + AndroidColor.red(color) / 510f
                tintGreen *= 0.5f + AndroidColor.green(color) / 510f
                tintBlue *= 0.5f + AndroidColor.blue(color) / 510f
                changed = true
            }
        }
        if (!changed) return null
        val s = saturation.coerceIn(0f, 3f)
        val c = contrast.coerceIn(0f, 3f)
        // Compose's ColorMatrix uses 0..255 channels; effect values are normalized.
        val offset = ((brightness - 0.5f) * c + 0.5f) * 255f
        return ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    c * tintRed * (0.213f + 0.787f * s), c * tintRed * (0.715f - 0.715f * s), c * tintRed * (0.072f - 0.072f * s), 0f, offset * tintRed,
                    c * tintGreen * (0.213f - 0.213f * s), c * tintGreen * (0.715f + 0.285f * s), c * tintGreen * (0.072f - 0.072f * s), 0f, offset * tintGreen,
                    c * tintBlue * (0.213f - 0.213f * s), c * tintBlue * (0.715f - 0.715f * s), c * tintBlue * (0.072f + 0.928f * s), 0f, offset * tintBlue,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
}
