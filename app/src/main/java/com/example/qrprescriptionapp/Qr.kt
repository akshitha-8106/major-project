package com.example.qrprescriptionapp

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Generate a black/white QR bitmap from a string. */
fun makeQrBitmap(data: String, size: Int = 700): Bitmap {
    val hints = hashMapOf<EncodeHintType, Any>(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 1 // quiet zone
    )

    val matrix = QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, size, size, hints)

    val black = 0xFF000000.toInt()
    val white = 0xFFFFFFFF.toInt()
    val pixels = IntArray(size * size)

    var offset = 0
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[offset + x] = if (matrix.get(x, y)) black else white
        }
        offset += size
    }

    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
}
