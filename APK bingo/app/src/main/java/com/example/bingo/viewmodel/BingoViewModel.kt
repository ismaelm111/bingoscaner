package com.example.bingo.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.bingo.data.BingoStorage
import com.example.bingo.data.InMemoryBingoStorage
import com.example.bingo.data.PersistedBingoState
import com.example.bingo.model.BingoCard
import com.example.bingo.model.BingoCell
import com.example.bingo.model.BingoPrize
import com.example.bingo.model.BingoStyle
import com.example.bingo.model.CardProgress
import com.example.bingo.model.Screen
import java.util.UUID

enum class NotificationType {
    FIVE_NUMBERS,
    LINE,
    DOUBLE_LINE,
    FOUR_CORNERS,
    FULL_CARD
}

enum class LineKind {
    ROW,
    COLUMN,
    MAIN_DIAGONAL,
    SECONDARY_DIAGONAL
}

data class BingoNotification(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val type: NotificationType,
    val prize: BingoPrize,
    val cardId: String = "",
    val cardName: String = "",
    val lineKind: LineKind? = null,
    val lineIndex: Int = -1, // 0..4 for row/col
    val completedLinesCount: Int = 0
)

class CardGameStatus(
    val cardId: String,
    var notified5Numbers: Boolean = false,
    val notifiedRows: MutableSet<Int> = mutableSetOf(),
    val notifiedCols: MutableSet<Int> = mutableSetOf(),
    val notifiedDiagonals: MutableSet<Int> = mutableSetOf(),
    var notifiedDoubleQuina: Boolean = false,
    var notifiedFourCorners: Boolean = false,
    var notifiedFull: Boolean = false
)

class BingoViewModel(
    private val storage: BingoStorage = InMemoryBingoStorage()
) : ViewModel() {

    // Configuración del juego
    var bingoStyle by mutableStateOf(BingoStyle.STANDARD_75)
        private set

    // Listado de tablas/cartones guardados
    var savedCards by mutableStateOf<List<BingoCard>>(emptyList())
        private set

    // Números cantados (conjunto rápido)
    var calledNumbers by mutableStateOf<Set<Int>>(emptySet())
        private set

    // Historial en orden cronológico (más reciente primero)
    var calledNumbersHistory by mutableStateOf<List<Int>>(emptyList())
        private set

    // Último número cantado
    val lastCalledNumber: Int?
        get() = calledNumbersHistory.firstOrNull()

    // Premios que YA fueron ganados
    var claimedPrizes by mutableStateOf<Set<BingoPrize>>(emptySet())
        private set

    // Estado Pro / Sin anuncios persistido
    var isAdFree by mutableStateOf(false)
        private set

    // Navegación simple por estado
    var currentScreen by mutableStateOf<Screen>(Screen.Home)
        private set

    // Cuadrícula temporal del OCR para verificación
    var ocrTempGrid by mutableStateOf<List<List<BingoCell>>>(BingoCard.createEmpty().grid)
        private set

    // Número de celdas detectadas en el último escaneo OCR
    var lastOcrDetectedCount by mutableStateOf<Int?>(null)
        private set

    // Cartón seleccionado para edición/creación
    var editingCardId by mutableStateOf<String?>(null)
        private set

    // Notificaciones de hitos activas
    var activeNotifications by mutableStateOf<List<BingoNotification>>(emptyList())
        private set

    // Rastreadores de notificaciones por cartón
    private val gameStatuses = mutableMapOf<String, CardGameStatus>()

    init {
        val loaded = storage.load()
        bingoStyle = loaded.bingoStyle
        savedCards = loaded.savedCards
        calledNumbersHistory = loaded.calledNumbersHistory
        calledNumbers = loaded.calledNumbersHistory.toSet()
        claimedPrizes = loaded.claimedPrizes
        isAdFree = loaded.isAdFree

        // Sincronizar estados de hitos ya alcanzados sin re-lanzar notificaciones viejas
        recalculateAllCardMarkings(triggerNotifications = false, persist = false)
    }

    fun updateAdFreeStatus(adFree: Boolean) {
        if (isAdFree != adFree) {
            isAdFree = adFree
            storage.saveAdFree(adFree)
        }
    }

    fun changeBingoStyle(style: BingoStyle) {
        bingoStyle = style
        resetGame()
    }

    fun navigateTo(screen: Screen) {
        currentScreen = screen
    }

    fun setTempOcrGrid(grid: List<List<BingoCell>>, detectedCount: Int? = null) {
        ocrTempGrid = grid
        lastOcrDetectedCount = detectedCount
    }

    fun startNewCardCreation() {
        editingCardId = null
        lastOcrDetectedCount = null
        ocrTempGrid = BingoCard.createEmpty().grid
        navigateTo(Screen.Verify)
    }

    fun startCameraScanForNewCard() {
        editingCardId = null
        lastOcrDetectedCount = null
        navigateTo(Screen.Camera)
    }

    fun startCardEditing(card: BingoCard) {
        editingCardId = card.id
        lastOcrDetectedCount = null
        ocrTempGrid = card.grid
        navigateTo(Screen.Verify)
    }

    fun saveCard(name: String, grid: List<List<BingoCell>>) {
        val id = editingCardId
        if (id != null) {
            savedCards = savedCards.map {
                if (it.id == id) it.copy(name = name, grid = grid) else it
            }
        } else {
            val newCard = BingoCard(
                name = name.ifEmpty { "Tabla ${savedCards.size + 1}" },
                grid = grid
            )
            savedCards = savedCards + newCard
        }
        editingCardId = null
        lastOcrDetectedCount = null
        recalculateAllCardMarkings(triggerNotifications = calledNumbers.isNotEmpty(), persist = true)
        navigateTo(Screen.Home)
    }

    fun deleteCard(cardId: String) {
        savedCards = savedCards.filter { it.id != cardId }
        gameStatuses.remove(cardId)
        activeNotifications = activeNotifications.filter { it.cardId != cardId }
        persistState()
    }

    fun togglePrizeClaimed(prize: BingoPrize) {
        if (claimedPrizes.contains(prize)) {
            claimedPrizes = claimedPrizes - prize
            persistState()
        } else {
            markPrizeClaimed(prize)
        }
    }

    fun markPrizeClaimed(prize: BingoPrize) {
        claimedPrizes = claimedPrizes + prize
        activeNotifications = activeNotifications.filter { it.prize != prize }
        persistState()
    }

    fun isPrizeClaimed(prize: BingoPrize): Boolean = claimedPrizes.contains(prize)

    fun enterCalledNumber(number: Int): Boolean {
        if (number !in 1..bingoStyle.maxNumber) return false
        if (calledNumbers.contains(number)) return false
        calledNumbers = calledNumbers + number
        calledNumbersHistory = listOf(number) + calledNumbersHistory
        updateCardMarkingsAndCheckMilestones()
        persistState()
        return true
    }

    fun removeCalledNumber(number: Int) {
        if (!calledNumbers.contains(number)) return
        calledNumbers = calledNumbers - number
        calledNumbersHistory = calledNumbersHistory.filter { it != number }
        recalculateAllCardMarkings(triggerNotifications = false, persist = true)
    }

    fun clearCalledNumbers() {
        calledNumbers = emptySet()
        calledNumbersHistory = emptyList()
        activeNotifications = emptyList()
        recalculateAllCardMarkings(triggerNotifications = false, persist = true)
    }

    fun resetGame() {
        calledNumbers = emptySet()
        calledNumbersHistory = emptyList()
        claimedPrizes = emptySet()
        activeNotifications = emptyList()
        gameStatuses.clear()
        recalculateAllCardMarkings(triggerNotifications = false, persist = true)
    }

    fun dismissNotification(id: String) {
        activeNotifications = activeNotifications.filter { it.id != id }
    }

    fun dismissAndClaimPrize(notification: BingoNotification) {
        dismissNotification(notification.id)
        markPrizeClaimed(notification.prize)
    }

    fun getCardProgress(card: BingoCard): CardProgress {
        var markedNumbersCount = 0
        var totalValidNumbers = 0
        var matchedLastCalled = false
        val last = lastCalledNumber

        for (r in 0..4) {
            for (c in 0..4) {
                if (r == 2 && c == 2) continue
                val cell = card.grid[r][c]
                if (cell.number > 0) {
                    totalValidNumbers++
                    if (cell.isMarked) {
                        markedNumbersCount++
                    }
                    if (last != null && cell.number == last) {
                        matchedLastCalled = true
                    }
                }
            }
        }

        val winningCells = mutableSetOf<Pair<Int, Int>>()
        var completedLines = 0
        var oneAway = false

        fun evaluateLine(coords: List<Pair<Int, Int>>) {
            var marked = 0
            for ((r, c) in coords) {
                val isCenter = r == 2 && c == 2
                val cell = card.grid[r][c]
                if (isCenter || (cell.isMarked && cell.number > 0)) {
                    marked++
                }
            }
            if (marked == 5) {
                completedLines++
                winningCells.addAll(coords)
            } else if (marked == 4) {
                oneAway = true
            }
        }

        for (r in 0..4) evaluateLine((0..4).map { c -> r to c })
        for (c in 0..4) evaluateLine((0..4).map { r -> r to c })
        evaluateLine((0..4).map { i -> i to i })
        evaluateLine((0..4).map { i -> i to (4 - i) })

        val cornerCoords = listOf(0 to 0, 0 to 4, 4 to 0, 4 to 4)
        val hasFourCorners = cornerCoords.all { (r, c) ->
            card.grid[r][c].isMarked && card.grid[r][c].number > 0
        }
        if (hasFourCorners && !isPrizeClaimed(BingoPrize.FOUR_CORNERS)) {
            winningCells.addAll(cornerCoords)
        }

        val isFullCard = totalValidNumbers == 24 && markedNumbersCount == 24

        return CardProgress(
            markedNumbersCount = markedNumbersCount,
            totalValidNumbers = totalValidNumbers,
            completedLinesCount = completedLines,
            winningCells = winningCells,
            hasFourCorners = hasFourCorners,
            isOneAwayFromQuina = oneAway && completedLines == 0 && !isPrizeClaimed(BingoPrize.QUINA),
            isFullCard = isFullCard,
            matchedLastCalled = matchedLastCalled
        )
    }

    private fun persistState() {
        storage.save(
            PersistedBingoState(
                bingoStyle = bingoStyle,
                savedCards = savedCards,
                calledNumbersHistory = calledNumbersHistory,
                claimedPrizes = claimedPrizes,
                isAdFree = isAdFree
            )
        )
    }

    private fun recalculateAllCardMarkings(triggerNotifications: Boolean, persist: Boolean) {
        savedCards = savedCards.map { card ->
            val newGrid = card.grid.mapIndexed { rowIndex, row ->
                row.mapIndexed { colIndex, cell ->
                    if (rowIndex == 2 && colIndex == 2) {
                        cell.copy(isMarked = true)
                    } else {
                        cell.copy(isMarked = cell.number > 0 && calledNumbers.contains(cell.number))
                    }
                }
            }
            card.copy(grid = newGrid)
        }

        gameStatuses.clear()
        savedCards.forEach { card ->
            val status = CardGameStatus(card.id)
            gameStatuses[card.id] = status
            checkCardMilestones(card, status, emitNotifications = triggerNotifications)
        }
        if (persist) persistState()
    }

    private fun updateCardMarkingsAndCheckMilestones() {
        savedCards = savedCards.map { card ->
            val newGrid = card.grid.mapIndexed { rowIndex, row ->
                row.mapIndexed { colIndex, cell ->
                    if (rowIndex == 2 && colIndex == 2) {
                        cell.copy(isMarked = true)
                    } else {
                        cell.copy(isMarked = cell.isMarked || (cell.number > 0 && calledNumbers.contains(cell.number)))
                    }
                }
            }
            val updatedCard = card.copy(grid = newGrid)
            val status = gameStatuses.getOrPut(card.id) { CardGameStatus(card.id) }
            checkCardMilestones(updatedCard, status, emitNotifications = true)
            updatedCard
        }
    }

    private fun isCellMarkedForLine(card: BingoCard, row: Int, col: Int): Boolean {
        if (row == 2 && col == 2) return true
        val cell = card.grid[row][col]
        return cell.isMarked && cell.number > 0
    }

    private fun checkCardMilestones(
        card: BingoCard,
        status: CardGameStatus,
        emitNotifications: Boolean
    ) {
        // 1. Contar casillas marcadas EXCLUYENDO la casilla libre del centro (2, 2)
        var markedNumbersCount = 0
        for (row in 0..4) {
            for (col in 0..4) {
                if (row == 2 && col == 2) continue
                val cell = card.grid[row][col]
                if (cell.isMarked && cell.number > 0) {
                    markedNumbersCount++
                }
            }
        }

        // Hito 1: Primeros 5 números marcados (SIN contar el centro)
        if (!isPrizeClaimed(BingoPrize.FIVE_NUMBERS) && markedNumbersCount >= 5 && !status.notified5Numbers) {
            status.notified5Numbers = true
            if (emitNotifications) {
                triggerNotification(
                    BingoNotification(
                        title = "¡5 Primeros Números!",
                        message = "La tabla \"${card.name}\" completó 5 números marcados (sin contar el centro).",
                        type = NotificationType.FIVE_NUMBERS,
                        prize = BingoPrize.FIVE_NUMBERS,
                        cardId = card.id,
                        cardName = card.name
                    )
                )
            }
        }

        var totalCompletedLines = 0
        val quinaClaimed = isPrizeClaimed(BingoPrize.QUINA)

        // Hito 2: Filas horizontales
        for (row in 0..4) {
            val isRowComplete = (0..4).all { col -> isCellMarkedForLine(card, row, col) }
            if (isRowComplete) {
                totalCompletedLines++
                if (!quinaClaimed && !status.notifiedRows.contains(row)) {
                    status.notifiedRows.add(row)
                    if (emitNotifications) {
                        triggerNotification(
                            BingoNotification(
                                title = "¡Quina! (Línea Horizontal)",
                                message = "Fila ${row + 1} completada en la tabla \"${card.name}\".",
                                type = NotificationType.LINE,
                                prize = BingoPrize.QUINA,
                                cardId = card.id,
                                cardName = card.name,
                                lineKind = LineKind.ROW,
                                lineIndex = row
                            )
                        )
                    }
                }
            }
        }

        // Hito 3: Columnas verticales
        for (col in 0..4) {
            val isColComplete = (0..4).all { row -> isCellMarkedForLine(card, row, col) }
            if (isColComplete) {
                totalCompletedLines++
                if (!quinaClaimed && !status.notifiedCols.contains(col)) {
                    status.notifiedCols.add(col)
                    val colLetter = when (col) {
                        0 -> "B"
                        1 -> "I"
                        2 -> "N"
                        3 -> "G"
                        4 -> "O"
                        else -> ""
                    }
                    if (emitNotifications) {
                        triggerNotification(
                            BingoNotification(
                                title = "¡Quina! (Línea Vertical)",
                                message = "Columna $colLetter completada en la tabla \"${card.name}\".",
                                type = NotificationType.LINE,
                                prize = BingoPrize.QUINA,
                                cardId = card.id,
                                cardName = card.name,
                                lineKind = LineKind.COLUMN,
                                lineIndex = col
                            )
                        )
                    }
                }
            }
        }

        // Hito 4: Diagonal principal
        val isDiag0Complete = (0..4).all { i -> isCellMarkedForLine(card, i, i) }
        if (isDiag0Complete) {
            totalCompletedLines++
            if (!quinaClaimed && !status.notifiedDiagonals.contains(0)) {
                status.notifiedDiagonals.add(0)
                if (emitNotifications) {
                    triggerNotification(
                        BingoNotification(
                            title = "¡Quina! (Diagonal)",
                            message = "Diagonal principal completada en la tabla \"${card.name}\".",
                            type = NotificationType.LINE,
                            prize = BingoPrize.QUINA,
                            cardId = card.id,
                            cardName = card.name,
                            lineKind = LineKind.MAIN_DIAGONAL
                        )
                    )
                }
            }
        }

        // Hito 5: Diagonal secundaria
        val isDiag1Complete = (0..4).all { i -> isCellMarkedForLine(card, i, 4 - i) }
        if (isDiag1Complete) {
            totalCompletedLines++
            if (!quinaClaimed && !status.notifiedDiagonals.contains(1)) {
                status.notifiedDiagonals.add(1)
                if (emitNotifications) {
                    triggerNotification(
                        BingoNotification(
                            title = "¡Quina! (Diagonal)",
                            message = "Diagonal secundaria completada en la tabla \"${card.name}\".",
                            type = NotificationType.LINE,
                            prize = BingoPrize.QUINA,
                            cardId = card.id,
                            cardName = card.name,
                            lineKind = LineKind.SECONDARY_DIAGONAL
                        )
                    )
                }
            }
        }

        // Hito 6: Doble Quina
        if (!isPrizeClaimed(BingoPrize.DOUBLE_QUINA) && totalCompletedLines >= 2 && !status.notifiedDoubleQuina) {
            status.notifiedDoubleQuina = true
            if (emitNotifications) {
                triggerNotification(
                    BingoNotification(
                        title = "¡Doble Quina!",
                        message = "La tabla \"${card.name}\" completó $totalCompletedLines líneas.",
                        type = NotificationType.DOUBLE_LINE,
                        prize = BingoPrize.DOUBLE_QUINA,
                        cardId = card.id,
                        cardName = card.name,
                        completedLinesCount = totalCompletedLines
                    )
                )
            }
        }

        // Hito 7: 4 Esquinas
        val isFourCornersComplete = listOf(0 to 0, 0 to 4, 4 to 0, 4 to 4).all { (r, c) ->
            card.grid[r][c].isMarked && card.grid[r][c].number > 0
        }
        if (!isPrizeClaimed(BingoPrize.FOUR_CORNERS) && isFourCornersComplete && !status.notifiedFourCorners) {
            status.notifiedFourCorners = true
            if (emitNotifications) {
                triggerNotification(
                    BingoNotification(
                        title = "¡4 Esquinas!",
                        message = "La tabla \"${card.name}\" completó las cuatro esquinas.",
                        type = NotificationType.FOUR_CORNERS,
                        prize = BingoPrize.FOUR_CORNERS,
                        cardId = card.id,
                        cardName = card.name
                    )
                )
            }
        }

        // Hito 8: Tabla llena
        val isFullComplete = markedNumbersCount == 24
        if (!isPrizeClaimed(BingoPrize.FULL_CARD) && isFullComplete && !status.notifiedFull) {
            status.notifiedFull = true
            if (emitNotifications) {
                triggerNotification(
                    BingoNotification(
                        title = "¡TABLA LLENA!",
                        message = "La tabla \"${card.name}\" está completamente llena. ¡BINGO!",
                        type = NotificationType.FULL_CARD,
                        prize = BingoPrize.FULL_CARD,
                        cardId = card.id,
                        cardName = card.name
                    )
                )
            }
        }
    }

    private fun triggerNotification(notification: BingoNotification) {
        activeNotifications = activeNotifications + notification
    }

    class Factory(private val storage: BingoStorage) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BingoViewModel(storage) as T
        }
    }
}
