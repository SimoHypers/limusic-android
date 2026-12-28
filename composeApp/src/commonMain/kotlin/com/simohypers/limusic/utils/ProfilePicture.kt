package com.simohypers.limusic.utils

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntSize
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Scale
import com.simohypers.limusic.expect.ui.decodeImageBitmap
import com.simohypers.limusic.expect.ui.toByteArray
import com.simohypers.limusic.expect.ui.toImageBitmap
import com.simohypers.limusic.friends.PHOTO_MAX_BYTES
import com.simohypers.limusic.friends.PHOTO_SIDE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The picture file at [uri], upright and no larger than it is worked with, or null for what is no picture. */
suspend fun openPicture(
    context: PlatformContext,
    uri: String,
): ImageBitmap? =
    withContext(Dispatchers.Default) {
        val request =
            ImageRequest
                .Builder(context)
                .data(uri)
                .size(1024)
                .scale(Scale.FILL)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
        val art = SingletonImageLoader.get(context).execute(request).image?.toImageBitmap() ?: return@withContext null
        // A JPEG has no transparency: white behind it, as every viewer shows one.
        ImageBitmap(art.width, art.height).also {
            Canvas(it).run {
                drawRect(Rect(0f, 0f, art.width.toFloat(), art.height.toFloat()), Paint().apply { color = Color.White })
                drawImageRect(art, paint = Paint())
            }
        }
    }

/**
 * A square picture as the friends server takes it. Made again from its pixels, so nothing else in the
 * file goes along: a phone writes where a picture was taken into it.
 */
suspend fun profilePicture(square: ByteArray): ByteArray? =
    withContext(Dispatchers.Default) {
        var art = decodeImageBitmap(square) ?: return@withContext null
        // By halves: at once it would skip most of the pixels.
        do {
            val side = maxOf(PHOTO_SIDE, art.width / 2)
            val smaller = ImageBitmap(side, side)
            Canvas(smaller).drawImageRect(art, dstSize = IntSize(side, side), paint = Paint().apply { filterQuality = FilterQuality.High })
            art = smaller
        } while (art.width > PHOTO_SIDE)
        listOf(88, 75, 60, 40).firstNotNullOfOrNull { quality -> art.toByteArray(quality)?.takeIf { it.size <= PHOTO_MAX_BYTES } }
    }
