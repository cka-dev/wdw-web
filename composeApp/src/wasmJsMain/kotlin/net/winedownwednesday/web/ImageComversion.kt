package net.winedownwednesday.web


import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Downscales (if larger than [maxDim]px) and encodes a [Bitmap] as a raw JPEG
 * Base64 string (no `data:image/...;base64,` prefix) at [quality] (default 80).
 */
@OptIn(ExperimentalEncodingApi::class)
fun encodeBitmapToJpegBase64(
    value: Bitmap,
    maxDim: Int = 512,
    quality: Int = 80,
): String? {
    val srcImage = Image.makeFromBitmap(value)
    val w = srcImage.width
    val h = srcImage.height
    if (w <= 0 || h <= 0) return null

    val targetImage = if (w > maxDim || h > maxDim) {
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val dstW = (w * scale).toInt().coerceAtLeast(1)
        val dstH = (h * scale).toInt().coerceAtLeast(1)
        val resized = Bitmap()
        resized.allocPixels(ImageInfo.makeN32Premul(dstW, dstH))
        val canvas = Canvas(resized)
        canvas.drawImageRect(
            srcImage,
            Rect.makeWH(w.toFloat(), h.toFloat()),
            Rect.makeWH(dstW.toFloat(), dstH.toFloat()),
            SamplingMode.LINEAR,
            Paint(),
            true,
        )
        Image.makeFromBitmap(resized)
    } else {
        srcImage
    }

    val encodedBytes = targetImage.encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
        ?: return null
    if (encodedBytes.isEmpty()) return null
    return Base64.encode(encodedBytes)
}

object ImageBitmapSerializer : KSerializer<Bitmap> {

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Bitmap", PrimitiveKind.STRING)

    @OptIn(ExperimentalEncodingApi::class)
    override fun serialize(encoder: Encoder, value: Bitmap) {
        val base64String = encodeBitmapToJpegBase64(value) ?: ""
        encoder.encodeString(base64String)
    }

    @OptIn(ExperimentalEncodingApi::class)
    override fun deserialize(decoder: Decoder): Bitmap {

        val base64String = decoder.decodeString()

        val decodedBytes = Base64.decode(base64String)

        val image = Image.makeFromEncoded(decodedBytes)

        val bitmap = Bitmap()
        val imageInfo = ImageInfo.makeN32Premul(image.width, image.height)
        bitmap.allocPixels(imageInfo)

        image.readPixels(bitmap, 0, 0)

        return bitmap
    }
}