package io.chronoscore.ui

import androidx.compose.ui.graphics.ImageBitmap

/** The bitmap as PNG bytes, for sharing or saving a result card. */
expect fun ImageBitmap.toPng(): ByteArray
