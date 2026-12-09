package com.lmproduce.lmstore.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/**
 * Icono en mapa de bits de una app del catálogo, para el icono GRANDE de las
 * notificaciones de descarga: si la app está instalada se usa su icono real
 * del teléfono (el mismo que muestra la interfaz); si no, se dibuja la marca
 * de la app (fondo de su color e iniciales en blanco, como su caja en la UI).
 */
object AppIconProvider {

    private const val SIZE = 192

    /** Color de marca por paquete: espejo de `appVisual` en la interfaz. */
    private fun brandColor(pkg: String): Int = when (pkg) {
        "com.lmproduce.cablelink" -> 0xFF1565C0.toInt()
        "com.lmproduce.stickersaudio" -> 0xFFF59E0B.toInt()
        "com.aistudio.caraudio.vxpqtz" -> 0xFF37474F.toInt()
        "com.lmproduce.lmfamilycontrol" -> 0xFF00897B.toInt()
        else -> 0xFFE10600.toInt()
    }

    fun bitmapFor(context: Context, pkg: String, appName: String): Bitmap? {
        // 1) Icono real del teléfono, si la app está instalada.
        try {
            val drawable = context.packageManager.getApplicationIcon(pkg)
            var w = drawable.intrinsicWidth.takeIf { it > 0 } ?: SIZE
            var h = drawable.intrinsicHeight.takeIf { it > 0 } ?: SIZE
            if (w > SIZE || h > SIZE) {
                val scale = SIZE.toFloat() / maxOf(w, h)
                w = (w * scale).toInt().coerceAtLeast(1)
                h = (h * scale).toInt().coerceAtLeast(1)
            }
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            return bitmap
        } catch (e: Exception) {
            // No instalada: se dibuja la marca.
        }

        // 2) Marca: cuadrado redondeado del color de la app con sus iniciales.
        return try {
            val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandColor(pkg) }
            canvas.drawRoundRect(RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), 36f, 36f, bg)
            val initials = appName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "LM" }
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = if (initials.length > 1) 76f else 96f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val baseline = SIZE / 2f - (text.descent() + text.ascent()) / 2f
            canvas.drawText(initials, SIZE / 2f, baseline, text)
            bitmap
        } catch (e: Exception) {
            null
        }
    }
}
