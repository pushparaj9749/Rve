package com.ankitmotion.feature.editor.media

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.ankitmotion.core.effect.AeTextureBitmapRenderer
import com.ankitmotion.core.effect.AeTextureEffectCatalog
import com.ankitmotion.core.model.EffectInstance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min

private const val PREVIEW_OVERLAY_EDGE = 384

/** Thumbnail for an image or the first frame of a video, with procedural effect overlays. */
@Composable
fun MediaThumbnail(
    uri: String?,
    isVideo: Boolean,
    modifier: Modifier = Modifier,
    colorFilter: ColorFilter? = null,
    effects: List<EffectInstance> = emptyList()
) {
    val context = LocalContext.current
    val bitmapState = remember { mutableStateOf<Bitmap?>(null) }
    val overlayState = remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri, isVideo) {
        if (uri == null) {
            bitmapState.value = null
        } else {
            val parsed = runCatching { android.net.Uri.parse(uri) }.getOrNull()
            bitmapState.value = parsed?.let { target ->
                withContext(Dispatchers.IO) {
                    MediaLoader.thumbnail(context, PickedMedia(target, "", isVideo, null, 0, 0))
                }
            }
        }
    }

    val bitmap = bitmapState.value
    LaunchedEffect(bitmap, effects) {
        val renderJob = currentCoroutineContext()[Job]
        var generated: Bitmap? = null
        val result = try {
            if (bitmap == null || effects.none {
                    it.enabled && AeTextureEffectCatalog.isAeTextureEffect(it.definitionId)
                }) {
                null
            } else {
                delay(60)
                val ratio = min(1f, PREVIEW_OVERLAY_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height))
                val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
                val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                withContext(Dispatchers.Default) {
                    AeTextureBitmapRenderer.compositeOverlayBitmap(
                        effects,
                        width,
                        height,
                        shouldCancel = { renderJob?.isActive == false }
                    ).also { generated = it }
                }
            }
        } catch (cancelled: CancellationException) {
            generated?.takeUnless { it.isRecycled }?.recycle()
            throw cancelled
        }
        if (renderJob?.isActive == false) {
            result?.takeUnless { it.isRecycled }?.recycle()
            return@LaunchedEffect
        }
        overlayState.value = result
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
            overlayState.value?.takeUnless { it.isRecycled }?.let { overlay ->
                Image(
                    bitmap = overlay.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Text(if (isVideo) "VIDEO" else "No media")
        }
    }
}
