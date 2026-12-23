package com.ankitmotion.core.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.media3.common.Effect
import androidx.annotation.OptIn
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Effects
import com.google.common.collect.ImmutableList
import com.ankitmotion.core.effect.AeTextureBitmapRenderer
import com.ankitmotion.core.effect.AeTextureEffectCatalog
import com.ankitmotion.core.model.EffectInstance
import kotlin.math.min
import kotlin.math.roundToInt

/** Builds Media3 video effects from the same per-layer instances used in editor preview. */
@OptIn(UnstableApi::class)
internal object EffectExportPipeline {
    fun media3Effects(effects: List<EffectInstance>): Effects {
        val active = effects.filter { it.enabled }
        val videoEffects = mutableListOf<Effect>()
        active.forEach { instance -> parameterMatrix(instance)?.let(videoEffects::add) }
        if (active.any { AeTextureEffectCatalog.isAeTextureEffect(it.definitionId) }) {
            videoEffects += SafeProceduralTextureEffect(active)
        }
        return Effects(emptyList(), videoEffects)
    }

    private fun parameterMatrix(instance: EffectInstance): RgbMatrix? {
        if (AeTextureEffectCatalog.isAeTextureEffect(instance.definitionId)) return null
        val properties = instance.properties
        if (listOf("brightness", "contrast", "saturation", "tint").none(properties::containsKey)) return null
        val brightness = (properties["brightness"]?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f)
        val contrast = (properties["contrast"]?.toFloatOrNull() ?: 1f).coerceIn(0f, 3f)
        val saturation = (properties["saturation"]?.toFloatOrNull() ?: 1f).coerceIn(0f, 3f)
        val tint = runCatching { Color.parseColor(properties["tint"] ?: "#FFFFFF") }.getOrDefault(Color.WHITE)
        val tintR = 0.5f + Color.red(tint) / 510f
        val tintG = 0.5f + Color.green(tint) / 510f
        val tintB = 0.5f + Color.blue(tint) / 510f
        val rr = 0.213f + 0.787f * saturation
        val rg = 0.715f - 0.715f * saturation
        val rb = 0.072f - 0.072f * saturation
        val gr = 0.213f - 0.213f * saturation
        val gg = 0.715f + 0.285f * saturation
        val gb = 0.072f - 0.072f * saturation
        val br = 0.213f - 0.213f * saturation
        val bg = 0.715f - 0.715f * saturation
        val bb = 0.072f + 0.928f * saturation
        val offset = (brightness - 0.5f) * contrast + 0.5f
        val matrix = floatArrayOf(
            rr * contrast * tintR, gr * contrast * tintG, br * contrast * tintB, 0f,
            rg * contrast * tintR, gg * contrast * tintG, bg * contrast * tintB, 0f,
            rb * contrast * tintR, gb * contrast * tintG, bb * contrast * tintB, 0f,
            offset * tintR, offset * tintG, offset * tintB, 1f
        )
        return object : RgbMatrix {
            override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = matrix
        }
    }

    /** Bitmap overlays require gainmaps for HDR, so HDR export deliberately uses an empty overlay. */
    private class SafeProceduralTextureEffect(effects: List<EffectInstance>) : GlEffect {
        private val sdrOverlay = OverlayEffect(ImmutableList.of<TextureOverlay>(ProceduralTextureOverlay(effects)))
        private val hdrNoOp = OverlayEffect(ImmutableList.of<TextureOverlay>())

        override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
            if (useHdr) hdrNoOp.toGlShaderProgram(context, true) else sdrOverlay.toGlShaderProgram(context, false)
    }

    private class ProceduralTextureOverlay(private val effects: List<EffectInstance>) : BitmapOverlay() {
        private var bitmap: Bitmap? = null
        private var settings = OverlaySettings.Builder().build()

        override fun configure(videoSize: Size) {
            val width = videoSize.width.coerceAtLeast(1)
            val height = videoSize.height.coerceAtLeast(1)
            val scale = min(1f, MAX_OVERLAY_EDGE.toFloat() / maxOf(width, height))
            val overlayWidth = (width * scale).roundToInt().coerceAtLeast(1)
            val overlayHeight = (height * scale).roundToInt().coerceAtLeast(1)
            bitmap?.takeUnless { it.isRecycled }?.recycle()
            bitmap = AeTextureBitmapRenderer.compositeOverlayBitmap(effects, overlayWidth, overlayHeight)
            settings = OverlaySettings.Builder()
                .setScale(width.toFloat() / overlayWidth, height.toFloat() / overlayHeight)
                .build()
        }

        override fun getBitmap(presentationTimeUs: Long): Bitmap =
            checkNotNull(bitmap) { "Texture overlay requested before configure()" }

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = settings

        override fun release() {
            super.release()
            bitmap?.takeUnless { it.isRecycled }?.recycle()
            bitmap = null
        }
    }

    private const val MAX_OVERLAY_EDGE = 512
}
