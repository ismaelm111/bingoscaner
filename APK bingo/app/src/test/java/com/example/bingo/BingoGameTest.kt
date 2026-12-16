package com.example.bingo

import com.example.bingo.data.InMemoryBingoStorage
import com.example.bingo.model.BingoCard
import com.example.bingo.model.BingoCell
import com.example.bingo.model.BingoPrize
import com.example.bingo.model.BingoStyle
import com.example.bingo.viewmodel.BingoViewModel
import com.example.bingo.viewmodel.NotificationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BingoGameTest {

    private fun createStandardCard(): BingoCard {
        val validGrid = listOf(
            listOf(BingoCell(1), BingoCell(16), BingoCell(31), BingoCell(46), BingoCell(61)),
            listOf(BingoCell(2), BingoCell(17), BingoCell(32), BingoCell(47), BingoCell(62)),
            listOf(BingoCell(3), BingoCell(18), BingoCell(0, true), BingoCell(48), BingoCell(63)),
            listOf(BingoCell(4), BingoCell(19), BingoCell(34), BingoCell(49), BingoCell(64)),
            listOf(BingoCell(5), BingoCell(20), BingoCell(35), BingoCell(50), BingoCell(65))
        )
        return BingoCard(id = "test-card-1", name = "Tabla de Prueba", grid = validGrid)
    }

    @Test
    fun testFiveNumbersDoesNotCountCenterFreeSpace() {
        val viewModel = BingoViewModel()
        viewModel.changeBingoStyle(BingoStyle.STANDARD_75)
        val card = createStandardCard()
        viewModel.saveCard(card.name, card.grid)

        // Cantar 4 números en la tabla (1, 16, 31, 46).
        // El centro FREE NO debe contar para los 5 primeros números.
        viewModel.enterCalledNumber(1)
        viewModel.enterCalledNumber(16)
        viewModel.enterCalledNumber(31)
        viewModel.enterCalledNumber(46)

        val progressAfter4 = viewModel.getCardProgress(viewModel.savedCards.first())
        assertEquals(4, progressAfter4.markedNumbersCount)
        assertFalse(
            "NO debe notificar 5 primeros con solo 4 números + el centro libre",
            viewModel.activeNotifications.any { it.type == NotificationType.FIVE_NUMBERS }
        )

        // Al cantar el 5to número real (2), AHORA SÍ debe disparar "5 Primeros Números"
        viewModel.enterCalledNumber(2)
        val progressAfter5 = viewModel.getCardProgress(viewModel.savedCards.first())
        assertEquals(5, progressAfter5.markedNumbersCount)
        assertTrue(
            "Debe notificar los primeros 5 números al marcar 5 números reales",
            viewModel.activeNotifications.any { it.type == NotificationType.FIVE_NUMBERS }
        )
    }

    @Test
    fun testClaimedPrizesSuppressNotifications() {
        val viewModel = BingoViewModel()
        viewModel.changeBingoStyle(BingoStyle.STANDARD_75)
        val card = createStandardCard()
        viewModel.saveCard(card.name, card.grid)

        // Marcar "5 Primeros" y "Quina" como YA GANADOS por otros jugadores
        viewModel.markPrizeClaimed(BingoPrize.FIVE_NUMBERS)
        viewModel.markPrizeClaimed(BingoPrize.QUINA)
        assertTrue(viewModel.isPrizeClaimed(BingoPrize.FIVE_NUMBERS))
        assertTrue(viewModel.isPrizeClaimed(BingoPrize.QUINA))

        // Completar toda la Fila 1 (5 números reales + 1 línea horizontal)
        listOf(1, 16, 31, 46, 61).forEach { viewModel.enterCalledNumber(it) }

        // Ninguna alerta de 5 primeros ni de Quina debe dispararse
        assertFalse(viewModel.activeNotifications.any { it.prize == BingoPrize.FIVE_NUMBERS })
        assertFalse(viewModel.activeNotifications.any { it.prize == BingoPrize.QUINA })

        // Pero 4 Esquinas sigue activo: completamos las otras dos esquinas (5 y 65)
        viewModel.enterCalledNumber(5)
        viewModel.enterCalledNumber(65)
        assertTrue(
            "4 Esquinas debe seguir notificando si no se marcó como ya ganado",
            viewModel.activeNotifications.any { it.type == NotificationType.FOUR_CORNERS }
        )
    }

    @Test
    fun testWinConditionsAndDismissAndClaim() {
        val viewModel = BingoViewModel()
        viewModel.changeBingoStyle(BingoStyle.STANDARD_75)
        val card = createStandardCard()
        viewModel.saveCard(card.name, card.grid)

        // Completar Fila 1 (1, 16, 31, 46, 61) -> dispara 5 Primeros Y Quina (Fila 1)
        listOf(1, 16, 31, 46, 61).forEach { viewModel.enterCalledNumber(it) }

        val notifs = viewModel.activeNotifications
        assertTrue(notifs.any { it.type == NotificationType.FIVE_NUMBERS })
        assertTrue(notifs.any { it.type == NotificationType.LINE && it.message.contains("Fila 1") })

        // Usar dismissAndClaimPrize en la notificación de Quina
        val quinaNotif = notifs.first { it.prize == BingoPrize.QUINA }
        viewModel.dismissAndClaimPrize(quinaNotif)
        assertTrue(viewModel.isPrizeClaimed(BingoPrize.QUINA))

        // Completar Fila 2 -> NO debe volver a notificar Quina, pero SÍ Doble Quina
        listOf(2, 17, 32, 47, 62).forEach { viewModel.enterCalledNumber(it) }
        assertFalse(viewModel.activeNotifications.any { it.prize == BingoPrize.QUINA })
        assertTrue(viewModel.activeNotifications.any { it.type == NotificationType.DOUBLE_LINE })

        // Reiniciar partida debe limpiar premios ganados y números cantados
        viewModel.resetGame()
        assertTrue(viewModel.calledNumbers.isEmpty())
        assertTrue(viewModel.claimedPrizes.isEmpty())
        assertTrue(viewModel.activeNotifications.isEmpty())
    }

    @Test
    fun testStatePersistenceAcrossRestarts() {
        val sharedStorage = InMemoryBingoStorage()
        val firstSession = BingoViewModel(sharedStorage)
        firstSession.changeBingoStyle(BingoStyle.CUSTOM_90)

        val card = createStandardCard()
        firstSession.saveCard("Tabla Guardada", card.grid)
        firstSession.enterCalledNumber(1)
        firstSession.enterCalledNumber(16)
        firstSession.markPrizeClaimed(BingoPrize.FIVE_NUMBERS)
        firstSession.updateAdFreeStatus(true)

        // Simular cierre y reapertura de la app con un nuevo ViewModel usando el mismo almacenamiento
        val restoredSession = BingoViewModel(sharedStorage)
        assertEquals(BingoStyle.CUSTOM_90, restoredSession.bingoStyle)
        assertEquals(1, restoredSession.savedCards.size)
        assertEquals("Tabla Guardada", restoredSession.savedCards.first().name)
        assertEquals(listOf(16, 1), restoredSession.calledNumbersHistory)
        assertTrue(restoredSession.isPrizeClaimed(BingoPrize.FIVE_NUMBERS))
        assertTrue(restoredSession.isAdFree)
        // Las casillas marcadas deben restaurarse correctamente
        assertTrue(restoredSession.savedCards.first().grid[0][0].isMarked)
        assertTrue(restoredSession.savedCards.first().grid[0][1].isMarked)
        // No debe disparar notificaciones viejas al restaurar
        assertTrue(restoredSession.activeNotifications.isEmpty())
    }
}
