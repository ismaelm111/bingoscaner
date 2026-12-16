package com.example.bingo.data

import android.content.Context
import com.example.bingo.model.BingoCard
import com.example.bingo.model.BingoCell
import com.example.bingo.model.BingoPrize
import com.example.bingo.model.BingoStyle
import org.json.JSONArray
import org.json.JSONObject

data class PersistedBingoState(
    val bingoStyle: BingoStyle = BingoStyle.STANDARD_75,
    val savedCards: List<BingoCard> = emptyList(),
    val calledNumbersHistory: List<Int> = emptyList(),
    val claimedPrizes: Set<BingoPrize> = emptySet(),
    val isAdFree: Boolean = false
)

interface BingoStorage {
    fun load(): PersistedBingoState
    fun save(state: PersistedBingoState)
    fun saveAdFree(adFree: Boolean)
    fun loadAdFree(): Boolean
}

/**
 * Implementación en memoria para pruebas unitarias JVM.
 */
class InMemoryBingoStorage(
    private var state: PersistedBingoState = PersistedBingoState()
) : BingoStorage {
    override fun load(): PersistedBingoState = state
    override fun save(state: PersistedBingoState) {
        this.state = state
    }
    override fun saveAdFree(adFree: Boolean) {
        this.state = this.state.copy(isAdFree = adFree)
    }
    override fun loadAdFree(): Boolean = state.isAdFree
}

/**
 * Persistencia local en el dispositivo usando SharedPreferences + JSON.
 * Conserva tablas, estilo de Bingo, números cantados, premios ganados y estado sin anuncios.
 */
class SharedPreferencesBingoStorage(context: Context) : BingoStorage {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): PersistedBingoState {
        val rawJson = prefs.getString(KEY_STATE_JSON, null)
        val adFree = prefs.getBoolean(KEY_AD_FREE, false)
        if (rawJson.isNullOrBlank()) {
            return PersistedBingoState(isAdFree = adFree)
        }

        return try {
            val root = JSONObject(rawJson)

            val styleName = root.optString("style", BingoStyle.STANDARD_75.name)
            val style = runCatching { BingoStyle.valueOf(styleName) }.getOrDefault(BingoStyle.STANDARD_75)

            val historyList = mutableListOf<Int>()
            val historyArr = root.optJSONArray("calledHistory")
            if (historyArr != null) {
                for (i in 0 until historyArr.length()) {
                    val num = historyArr.optInt(i, -1)
                    if (num in 1..90) historyList.add(num)
                }
            }
            val calledSet = historyList.toSet()

            val claimedSet = mutableSetOf<BingoPrize>()
            val claimedArr = root.optJSONArray("claimedPrizes")
            if (claimedArr != null) {
                for (i in 0 until claimedArr.length()) {
                    val prizeName = claimedArr.optString(i, "")
                    runCatching { BingoPrize.valueOf(prizeName) }.getOrNull()?.let { claimedSet.add(it) }
                }
            }

            val cards = mutableListOf<BingoCard>()
            val cardsArr = root.optJSONArray("cards")
            if (cardsArr != null) {
                for (i in 0 until cardsArr.length()) {
                    val cardObj = cardsArr.optJSONObject(i) ?: continue
                    val id = cardObj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() }
                    val name = cardObj.optString("name", "Tabla ${i + 1}")
                    val gridArr = cardObj.optJSONArray("grid") ?: continue
                    if (gridArr.length() != 5) continue

                    val grid = List(5) { r ->
                        val rowArr = gridArr.optJSONArray(r)
                        List(5) { c ->
                            if (r == 2 && c == 2) {
                                BingoCell(number = 0, isMarked = true)
                            } else {
                                val num = rowArr?.optInt(c, 0) ?: 0
                                BingoCell(number = num, isMarked = num > 0 && num in calledSet)
                            }
                        }
                    }
                    cards.add(BingoCard(id = id, name = name, grid = grid))
                }
            }

            PersistedBingoState(
                bingoStyle = style,
                savedCards = cards,
                calledNumbersHistory = historyList,
                claimedPrizes = claimedSet,
                isAdFree = adFree
            )
        } catch (_: Exception) {
            PersistedBingoState(isAdFree = adFree)
        }
    }

    override fun save(state: PersistedBingoState) {
        try {
            val root = JSONObject()
            root.put("style", state.bingoStyle.name)

            val historyArr = JSONArray()
            state.calledNumbersHistory.forEach { historyArr.put(it) }
            root.put("calledHistory", historyArr)

            val claimedArr = JSONArray()
            state.claimedPrizes.forEach { claimedArr.put(it.name) }
            root.put("claimedPrizes", claimedArr)

            val cardsArr = JSONArray()
            state.savedCards.forEach { card ->
                val cardObj = JSONObject()
                cardObj.put("id", card.id)
                cardObj.put("name", card.name)
                val gridArr = JSONArray()
                for (r in 0..4) {
                    val rowArr = JSONArray()
                    for (c in 0..4) {
                        rowArr.put(card.grid[r][c].number)
                    }
                    gridArr.put(rowArr)
                }
                cardObj.put("grid", gridArr)
                cardsArr.put(cardObj)
            }
            root.put("cards", cardsArr)

            prefs.edit()
                .putString(KEY_STATE_JSON, root.toString())
                .putBoolean(KEY_AD_FREE, state.isAdFree)
                .apply()
        } catch (_: Exception) {
        }
    }

    override fun saveAdFree(adFree: Boolean) {
        prefs.edit().putBoolean(KEY_AD_FREE, adFree).apply()
    }

    override fun loadAdFree(): Boolean = prefs.getBoolean(KEY_AD_FREE, false)

    companion object {
        private const val PREFS_NAME = "bingo_scanner_storage_v1"
        private const val KEY_STATE_JSON = "bingo_state_json"
        private const val KEY_AD_FREE = "ad_free_unlocked"
    }
}
