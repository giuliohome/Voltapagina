package com.giuliohome.voltapagina.eye

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Una foto appena scattata, in grigio e non più grande di quello che serve. Null se il file è rovinato. */
internal fun photoFrom(jpeg: ByteArray): Photo? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    // Due pagine affiancate si leggono bene già così. Con il lato doppio servirebbe il quadruplo della memoria, per niente.
    while (maxOf(options.outWidth, options.outHeight) / (2 * options.inSampleSize) >= ENOUGH) options.inSampleSize *= 2
    val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options) ?: return null
    return bitmap.toPhoto().also { bitmap.recycle() }
}

private fun Bitmap.toPhoto(): Photo {
    val light = ByteArray(width * height)
    val row = IntArray(width)
    for (y in 0..<height) {
        getPixels(row, 0, width, 0, y, width, 1)
        for (x in 0..<width) light[y * width + x] = lightOf(row[x]).toByte()
    }
    return Photo(width, height, light)
}

/** Quanto è chiaro un colore per l'occhio: il verde conta più del rosso, e il blu quasi niente. */
private fun lightOf(color: Int) = (77 * (color shr 16 and 0xFF) + 150 * (color shr 8 and 0xFF) + 29 * (color and 0xFF) + 128) shr 8

private const val ENOUGH = 2400
