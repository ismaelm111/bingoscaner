package com.example.bingo.ocr

import com.example.bingo.model.BingoCell
import com.example.bingo.model.BingoStyle
import com.google.mlkit.vision.text.Text
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object BingoOcrParser {

    data class OcrToken(
        val text: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val centerX: Float get() = (left + right) / 2f
        val centerY: Float get() = (top + bottom) / 2f
        val width: Float get() = (right - left).coerceAtLeast(1f)
        val height: Float get() = (bottom - top).coerceAtLeast(1f)
    }

    data class OcrParseResult(
        val grid: List<List<BingoCell>>,
        val detectedCount: Int
    )

    private data class Candidate(
        val value: Int,
        val expectedCol: Int,
        val rawX: Float,
        val rawY: Float,
        val width: Float,
        val height: Float,
        val confidence: Float,
        var rx: Float = rawX,
        var ry: Float = rawY
    )

    private data class HeaderInfo(
        val bottomY: Float,
        val angleRad: Float,
        val colCenters: Map<Int, Pair<Float, Float>>, // colIndex -> (cx, cy)
        val tokenIndices: Set<Int>
    )

    private data class FreeAnchor(
        val rawX: Float,
        val rawY: Float,
        var rx: Float = rawX,
        var ry: Float = rawY
    )

    fun parseTextToBingoGrid(text: Text, style: BingoStyle): List<List<BingoCell>> {
        return parseTextToBingoResult(text, style).grid
    }

    fun parseTextToBingoResult(text: Text, style: BingoStyle): OcrParseResult {
        val tokens = mutableListOf<OcrToken>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                if (line.elements.isNotEmpty()) {
                    for (element in line.elements) {
                        val rect = element.boundingBox ?: continue
                        val trimmed = element.text.trim()
                        if (trimmed.isNotEmpty()) {
                            tokens.add(
                                OcrToken(
                                    text = trimmed,
                                    left = rect.left.toFloat(),
                                    top = rect.top.toFloat(),
                                    right = rect.right.toFloat(),
                                    bottom = rect.bottom.toFloat()
                                )
                            )
                        }
                    }
                } else {
                    val rect = line.boundingBox ?: continue
                    val trimmed = line.text.trim()
                    if (trimmed.isNotEmpty()) {
                        tokens.add(
                            OcrToken(
                                text = trimmed,
                                left = rect.left.toFloat(),
                                top = rect.top.toFloat(),
                                right = rect.right.toFloat(),
                                bottom = rect.bottom.toFloat()
                            )
                        )
                    }
                }
            }
        }
        return parseTokensToBingoResult(tokens, style)
    }

    fun parseTokensToBingoResult(tokens: List<OcrToken>, style: BingoStyle): OcrParseResult {
        if (tokens.isEmpty()) return emptyResult()

        // 1. Detectar encabezado B-I-N-G-O (si existe) para anclar columnas y filtrar ruido superior
        val headerInfo = detectBingoHeader(tokens)

        // 2. Detectar casilla central FREE / LIBRE / GRATIS (si existe)
        val freeAnchor = detectFreeAnchor(tokens, headerInfo)

        // 3. Extraer candidatos numéricos limpios (manejando ruido, bordes y números fusionados)
        val rawCandidates = extractNumericCandidates(tokens, headerInfo, style)
        if (rawCandidates.isEmpty()) return emptyResult()

        // 4. Filtrar por tamaño de fuente (descarta números de serie pequeños o títulos enormes)
        val sizeFiltered = filterByFontSize(rawCandidates)
        val candidates = if (sizeFiltered.size >= 4) sizeFiltered else rawCandidates

        // 5. Estimar inclinación leve de la foto y enderezar coordenadas (deskew)
        val angleRad = estimateSkewAngle(candidates, headerInfo)
        val pivotX = candidates.map { it.rawX }.average().toFloat()
        val pivotY = candidates.map { it.rawY }.average().toFloat()
        val cosA = cos(-angleRad)
        val sinA = sin(-angleRad)

        fun rotateX(x: Float, y: Float): Float = (x - pivotX) * cosA - (y - pivotY) * sinA + pivotX
        fun rotateY(x: Float, y: Float): Float = (x - pivotX) * sinA + (y - pivotY) * cosA + pivotY

        for (c in candidates) {
            c.rx = rotateX(c.rawX, c.rawY)
            c.ry = rotateY(c.rawX, c.rawY)
        }
        if (freeAnchor != null) {
            freeAnchor.rx = rotateX(freeAnchor.rawX, freeAnchor.rawY)
            freeAnchor.ry = rotateY(freeAnchor.rawX, freeAnchor.rawY)
        }
        val rotatedHeaderCols = headerInfo?.colCenters?.mapValues { (_, pt) ->
            rotateX(pt.first, pt.second)
        } ?: emptyMap()

        // 6. Ajustar geometría horizontal de las 5 columnas (x0, colStep) con RANSAC robusto
        val colModel = fitHorizontalGrid(candidates, rotatedHeaderCols, freeAnchor)
            ?: return fallbackColumnParse(candidates, style)

        val (x0, colStep) = colModel
        val colX = FloatArray(5) { col -> x0 + col * colStep }

        // Filtrar candidatos que caigan dentro de las 5 columnas y coincidan con su columna esperada
        val inColCandidates = candidates.filter { cand ->
            val spatialCol = ((cand.rx - x0) / colStep).roundToInt()
            spatialCol in 0..4 &&
                abs(cand.rx - colX[spatialCol]) <= 0.48f * colStep &&
                cand.expectedCol == spatialCol
        }

        if (inColCandidates.size < 3) {
            return fallbackColumnParse(candidates, style)
        }

        // 7. Ajustar geometría vertical de las 5 filas (y0, rowStep) evitando desfases cuando falta un número
        val headerMinY = headerInfo?.bottomY?.let { rotateY(pivotX, it) }
        val rowModel = fitVerticalGrid(inColCandidates, colStep, freeAnchor, headerMinY)
            ?: return fallbackColumnParse(inColCandidates, style)

        val (y0, rowStep) = rowModel
        val rowY = FloatArray(5) { row -> y0 + row * rowStep }

        // 8. Asignar cada candidato a su celda exacta (row, col) sin duplicados por columna
        val grid = createEmptyMutableGrid()
        val cellCandidates = Array(5) { Array(5) { mutableListOf<Pair<Candidate, Float>>() } }

        for (cand in inColCandidates) {
            val c = cand.expectedCol
            val r = ((cand.ry - y0) / rowStep).roundToInt()
            if (r !in 0..4) continue
            if (r == 2 && c == 2) continue

            val dxNorm = abs(cand.rx - colX[c]) / colStep
            val dyNorm = abs(cand.ry - rowY[r]) / rowStep
            if (dxNorm <= 0.48f && dyNorm <= 0.46f) {
                val dist = hypot(dxNorm, dyNorm) - (cand.confidence - 1f) * 0.2f
                cellCandidates[r][c].add(cand to dist)
            }
        }

        for (c in 0..4) {
            // Ordenar todas las asignaciones de la columna por cercanía al centro de celda
            val assignments = mutableListOf<Triple<Int, Candidate, Float>>()
            for (r in 0..4) {
                if (r == 2 && c == 2) continue
                val best = cellCandidates[r][c].minByOrNull { it.second } ?: continue
                assignments.add(Triple(r, best.first, best.second))
            }
            assignments.sortBy { it.third }

            val usedValues = mutableSetOf<Int>()
            val filledRows = mutableSetOf<Int>()

            for ((r, cand, _) in assignments) {
                if (r in filledRows || cand.value in usedValues) continue
                grid[r][c] = BingoCell(number = cand.value, isMarked = false)
                usedValues.add(cand.value)
                filledRows.add(r)
            }

            // Si alguna fila quedó vacía por un duplicado descartado, intentar con el segundo mejor candidato de esa celda
            for (r in 0..4) {
                if (r == 2 && c == 2) continue
                if (r in filledRows) continue
                val fallback = cellCandidates[r][c]
                    .sortedBy { it.second }
                    .firstOrNull { it.first.value !in usedValues }
                if (fallback != null) {
                    grid[r][c] = BingoCell(number = fallback.first.value, isMarked = false)
                    usedValues.add(fallback.first.value)
                    filledRows.add(r)
                }
            }
        }

        val count = countDetectedNumbers(grid)
        // Si el ajuste 2D encontró muy pocos pero el fallback por columna encuentra mucho más, comparar
        if (count < 8) {
            val fb = fallbackColumnParse(candidates, style)
            if (fb.detectedCount > count + 4) return fb
        }

        return OcrParseResult(grid = grid, detectedCount = count)
    }

    /**
     * Combina resultados de múltiples pasadas de preprocesamiento o múltiples frames de cámara
     * mediante votación ponderada por celda, evitando duplicados en la misma columna.
     */
    fun mergeResults(results: List<OcrParseResult>, style: BingoStyle): OcrParseResult {
        val validResults = results.filter { it.detectedCount > 0 }
        if (validResults.isEmpty()) return emptyResult()
        if (validResults.size == 1) return validResults.first()

        // Matriz de votos por celda: [row][col] -> Map<numero, peso>
        val votes = Array(5) { Array(5) { mutableMapOf<Int, Float>() } }

        for (result in validResults) {
            val passWeight = 1f + (result.detectedCount / 24f) * 1.5f
            for (r in 0..4) {
                for (c in 0..4) {
                    if (r == 2 && c == 2) continue
                    val value = result.grid[r][c].number
                    if (value > 0 && style.getColumnIndex(value) == c) {
                        votes[r][c][value] = (votes[r][c][value] ?: 0f) + passWeight
                    }
                }
            }
        }

        val mergedGrid = createEmptyMutableGrid()

        for (c in 0..4) {
            // Resolver por columna eligiendo primero las celdas con mayor consenso
            val options = mutableListOf<Triple<Int, Int, Float>>() // row, value, weight
            for (r in 0..4) {
                if (r == 2 && c == 2) continue
                for ((value, weight) in votes[r][c]) {
                    options.add(Triple(r, value, weight))
                }
            }
            options.sortByDescending { it.third }

            val usedRows = mutableSetOf<Int>()
            val usedValues = mutableSetOf<Int>()

            for ((r, value, _) in options) {
                if (r in usedRows || value in usedValues) continue
                mergedGrid[r][c] = BingoCell(number = value, isMarked = false)
                usedRows.add(r)
                usedValues.add(value)
            }
        }

        return OcrParseResult(
            grid = mergedGrid,
            detectedCount = countDetectedNumbers(mergedGrid)
        )
    }

    fun countDetectedNumbers(grid: List<List<BingoCell>>): Int {
        var count = 0
        for (r in 0..4) {
            for (c in 0..4) {
                if (r == 2 && c == 2) continue
                if (grid[r][c].number > 0) count++
            }
        }
        return count
    }

    private fun detectBingoHeader(tokens: List<OcrToken>): HeaderInfo? {
        val letterToCol = mapOf('B' to 0, 'I' to 1, 'N' to 2, 'G' to 3, 'O' to 4)

        // Caso 1: Token único "BINGO"
        val combinedIndex = tokens.indexOfFirst { token ->
            val cleaned = token.text.uppercase().filter { it.isLetter() }
            cleaned == "BINGO" || cleaned == "B1NGO" || cleaned == "BING0"
        }
        if (combinedIndex >= 0) {
            val t = tokens[combinedIndex]
            // Verificar que esté en la mitad superior de los tokens
            val minY = tokens.minOf { it.top }
            val maxY = tokens.maxOf { it.bottom }
            if (t.centerY < minY + (maxY - minY) * 0.45f) {
                val step = t.width / 5f
                val centers = (0..4).associateWith { c ->
                    (t.left + step * (c + 0.5f)) to t.centerY
                }
                return HeaderInfo(
                    bottomY = t.bottom,
                    angleRad = 0f,
                    colCenters = centers,
                    tokenIndices = setOf(combinedIndex)
                )
            }
        }

        // Caso 2: Letras individuales B, I, N, G, O en la misma banda horizontal
        val letterTokens = tokens.mapIndexedNotNull { idx, tok ->
            val upper = tok.text.trim().uppercase().trim('|', '.', '-', '_', '[', ']')
            if (upper.length == 1 && upper[0] in letterToCol) {
                Triple(idx, letterToCol[upper[0]]!!, tok)
            } else {
                null
            }
        }

        if (letterTokens.size < 3) return null

        val minY = tokens.minOf { it.top }
        val maxY = tokens.maxOf { it.bottom }
        val upperLimit = minY + (maxY - minY) * 0.45f
        val topLetters = letterTokens.filter { it.third.centerY <= upperLimit }
        if (topLetters.size < 3) return null

        // Buscar el mejor grupo horizontal ordenado B < I < N < G < O
        var bestGroup = emptyList<Triple<Int, Int, OcrToken>>()
        for (anchor in topLetters) {
            val bandTol = (anchor.third.height * 1.4f).coerceAtLeast(24f)
            val sameBand = topLetters
                .filter { abs(it.third.centerY - anchor.third.centerY) <= bandTol }
                .groupBy { it.second }
                .mapValues { (_, list) -> list.minByOrNull { abs(it.third.centerY - anchor.third.centerY) }!! }
                .values
                .sortedBy { it.second }

            // Verificar orden creciente en X
            val strictlyIncreasing = sameBand.zipWithNext().all { (a, b) -> b.third.centerX > a.third.centerX }
            if (strictlyIncreasing && sameBand.size > bestGroup.size) {
                bestGroup = sameBand
            }
        }

        if (bestGroup.size < 3) return null

        val first = bestGroup.first().third
        val last = bestGroup.last().third
        val angle = atan2(last.centerY - first.centerY, last.centerX - first.centerX)
            .coerceIn(-0.35f, 0.35f)

        return HeaderInfo(
            bottomY = bestGroup.maxOf { it.third.bottom },
            angleRad = angle,
            colCenters = bestGroup.associate { it.second to (it.third.centerX to it.third.centerY) },
            tokenIndices = bestGroup.map { it.first }.toSet()
        )
    }

    private fun detectFreeAnchor(tokens: List<OcrToken>, headerInfo: HeaderInfo?): FreeAnchor? {
        val keywords = setOf("FREE", "LIBRE", "GRATIS", "STAR", "★", "☆", "FREE!", "LIBRE!")
        val headerIndices = headerInfo?.tokenIndices ?: emptySet()
        val headerBottom = headerInfo?.bottomY ?: Float.NEGATIVE_INFINITY

        val candidate = tokens.mapIndexedNotNull { idx, tok ->
            if (idx in headerIndices) return@mapIndexedNotNull null
            if (tok.centerY <= headerBottom) return@mapIndexedNotNull null
            val upper = tok.text.trim().uppercase()
            val lettersOnly = upper.filter { it.isLetter() }
            if (upper in keywords || lettersOnly in setOf("FREE", "LIBRE", "GRATIS")) {
                tok
            } else {
                null
            }
        }.firstOrNull() ?: return null

        return FreeAnchor(rawX = candidate.centerX, rawY = candidate.centerY)
    }

    private fun extractNumericCandidates(
        tokens: List<OcrToken>,
        headerInfo: HeaderInfo?,
        style: BingoStyle
    ): List<Candidate> {
        val result = mutableListOf<Candidate>()
        val headerIndices = headerInfo?.tokenIndices ?: emptySet()
        val minAllowedY = headerInfo?.bottomY?.let { it - 6f } ?: Float.NEGATIVE_INFINITY

        for ((index, token) in tokens.withIndex()) {
            if (index in headerIndices) continue
            if (token.bottom < minAllowedY) continue

            val rawText = token.text.trim()
            if (rawText.isEmpty()) continue

            // Descartar palabras alfabéticas claras (ej. "TABLA", "LIBRE", "SERIE", "BINGO")
            val letterCount = rawText.count { it.isLetter() }
            val digitCount = rawText.count { it.isDigit() }
            if (letterCount >= 3 && digitCount == 0) continue
            if (letterCount >= 4) continue

            // Dividir por delimitadores comunes cuando ML Kit junta celdas (ej. "14-28", "14/28", "5 21")
            val subParts = splitTokenWithBounds(token)
            for (part in subParts) {
                parseSubTokenIntoCandidates(part, style, result)
            }
        }

        return result
    }

    private fun splitTokenWithBounds(token: OcrToken): List<OcrToken> {
        val text = token.text
        val separators = charArrayOf(' ', '\t', '-', '_', '/', '\\', ',', ';', ':', '•', '·', '—', '–', '+')

        // Si contiene separadores internos, dividir con interpolación proporcional de X
        val parts = mutableListOf<Pair<Int, Int>>() // startIdx, endIdx (exclusive)
        var start = -1
        for (i in text.indices) {
            val ch = text[i]
            val isSep = ch in separators || (ch == '|' && i > 0 && i < text.lastIndex)
            if (isSep) {
                if (start >= 0) {
                    parts.add(start to i)
                    start = -1
                }
            } else if (start < 0) {
                start = i
            }
        }
        if (start >= 0) parts.add(start to text.length)

        if (parts.size <= 1) return listOf(token)

        val totalLen = text.length.coerceAtLeast(1).toFloat()
        return parts.map { (s, e) ->
            val subText = text.substring(s, e)
            val subLeft = token.left + token.width * (s / totalLen)
            val subRight = token.left + token.width * (e / totalLen)
            OcrToken(
                text = subText,
                left = subLeft,
                top = token.top,
                right = subRight,
                bottom = token.bottom
            )
        }
    }

    private fun parseSubTokenIntoCandidates(
        token: OcrToken,
        style: BingoStyle,
        out: MutableList<Candidate>
    ) {
        // Quitar bordes y signos de puntuación de los extremos
        val stripped = token.text.trim(
            '|', '[', ']', '(', ')', '{', '}', '.', ',', '-', '_', ':', ';', '*', '\'', '"', '~', '#', '°', 'º'
        )
        if (stripped.isEmpty()) return

        // 1. Si es un número puro directamente
        if (stripped.all { it.isDigit() }) {
            addParsedDigits(stripped, token, style, confidence = 1.0f, out = out)
            return
        }

        // 2. Intentar corregir confusiones OCR frecuentes (O->0, l/I->1, S->5, Z->2, B->8, etc.)
        if (stripped.length <= 4) {
            val normalized = normalizeOcrLookalikes(stripped)
            if (normalized != null) {
                addParsedDigits(normalized, token, style, confidence = 0.82f, out = out)
            }
        }
    }

    private fun normalizeOcrLookalikes(raw: String): String? {
        val hasRealDigit = raw.any { it.isDigit() }
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch.isDigit() -> sb.append(ch)
                ch == 'O' || ch == 'o' || ch == 'Q' || ch == 'D' -> sb.append('0')
                ch == 'I' || ch == 'l' || ch == '!' || ch == '|' -> sb.append('1')
                ch == 'Z' || ch == 'z' -> sb.append('2')
                ch == 'S' || ch == 's' -> sb.append('5')
                ch == 'b' -> sb.append('6')
                ch == 'G' && hasRealDigit -> sb.append('6')
                ch == 'T' && hasRealDigit -> sb.append('7')
                ch == 'B' && hasRealDigit -> sb.append('8')
                ch == 'g' || ch == 'q' -> sb.append('9')
                else -> return null
            }
        }
        val result = sb.toString()
        // Evitar convertir una sola letra aislada (como "O", "I", "S") sin evidencia de dígito salvo casos claros
        if (raw.length == 1 && !hasRealDigit) return null
        return result
    }

    private fun addParsedDigits(
        digits: String,
        token: OcrToken,
        style: BingoStyle,
        confidence: Float,
        out: MutableList<Candidate>
    ) {
        when (digits.length) {
            1, 2 -> {
                val value = digits.toIntOrNull() ?: return
                val col = style.getColumnIndex(value) ?: return
                out.add(
                    Candidate(
                        value = value,
                        expectedCol = col,
                        rawX = token.centerX,
                        rawY = token.centerY,
                        width = token.width,
                        height = token.height,
                        confidence = confidence
                    )
                )
            }
            3 -> {
                // Posibles dos celdas fusionadas (ej. "723" -> 7 y 23, o "148" -> menos común)
                val split12Left = digits.substring(0, 1).toIntOrNull()
                val split12Right = digits.substring(1, 3).toIntOrNull()
                val col12L = split12Left?.let { style.getColumnIndex(it) }
                val col12R = split12Right?.let { style.getColumnIndex(it) }

                val split21Left = digits.substring(0, 2).toIntOrNull()
                val split21Right = digits.substring(2, 3).toIntOrNull()
                val col21L = split21Left?.let { style.getColumnIndex(it) }
                val col21R = split21Right?.let { style.getColumnIndex(it) }

                if (col12L != null && col12R != null && col12R == col12L + 1) {
                    emitSplitPair(split12Left, col12L, split12Right, col12R, 1f / 3f, token, confidence * 0.85f, out)
                } else if (col21L != null && col21R != null && col21R == col21L + 1) {
                    emitSplitPair(split21Left, col21L, split21Right, col21R, 2f / 3f, token, confidence * 0.85f, out)
                }
            }
            4 -> {
                // Dos números de 2 dígitos fusionados (ej. "1428" -> 14 y 28)
                val leftNum = digits.substring(0, 2).toIntOrNull() ?: return
                val rightNum = digits.substring(2, 4).toIntOrNull() ?: return
                val colL = style.getColumnIndex(leftNum) ?: return
                val colR = style.getColumnIndex(rightNum) ?: return
                if (colR > colL) {
                    emitSplitPair(leftNum, colL, rightNum, colR, 0.5f, token, confidence * 0.85f, out)
                }
            }
            // >4 dígitos suele ser número de serie / código de barras -> ignorar
        }
    }

    private fun emitSplitPair(
        leftVal: Int,
        colL: Int,
        rightVal: Int,
        colR: Int,
        splitFraction: Float,
        token: OcrToken,
        confidence: Float,
        out: MutableList<Candidate>
    ) {
        val midX = token.left + token.width * splitFraction
        out.add(
            Candidate(
                value = leftVal,
                expectedCol = colL,
                rawX = (token.left + midX) / 2f,
                rawY = token.centerY,
                width = midX - token.left,
                height = token.height,
                confidence = confidence
            )
        )
        out.add(
            Candidate(
                value = rightVal,
                expectedCol = colR,
                rawX = (midX + token.right) / 2f,
                rawY = token.centerY,
                width = token.right - midX,
                height = token.height,
                confidence = confidence
            )
        )
    }

    private fun filterByFontSize(candidates: List<Candidate>): List<Candidate> {
        if (candidates.size < 6) return candidates
        val sortedHeights = candidates.map { it.height }.sorted()
        val medianH = sortedHeights[sortedHeights.size / 2]
        if (medianH <= 1f) return candidates
        return candidates.filter { it.height in (0.42f * medianH)..(2.4f * medianH) }
    }

    private fun estimateSkewAngle(candidates: List<Candidate>, headerInfo: HeaderInfo?): Float {
        if (headerInfo != null && headerInfo.colCenters.size >= 3 && abs(headerInfo.angleRad) > 0.002f) {
            return headerInfo.angleRad.coerceIn(-0.35f, 0.35f)
        }

        val angles = mutableListOf<Float>()
        for (i in candidates.indices) {
            val a = candidates[i]
            for (j in i + 1 until candidates.size) {
                val b = candidates[j]
                if (b.expectedCol <= a.expectedCol) continue
                val dx = b.rawX - a.rawX
                if (dx <= a.height * 0.8f) continue
                val dy = b.rawY - a.rawY
                if (abs(dy) < dx * 0.35f && abs(dy) < a.height * 1.6f) {
                    angles.add(atan2(dy, dx))
                }
            }
        }
        if (angles.size < 3) return 0f
        angles.sort()
        return angles[angles.size / 2].coerceIn(-0.35f, 0.35f)
    }

    private fun fitHorizontalGrid(
        candidates: List<Candidate>,
        headerCols: Map<Int, Float>,
        freeAnchor: FreeAnchor?
    ): Pair<Float, Float>? {
        val proposals = mutableListOf<Pair<Float, Float>>() // (x0, colStep)

        // Propuestas desde pares de candidatos de distintas columnas
        for (i in candidates.indices) {
            val a = candidates[i]
            for (j in i + 1 until candidates.size) {
                val b = candidates[j]
                val dCol = b.expectedCol - a.expectedCol
                if (dCol == 0) continue
                val step = (b.rx - a.rx) / dCol
                if (step < 12f) continue
                val x0 = a.rx - a.expectedCol * step
                proposals.add(x0 to step)
            }
        }

        // Propuestas desde el encabezado B-I-N-G-O
        val headerList = headerCols.entries.toList()
        for (i in headerList.indices) {
            for (j in i + 1 until headerList.size) {
                val (c1, x1) = headerList[i]
                val (c2, x2) = headerList[j]
                val step = (x2 - x1) / (c2 - c1)
                if (step >= 12f) {
                    proposals.add((x1 - c1 * step) to step)
                }
            }
        }

        if (proposals.isEmpty()) return null

        var bestScore = -1f
        var bestModel: Pair<Float, Float>? = null

        for ((x0, step) in proposals) {
            var score = 0f
            val seenCols = mutableSetOf<Int>()
            for (c in candidates) {
                val expectedX = x0 + c.expectedCol * step
                val err = abs(c.rx - expectedX)
                if (err <= 0.36f * step) {
                    score += c.confidence * (1f - err / (0.5f * step))
                    seenCols.add(c.expectedCol)
                }
            }
            // Bonus si el encabezado coincide
            for ((hc, hx) in headerCols) {
                if (abs(hx - (x0 + hc * step)) <= 0.35f * step) {
                    score += 0.8f
                }
            }
            // Bonus si el ancla FREE coincide con la columna 2
            if (freeAnchor != null && abs(freeAnchor.rx - (x0 + 2f * step)) <= 0.35f * step) {
                score += 1.0f
            }
            // Preferir modelos que cubran varias columnas
            score += seenCols.size * 0.25f

            if (score > bestScore) {
                bestScore = score
                bestModel = x0 to step
            }
        }

        val initial = bestModel ?: return null

        // Refinar (x0, colStep) por mínimos cuadrados sobre los inliers del mejor modelo
        val inliers = candidates.filter { c ->
            abs(c.rx - (initial.first + c.expectedCol * initial.second)) <= 0.38f * initial.second
        }
        return refineLinear1D(inliers.map { it.expectedCol.toFloat() to it.rx }) ?: initial
    }

    private fun fitVerticalGrid(
        inColCandidates: List<Candidate>,
        colStep: Float,
        freeAnchor: FreeAnchor?,
        headerMinY: Float?
    ): Pair<Float, Float>? {
        val minStep = colStep * 0.42f
        val maxStep = colStep * 1.95f

        val proposals = mutableListOf<Pair<Float, Float>>() // (y0, rowStep)

        // 1. Propuestas por pares dentro de la misma columna
        val byCol = inColCandidates.groupBy { it.expectedCol }
        for ((col, list) in byCol) {
            val sorted = list.sortedBy { it.ry }
            for (i in sorted.indices) {
                for (j in i + 1 until sorted.size) {
                    val dy = sorted[j].ry - sorted[i].ry
                    if (dy <= 1f) continue
                    for (r1 in 0..3) {
                        if (col == 2 && r1 == 2) continue
                        for (r2 in r1 + 1..4) {
                            if (col == 2 && r2 == 2) continue
                            val step = dy / (r2 - r1)
                            if (step in minStep..maxStep) {
                                proposals.add((sorted[i].ry - r1 * step) to step)
                            }
                        }
                    }
                }
            }
        }

        // 2. Propuestas combinando cualquier candidato con el ancla central FREE (fila 2)
        if (freeAnchor != null) {
            for (c in inColCandidates) {
                val dy = c.ry - freeAnchor.ry
                if (abs(dy) <= 1f) continue
                for (r in listOf(0, 1, 3, 4)) {
                    val step = dy / (r - 2)
                    if (step in minStep..maxStep) {
                        proposals.add((freeAnchor.ry - 2f * step) to step)
                    }
                }
            }
        }

        // 3. Propuesta basada en rango vertical total (minY..maxY) y paso ~ colStep
        val minY = inColCandidates.minOf { it.ry }
        val maxY = inColCandidates.maxOf { it.ry }
        if (maxY > minY) {
            for (span in 1..4) {
                val step = (maxY - minY) / span
                if (step in minStep..maxStep) {
                    for (startRow in 0..(4 - span)) {
                        proposals.add((minY - startRow * step) to step)
                    }
                }
            }
        }
        // También probar step = colStep (celdas cuadradas) anclado a cada candidato
        for (c in inColCandidates) {
            for (r in 0..4) {
                if (c.expectedCol == 2 && r == 2) continue
                proposals.add((c.ry - r * colStep) to colStep)
            }
        }

        if (proposals.isEmpty()) return null

        var bestScore = Float.NEGATIVE_INFINITY
        var bestModel: Pair<Float, Float>? = null

        for ((y0, step) in proposals) {
            // Descartar modelos que se metan muy arriba del encabezado B-I-N-G-O
            if (headerMinY != null && y0 < headerMinY - 0.15f * step) continue

            val coveredCells = mutableMapOf<Pair<Int, Int>, Float>()
            for (c in inColCandidates) {
                val r = ((c.ry - y0) / step).roundToInt()
                if (r !in 0..4) continue
                if (r == 2 && c.expectedCol == 2) continue
                val err = abs(c.ry - (y0 + r * step))
                if (err <= 0.36f * step) {
                    val cellScore = c.confidence * (1f - err / (0.45f * step))
                    val key = r to c.expectedCol
                    val prev = coveredCells[key]
                    if (prev == null || cellScore > prev) {
                        coveredCells[key] = cellScore
                    }
                }
            }

            if (coveredCells.isEmpty()) continue

            var score = coveredCells.values.sum()

            // Bonus fuerte si el ancla central FREE coincide con la fila 2
            if (freeAnchor != null) {
                val freeErr = abs(freeAnchor.ry - (y0 + 2f * step))
                if (freeErr <= 0.35f * step) {
                    score += 2.0f * (1f - freeErr / (0.45f * step))
                }
            }

            // Pequeña penalización si el aspecto de celda está demasiado deformado respecto a colStep
            val aspectRatio = step / colStep
            if (aspectRatio < 0.65f || aspectRatio > 1.45f) {
                score -= abs(aspectRatio - 1f) * 0.8f
            }

            // Pequeño bonus si todas las filas 0..4 tienen representación
            val distinctRows = coveredCells.keys.map { it.first }.toSet().size
            score += distinctRows * 0.15f

            if (score > bestScore) {
                bestScore = score
                bestModel = y0 to step
            }
        }

        val initial = bestModel ?: return null

        // Refinar (y0, rowStep) por mínimos cuadrados sobre los inliers
        val inlierPairs = mutableListOf<Pair<Float, Float>>()
        for (c in inColCandidates) {
            val r = ((c.ry - initial.first) / initial.second).roundToInt()
            if (r in 0..4 && !(r == 2 && c.expectedCol == 2)) {
                if (abs(c.ry - (initial.first + r * initial.second)) <= 0.38f * initial.second) {
                    inlierPairs.add(r.toFloat() to c.ry)
                }
            }
        }
        if (freeAnchor != null && abs(freeAnchor.ry - (initial.first + 2f * initial.second)) <= 0.38f * initial.second) {
            inlierPairs.add(2f to freeAnchor.ry)
        }

        return refineLinear1D(inlierPairs) ?: initial
    }

    private fun refineLinear1D(points: List<Pair<Float, Float>>): Pair<Float, Float>? {
        if (points.size < 2) return null
        val n = points.size.toFloat()
        val meanX = points.sumOf { it.first.toDouble() }.toFloat() / n
        val meanY = points.sumOf { it.second.toDouble() }.toFloat() / n
        var num = 0f
        var den = 0f
        for ((x, y) in points) {
            val dx = x - meanX
            num += dx * (y - meanY)
            den += dx * dx
        }
        if (den < 1e-4f) return null
        val slope = num / den
        if (slope <= 5f) return null
        val intercept = meanY - slope * meanX
        return intercept to slope
    }

    private fun fallbackColumnParse(candidates: List<Candidate>, style: BingoStyle): OcrParseResult {
        val columns = List(5) { mutableListOf<Candidate>() }
        for (c in candidates) {
            val col = style.getColumnIndex(c.value) ?: continue
            if (columns[col].none { it.value == c.value }) {
                columns[col].add(c)
            }
        }
        val grid = createEmptyMutableGrid()
        for (colIndex in 0..4) {
            val sorted = columns[colIndex].sortedBy { it.rawY }
            val targetRows = if (colIndex == 2) listOf(0, 1, 3, 4) else listOf(0, 1, 2, 3, 4)
            for (i in 0 until minOf(sorted.size, targetRows.size)) {
                grid[targetRows[i]][colIndex] = BingoCell(number = sorted[i].value, isMarked = false)
            }
        }
        return OcrParseResult(grid = grid, detectedCount = countDetectedNumbers(grid))
    }

    private fun createEmptyMutableGrid(): MutableList<MutableList<BingoCell>> {
        return MutableList(5) { rowIndex ->
            MutableList(5) { colIndex ->
                if (rowIndex == 2 && colIndex == 2) {
                    BingoCell(number = 0, isMarked = true)
                } else {
                    BingoCell(number = 0, isMarked = false)
                }
            }
        }
    }

    private fun emptyResult(): OcrParseResult {
        return OcrParseResult(grid = createEmptyMutableGrid(), detectedCount = 0)
    }
}
