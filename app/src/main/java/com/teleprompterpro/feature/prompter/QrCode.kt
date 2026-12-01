package com.teleprompterpro.feature.prompter

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.teleprompterpro.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** QR из матрицы zxing-core (без android-обёрток). null — текст не влез в QR. */
fun encodeQrBitmap(text: String, px: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(
        text,
        BarcodeFormat.QR_CODE,
        px,
        px,
        mapOf(EncodeHintType.MARGIN to 1),
    )
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.RGB_565)
    for (x in 0 until px) {
        for (y in 0 until px) {
            bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
    }
    bmp
}.getOrNull()

@Composable
fun QrImage(text: String, size: Dp) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap = remember(text, px) { encodeQrBitmap(text, px) }
    if (bitmap == null) {
        Text(stringResource(R.string.qr_unavailable), color = ComposeColor.Red)
    } else {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.qr_desc),
            contentScale = ContentScale.Fit,
        )
    }
}
