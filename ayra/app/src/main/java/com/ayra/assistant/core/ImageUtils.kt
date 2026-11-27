package com.ayra.assistant.core
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
object ImageUtils {
    fun resize(bitmap: Bitmap, maxDim: Int = AyraConfig.MAX_IMAGE_DIMENSION_PX): Bitmap {
        val w = bitmap.width; val h = bitmap.height
        val scale = minOf(1f, maxDim / w.toFloat(), maxDim / h.toFloat())
        if (scale >= 1f) return bitmap
        return Bitmap.createScaledBitmap(bitmap, (w * scale).toInt(), (h * scale).toInt(), true)
    }
    fun toJpegBytes(bitmap: Bitmap, quality: Int = 85): ByteArray {
        val out = ByteArrayOutputStream()
        resize(bitmap).compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
    fun isSupportedMime(mime: String?): Boolean = mime in listOf("image/jpeg","image/png","image/webp","image/gif","image/heic","image/heif")
    fun decode(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
