package space.stecher.scanwatch.ancs

/**
 * 1-bit icon for the watch, as the Withings app encodes it (`gi0.a`): column-major,
 * ceil(h/8) bytes per column, bit (y % 8) of byte (y / 8); a pixel is set when
 * luminance × alpha > 115.2 (the icon is tinted white beforehand).
 */
object MonoIcon {
    fun encode(width: Int, height: Int, argb: (x: Int, y: Int) -> Int): ByteArray {
        val rows = (height - 1) / 8 + 1
        val out = ByteArray(rows * width)
        for (x in 0 until width) for (y in 0 until height) {
            val p = argb(x, y)
            val a = (p ushr 24 and 0xFF) / 255.0
            val lum = (p shr 16 and 0xFF) * 0.2126 + (p shr 8 and 0xFF) * 0.7152 + (p and 0xFF) * 0.0722
            if (lum * a > 115.2) { val i = y / 8 + rows * x; out[i] = (out[i].toInt() or (1 shl (y % 8))).toByte() }
        }
        return out
    }

    /** Renders an Android drawable white on transparent and encodes it. */
    fun fromDrawable(d: android.graphics.drawable.Drawable, w: Int, h: Int): ByteArray {
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val dd = d.mutate()
        dd.setTint(-1)
        dd.setBounds(0, 0, w, h)
        dd.draw(c)
        return encode(w, h) { x, y -> bmp.getPixel(x, y) }.also { bmp.recycle() }
    }
}
