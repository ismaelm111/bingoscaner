package com.example.bingo.model

import java.util.UUID

enum class BingoStyle(val displayName: String, val maxNumber: Int) {
    STANDARD_75("Bingo 75 (Estándar)", 75),
    CUSTOM_90("Bingo 90 (Personalizado)", 90);

    fun getColumnIndex(number: Int): Int? {
        return when (this) {
            STANDARD_75 -> when (number) {
                in 1..15 -> 0
                in 16..30 -> 1
                in 31..45 -> 2
                in 46..60 -> 3
                in 61..75 -> 4
                else -> null
            }
            CUSTOM_90 -> when (number) {
                in 1..18 -> 0
                in 19..36 -> 1
                in 37..54 -> 2
                in 55..72 -> 3
                in 73..90 -> 4
                else -> null
            }
        }
    }

    fun getColumnRange(columnIndex: Int): IntRange? {
        return when (this) {
            STANDARD_75 -> when (columnIndex) {
                0 -> 1..15
                1 -> 16..30
                2 -> 31..45
                3 -> 46..60
                4 -> 61..75
                else -> null
            }
            CUSTOM_90 -> when (columnIndex) {
                0 -> 1..18
                1 -> 19..36
                2 -> 37..54
                3 -> 55..72
                4 -> 73..90
                else -> null
            }
        }
    }

    fun getColumnRangeString(columnIndex: Int): String {
        val range = getColumnRange(columnIndex) ?: return ""
        return "${range.first}-${range.last}"
    }
}

enum class BingoPrize(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    FIVE_NUMBERS(
        displayName = "5 Primeros Números",
        shortName = "5 Primeros",
        description = "Marcar 5 números reales en la tabla (sin contar el centro)"
    ),
    QUINA(
        displayName = "Quina (Línea)",
        shortName = "Quina",
        description = "Completar una línea horizontal, vertical o diagonal"
    ),
    DOUBLE_QUINA(
        displayName = "Doble Quina",
        shortName = "2 Quinas",
        description = "Completar dos líneas distintas en la misma tabla"
    ),
    FOUR_CORNERS(
        displayName = "4 Esquinas",
        shortName = "4 Esquinas",
        description = "Marcar las cuatro esquinas de la tabla"
    ),
    FULL_CARD(
        displayName = "Tabla Llena",
        shortName = "Tabla Llena",
        description = "Completar todos los números de la tabla (Bingo)"
    )
}

data class BingoCell(
    val number: Int, // 0 indicates the center FREE space or empty cell
    val isMarked: Boolean = false
)

data class BingoCard(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val grid: List<List<BingoCell>> // 5 rows x 5 columns
) {
    companion object {
        fun createEmpty(): BingoCard {
            val emptyGrid = List(5) { rowIndex ->
                List(5) { colIndex ->
                    if (rowIndex == 2 && colIndex == 2) {
                        BingoCell(number = 0, isMarked = true) // FREE Space
                    } else {
                        BingoCell(number = 0, isMarked = false)
                    }
                }
            }
            return BingoCard(name = "Nueva Tabla", grid = emptyGrid)
        }
    }
}

data class CardProgress(
    val markedNumbersCount: Int, // Excludes center FREE space (0..24)
    val totalValidNumbers: Int,
    val completedLinesCount: Int,
    val winningCells: Set<Pair<Int, Int>>, // Cells part of any completed line
    val hasFourCorners: Boolean,
    val isOneAwayFromQuina: Boolean,
    val isFullCard: Boolean,
    val matchedLastCalled: Boolean
)

sealed class Screen {
    object Home : Screen()
    object Camera : Screen()
    object Verify : Screen()
    object Game : Screen()
}
