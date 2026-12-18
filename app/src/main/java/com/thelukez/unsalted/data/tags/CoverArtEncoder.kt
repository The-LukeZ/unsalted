package com.thelukez.unsalted.data.tags

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Turns a picked image into the JPEG that is embedded as cover art. */
class CoverArtEncoder(private val contentResolver: ContentResolver) {

    /**
     * Decodes [uri], scales it so its longest side is at most [MAX_SIDE_PX], draws it on white (so
     * transparent pixels do not turn black) and encodes it as JPEG. Throws [IOException] on failure.
     */
    fun encode(uri: Uri): ByteArray {
        val decoded = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val longest = max(width, height)
                if (longest > MAX_SIDE_PX) {
                    val scale = MAX_SIDE_PX.toFloat() / longest
                    decoder.setTargetSize(
                        (width * scale).roundToInt().coerceAtLeast(1),
                        (height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("cannot decode image: ${e.message ?: e.javaClass.simpleName}", e)
        }
        val opaque = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
        Canvas(opaque).apply {
            drawColor(Color.WHITE)
            drawBitmap(decoded, 0f, 0f, null)
        }
        decoded.recycle()
        val output = ByteArrayOutputStream()
        val encoded = opaque.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        opaque.recycle()
        if (!encoded) throw IOException("cannot encode cover art as JPEG")
        return output.toByteArray()
    }

    private companion object {
        const val MAX_SIDE_PX = 1200
        const val JPEG_QUALITY = 90
    }
}
