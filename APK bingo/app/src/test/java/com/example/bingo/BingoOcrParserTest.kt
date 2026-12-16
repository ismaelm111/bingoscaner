package com.example.bingo

import com.example.bingo.model.BingoStyle
import com.example.bingo.ocr.BingoOcrParser
import com.example.bingo.ocr.BingoOcrParser.OcrToken
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class BingoOcrParserTest {

    private val sample75 = listOf(
        listOf(3, 19, 33, 47, 62),
        listOf(7, 22, 38, 52, 66),
        listOf(11, 25, 0, 56, 70),
        listOf(14, 28, 42, 59, 73),
        listOf(15, 30, 44, 60, 75)
    )

    private fun buildTokensFromGrid(
        grid: List<List<Int>>,
        originX: Float = 100f,
        originY: Float = 200f,
        colStep: Float = 120f,
        rowStep: Float = 110f,
        cellW: Float = 46f,
        cellH: Float = 44f,
        includeHeader: Boolean = true,
        includeFree: Boolean = true,
        skipCells: Set<Pair<Int, Int>> = emptySet(),
        overrideText: Map<Pair<Int, Int>, String> = emptyMap(),
        angleDeg: Float = 0f
    ): List<OcrToken> {
        val tokens = mutableListOf<OcrToken>()
        val rad = Math.toRadians(angleDeg.toDouble()).toFloat()
        val cosA = cos(rad)
        val sinA = sin(rad)
        val pivotX = originX + 2f * colStep
        val pivotY = originY + 2f * rowStep

        fun addRotatedToken(text: String, cx: Float, cy: Float, w: Float, h: Float) {
            val rx = (cx - pivotX) * cosA - (cy - pivotY) * sinA + pivotX
            val ry = (cx - pivotX) * sinA + (cy - pivotY) * cosA + pivotY
            tokens.add(OcrToken(text, rx - w / 2f, ry - h / 2f, rx + w / 2f, ry + h / 2f))
        }

        if (includeHeader) {
            val headers = listOf("B", "I", "N", "G", "O")
            headers.forEachIndexed { col, ch ->
                addRotatedToken(ch, originX + col * colStep, originY - rowStep, 50f, 52f)
            }
        }

        for (r in 0..4) {
            for (c in 0..4) {
                if (r to c in skipCells) continue
                val cx = originX + c * colStep
                val cy = originY + r * rowStep
                if (r == 2 && c == 2) {
                    if (includeFree) {
                        addRotatedToken("LIBRE", cx, cy, 70f, 36f)
                    }
                } else {
                    val label = overrideText[r to c] ?: grid[r][c].toString()
                    addRotatedToken(label, cx, cy, cellW, cellH)
                }
            }
        }
        return tokens
    }

    @Test
    fun testCleanStandard75Card() {
        val tokens = buildTokensFromGrid(sample75)
        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.STANDARD_75)

        assertEquals(24, result.detectedCount)
        for (r in 0..4) {
            for (c in 0..4) {
                assertEquals("Mismatch at ($r,$c)", sample75[r][c], result.grid[r][c].number)
            }
        }
    }

    @Test
    fun testMissingCellsDoNotShiftOtherRows() {
        // Faltan (1, 0) y (0, 3): el resto de la columna debe mantenerse en sus filas originales
        val skipped = setOf(1 to 0, 0 to 3, 3 to 2)
        val tokens = buildTokensFromGrid(sample75, skipCells = skipped)
        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.STANDARD_75)

        assertEquals(21, result.detectedCount)
        assertEquals(3, result.grid[0][0].number)
        assertEquals(0, result.grid[1][0].number) // Vacía en fila 1, NO desplazada
        assertEquals(11, result.grid[2][0].number)
        assertEquals(14, result.grid[3][0].number)
        assertEquals(15, result.grid[4][0].number)

        assertEquals(0, result.grid[0][3].number)
        assertEquals(52, result.grid[1][3].number)
        assertEquals(56, result.grid[2][3].number)
        assertEquals(59, result.grid[3][3].number)
        assertEquals(60, result.grid[4][3].number)

        assertEquals(33, result.grid[0][2].number)
        assertEquals(38, result.grid[1][2].number)
        assertEquals(0, result.grid[3][2].number)
        assertEquals(44, result.grid[4][2].number)
    }

    @Test
    fun testNoiseAndSerialNumbersOutsideGridAreIgnored() {
        val tokens = buildTokensFromGrid(sample75).toMutableList()
        // Número de serie encima del encabezado B-I-N-G-O
        tokens.add(OcrToken("No.", 80f, 15f, 120f, 35f))
        tokens.add(OcrToken("12", 125f, 15f, 155f, 35f))
        tokens.add(OcrToken("04521", 400f, 15f, 520f, 35f))
        // Número pequeño de pie de página debajo de la tabla
        tokens.add(OcrToken("8", 100f, 760f, 114f, 775f))
        // Cartón vecino a la derecha
        tokens.add(OcrToken("5", 820f, 200f, 860f, 244f))
        tokens.add(OcrToken("21", 940f, 200f, 980f, 244f))

        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.STANDARD_75)

        assertEquals(24, result.detectedCount)
        for (r in 0..4) {
            for (c in 0..4) {
                assertEquals("Mismatch at ($r,$c)", sample75[r][c], result.grid[r][c].number)
            }
        }
    }

    @Test
    fun testOcrCharacterLookalikesAndBorders() {
        val noisyOverrides = mapOf(
            (0 to 0) to "|3|",
            (1 to 0) to "7.",
            (2 to 0) to "ll",   // 11
            (3 to 0) to "l4",   // 14
            (4 to 1) to "3O",   // 30
            (1 to 3) to "S2",   // 52
            (4 to 3) to "6O"    // 60
        )
        val tokens = buildTokensFromGrid(sample75, overrideText = noisyOverrides)
        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.STANDARD_75)

        assertEquals(24, result.detectedCount)
        for (r in 0..4) {
            for (c in 0..4) {
                assertEquals("Mismatch at ($r,$c)", sample75[r][c], result.grid[r][c].number)
            }
        }
    }

    @Test
    fun testFusedAdjacentNumbersAreSplit() {
        // Omitimos (3,0)=14 y (3,1)=28 y los inyectamos como un solo token fusionado "1428"
        val tokens = buildTokensFromGrid(sample75, skipCells = setOf(3 to 0, 3 to 1)).toMutableList()
        // Col 0 está en x=100, Col 1 en x=220, Fila 3 en y=530
        tokens.add(OcrToken("1428", 80f, 508f, 240f, 552f))

        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.STANDARD_75)
        assertEquals(24, result.detectedCount)
        assertEquals(14, result.grid[3][0].number)
        assertEquals(28, result.grid[3][1].number)
    }

    @Test
    fun testTiltedCardDeskew() {
        val tokens = buildTokensFromGrid(sample75, angleDeg = 8.5f)
        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.STANDARD_75)

        assertEquals(24, result.detectedCount)
        for (r in 0..4) {
            for (c in 0..4) {
                assertEquals("Mismatch at ($r,$c)", sample75[r][c], result.grid[r][c].number)
            }
        }
    }

    @Test
    fun testCustom90BingoCard() {
        val sample90 = listOf(
            listOf(2, 20, 39, 57, 74),
            listOf(6, 24, 43, 61, 79),
            listOf(10, 29, 0, 65, 83),
            listOf(14, 33, 49, 69, 86),
            listOf(18, 36, 54, 72, 90)
        )
        val tokens = buildTokensFromGrid(sample90)
        val result = BingoOcrParser.parseTokensToBingoResult(tokens, BingoStyle.CUSTOM_90)

        assertEquals(24, result.detectedCount)
        for (r in 0..4) {
            for (c in 0..4) {
                assertEquals("Mismatch at ($r,$c)", sample90[r][c], result.grid[r][c].number)
            }
        }
    }

    @Test
    fun testMultiPassMergeRecoversMissingCells() {
        val pass1 = BingoOcrParser.parseTokensToBingoResult(
            buildTokensFromGrid(sample75, skipCells = setOf(0 to 0, 2 to 3)),
            BingoStyle.STANDARD_75
        )
        val pass2 = BingoOcrParser.parseTokensToBingoResult(
            buildTokensFromGrid(sample75, skipCells = setOf(1 to 1, 4 to 4)),
            BingoStyle.STANDARD_75
        )
        val pass3 = BingoOcrParser.parseTokensToBingoResult(
            buildTokensFromGrid(sample75, skipCells = setOf(3 to 2)),
            BingoStyle.STANDARD_75
        )

        val merged = BingoOcrParser.mergeResults(listOf(pass1, pass2, pass3), BingoStyle.STANDARD_75)
        assertEquals(24, merged.detectedCount)
        for (r in 0..4) {
            for (c in 0..4) {
                assertEquals("Merged mismatch at ($r,$c)", sample75[r][c], merged.grid[r][c].number)
            }
        }
    }
}
