package io.chronoscore.party

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

actual fun qrModules(text: String): List<BooleanArray>? = runCatching {
    val hints = mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
    // A 0×0 size asks for the smallest matrix: one entry per module.
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    List(matrix.height) { y -> BooleanArray(matrix.width) { x -> matrix[x, y] } }
}.getOrNull()
