package com.example.bingo.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.example.bingo.model.BingoStyle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object BingoImagePreprocessor {

    /**
     * Carga un archivo JPEG aplicando la rotación EXIF correcta y escalando si es gigante.
     */
    fun loadRotatedBitmap(file: File, maxDimension: Int = 1800): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

        val orientation = try {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        return applyExifOrientation(rawBitmap, orientation)
    }

    /**
     * Carga una imagen desde la galería (Uri) aplicando rotación EXIF.
     */
    fun loadRotatedBitmap(context: Context, uri: Uri, maxDimension: Int = 1800): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        return applyExifOrientation(rawBitmap, orientation)
    }

    /**
     * Recorta la imagen capturada al recuadro guía visible en pantalla,
     * compensando el escalado FILL_CENTER de PreviewView.
     *
     * @param guideWidthFraction Fracción del ancho de pantalla ocupada por el recuadro guía (ej. 0.88f)
     * @param guideHeightFraction Fracción del alto de pantalla ocupada por el recuadro guía (ej. 0.56f)
     * @param previewWidth Ancho actual de la vista previa en píxeles
     * @param previewHeight Alto actual de la vista previa en píxeles
     * @param marginFraction Margen extra alrededor del recuadro guía para no cortar bordes de números
     */
    fun cropToGuideFrame(
        source: Bitmap,
        guideWidthFraction: Float,
        guideHeightFraction: Float,
        previewWidth: Int,
        previewHeight: Int,
        marginFraction: Float = 0.05f
    ): Bitmap {
        val imgW = source.width.toFloat()
        val imgH = source.height.toFloat()

        // Calcular qué sub-región de la imagen es visible en PreviewView (FILL_CENTER)
        val visibleLeft: Float
        val visibleTop: Float
        val visibleW: Float
        val visibleH: Float

        if (previewWidth > 0 && previewHeight > 0) {
            val previewRatio = previewWidth.toFloat() / previewHeight.toFloat()
            val imgRatio = imgW / imgH
            if (imgRatio > previewRatio) {
                // La imagen es más ancha que el preview -> se recorta a los lados
                visibleH = imgH
                visibleW = imgH * previewRatio
                visibleLeft = (imgW - visibleW) / 2f
                visibleTop = 0f
            } else {
                // La imagen es más alta que el preview -> se recorta arriba y abajo
                visibleW = imgW
                visibleH = imgW / previewRatio
                visibleLeft = 0f
                visibleTop = (imgH - visibleH) / 2f
            }
        } else {
            visibleLeft = 0f
            visibleTop = 0f
            visibleW = imgW
            visibleH = imgH
        }

        val effWFrac = (guideWidthFraction + marginFraction * 2f).coerceAtMost(1f)
        val effHFrac = (guideHeightFraction + marginFraction * 2f).coerceAtMost(1f)

        val cropW = (visibleW * effWFrac).roundToInt().coerceIn(64, source.width)
        val cropH = (visibleH * effHFrac).roundToInt().coerceIn(64, source.height)
        val cropX = (visibleLeft + (visibleW - cropW) / 2f).roundToInt().coerceIn(0, source.width - cropW)
        val cropY = (visibleTop + (visibleH - cropH) / 2f).roundToInt().coerceIn(0, source.height - cropH)

        return Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
    }

    /**
     * Escala la imagen recortada a un tamaño óptimo para ML Kit (ni demasiado pequeña ni gigante).
     */
    fun normalizeForOcr(bitmap: Bitmap, targetMaxSide: Int = 1200): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide in 720..targetMaxSide) return bitmap
        val scale = targetMaxSide.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * scale).roundToInt().coerceAtLeast(64)
        val newH = (bitmap.height * scale).roundToInt().coerceAtLeast(64)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    /**
     * Genera una versión en escala de grises de alto contraste (ideal para cartones de colores o poca luz).
     */
    fun createHighContrastGrayscale(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val contrast = 1.65f
        val brightness = -42f
        val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        grayMatrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(grayMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Binarización adaptativa local rápida (algoritmo de Bradley con imagen integral).
     * Elimina sombras, brillos de plastificado y fondos de colores desiguales.
     */
    fun createAdaptiveThresholdBitmap(source: Bitmap, thresholdFactor: Float = 0.87f): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(w * h)
        val integral = LongArray(w * h)

        for (y in 0 until h) {
            var rowSum = 0L
            val rowOffset = y * w
            for (x in 0 until w) {
                val p = pixels[rowOffset + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (r * 77 + g * 150 + b * 29) shr 8
                gray[rowOffset + x] = lum
                rowSum += lum
                integral[rowOffset + x] = if (y == 0) rowSum else integral[rowOffset - w + x] + rowSum
            }
        }

        val radius = (min(w, h) / 16).coerceIn(12, 48)
        val outPixels = IntArray(w * h)

        for (y in 0 until h) {
            val y1 = (y - radius).coerceAtLeast(0)
            val y2 = (y + radius).coerceAtMost(h - 1)
            val rowOffset = y * w
            for (x in 0 until w) {
                val x1 = (x - radius).coerceAtLeast(0)
                val x2 = (x + radius).coerceAtMost(w - 1)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)

                var sum = integral[y2 * w + x2]
                if (y1 > 0) sum -= integral[(y1 - 1) * w + x2]
                if (x1 > 0) sum -= integral[y2 * w + (x1 - 1)]
                if (y1 > 0 && x1 > 0) sum += integral[(y1 - 1) * w + (x1 - 1)]

                val lum = gray[rowOffset + x]
                outPixels[rowOffset + x] = if (lum * count < sum * thresholdFactor) {
                    0xFF000000.toInt() // Negro (texto)
                } else {
                    0xFFFFFFFF.toInt() // Blanco (fondo)
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Ejecuta OCR multi-pasada (original + alto contraste + binarización adaptativa)
     * y combina los resultados por votación ponderada junto con resultados previos de vista previa.
     */
    fun runMultiPassOcr(
        baseBitmap: Bitmap,
        recognizer: TextRecognizer,
        style: BingoStyle,
        priorResults: List<BingoOcrParser.OcrParseResult> = emptyList(),
        onComplete: (BingoOcrParser.OcrParseResult) -> Unit
    ) {
        val normalized = normalizeForOcr(baseBitmap)
        val highContrast = createHighContrastGrayscale(normalized)
        val binary = createAdaptiveThresholdBitmap(normalized)

        val passes = listOf(normalized, highContrast, binary)
        val results = mutableListOf<BingoOcrParser.OcrParseResult>()
        results.addAll(priorResults)

        fun processPass(index: Int) {
            if (index >= passes.size) {
                if (highContrast != normalized) highContrast.recycle()
                if (binary != normalized) binary.recycle()
                if (normalized != baseBitmap) normalized.recycle()
                val merged = BingoOcrParser.mergeResults(results, style)
                onComplete(merged)
                return
            }

            val bmp = passes[index]
            val input = InputImage.fromBitmap(bmp, 0)
            recognizer.process(input)
                .addOnSuccessListener { visionText ->
                    val parsed = BingoOcrParser.parseTextToBingoResult(visionText, style)
                    results.add(parsed)
                    processPass(index + 1)
                }
                .addOnFailureListener {
                    processPass(index + 1)
                }
        }

        processPass(0)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var curW = width
        var curH = height
        while (max(curW, curH) > maxDim * 2) {
            curW /= 2
            curH /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }
}
