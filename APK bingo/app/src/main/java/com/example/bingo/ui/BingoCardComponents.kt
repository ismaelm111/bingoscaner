package com.example.bingo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bingo.R
import com.example.bingo.model.BingoCard
import com.example.bingo.model.BingoCell
import com.example.bingo.model.CardProgress

val BingoColumnColors = listOf(
    Color(0xFF38BDF8), // B - Azul cielo
    Color(0xFFFB7185), // I - Coral
    Color(0xFF34D399), // N - Esmeralda
    Color(0xFFFBBF24), // G - Ámbar
    Color(0xFFA78BFA)  // O - Violeta
)

val BingoColumnHeaders = listOf("B", "I", "N", "G", "O")

/**
 * Vista principal adaptable de una tabla de Bingo.
 * Ajusta automáticamente tipografía, radios, espaciado e íconos según el ancho real disponible
 * (teléfonos pequeños, teléfonos grandes, tablets y vista en cuadrícula).
 */
@Composable
fun BingoTableCard(
    card: BingoCard,
    progress: CardProgress,
    lastCalledNumber: Int?,
    isFiveNumbersActive: Boolean,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cardBorderColor = when {
        progress.isFullCard -> Color(0xFFFFD700)
        progress.completedLinesCount > 0 -> Color(0xFF10B981)
        progress.matchedLastCalled -> Color(0xFFFACC15)
        progress.isOneAwayFromQuina -> Color(0xFFF59E0B)
        else -> Color(0xFF3B3459)
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cardWidthDp = maxWidth.value
        val isTinyCard = compact || cardWidthDp < 240f
        val outerPadding = when {
            cardWidthDp < 200f -> 6.dp
            isTinyCard -> 8.dp
            cardWidthDp > 420f -> 16.dp
            else -> 12.dp
        }
        val gridPadding = if (isTinyCard) 4.dp else 8.dp
        val cellSpacing = when {
            cardWidthDp < 200f -> 2.dp
            isTinyCard -> 3.dp
            cardWidthDp > 420f -> 7.dp
            else -> 5.dp
        }
        val approxCellDp = ((cardWidthDp - (outerPadding.value + gridPadding.value) * 2f - cellSpacing.value * 4f) / 5f)
            .coerceAtLeast(20f)

        val numberFontSize = (approxCellDp * 0.38f).coerceIn(9f, 23f).sp
        val headerFontSize = (approxCellDp * 0.40f).coerceIn(10f, 22f).sp
        val starSize = (approxCellDp * 0.40f).coerceIn(11f, 24.dp.value).dp
        val showFreeText = !isTinyCard && approxCellDp >= 44f
        val showDauberCircle = !isTinyCard && approxCellDp >= 42f
        val titleFontSize = when {
            cardWidthDp < 200f -> 12.sp
            isTinyCard -> 13.sp
            cardWidthDp > 420f -> 20.sp
            else -> 17.sp
        }
        val outerShape = RoundedCornerShape(if (isTinyCard) 14.dp else 20.dp)
        val cellRadius = (approxCellDp * 0.19f).coerceIn(4f, 11f).dp

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B172C)),
            shape = outerShape,
            border = BorderStroke(
                if (progress.matchedLastCalled || progress.completedLinesCount > 0) 2.dp else 1.dp,
                cardBorderColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(outerPadding),
                verticalArrangement = Arrangement.spacedBy(if (isTinyCard) 5.dp else 8.dp)
            ) {
                // Encabezado con nombre de la tabla + estado rápido
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = titleFontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isTinyCard) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                val metaFont = if (cardWidthDp < 310f) 10.sp else 12.sp
                                Text(
                                    text = "${progress.markedNumbersCount}/24",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = metaFont,
                                    fontWeight = FontWeight.Medium
                                )
                                if (isFiveNumbersActive) {
                                    val count5 = progress.markedNumbersCount.coerceAtMost(5)
                                    Text(
                                        text = stringResource(R.string.card_first_five_progress, count5),
                                        color = if (count5 >= 5) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                        fontSize = metaFont,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (progress.completedLinesCount > 0) {
                                    Text(
                                        text = if (progress.completedLinesCount == 1) {
                                            stringResource(R.string.card_line_singular, progress.completedLinesCount)
                                        } else {
                                            stringResource(R.string.card_line_plural, progress.completedLinesCount)
                                        },
                                        color = Color(0xFF34D399),
                                        fontSize = metaFont,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    when {
                        progress.isFullCard -> StatusPill(stringResource(R.string.card_badge_bingo), Color(0xFFFFD700), Color.Black, isTinyCard)
                        progress.matchedLastCalled && lastCalledNumber != null ->
                            StatusPill("¡#$lastCalledNumber!", Color(0xFFFACC15), Color.Black, isTinyCard)
                        progress.completedLinesCount > 0 ->
                            StatusPill(stringResource(R.string.card_badge_line), Color(0xFF10B981), Color.Black, isTinyCard)
                        progress.isOneAwayFromQuina ->
                            StatusPill(stringResource(R.string.card_badge_one_away), Color(0xFFF59E0B), Color.Black, isTinyCard)
                        isTinyCard ->
                            StatusPill("${progress.markedNumbersCount}/24", Color(0xFF2E2747), Color(0xFFE2E8F0), true)
                    }
                }

                // Cuadrícula B-I-N-G-O
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF110E1D), RoundedCornerShape(if (isTinyCard) 9.dp else 13.dp))
                        .padding(gridPadding),
                    verticalArrangement = Arrangement.spacedBy(cellSpacing)
                ) {
                    // Cabecera B I N G O con color por columna
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(cellSpacing)
                    ) {
                        BingoColumnHeaders.forEachIndexed { colIndex, letter ->
                            val accent = BingoColumnColors[colIndex]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        color = accent.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(cellRadius)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = accent.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(cellRadius)
                                    )
                                    .padding(vertical = if (isTinyCard) 2.dp else 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter,
                                    color = accent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = headerFontSize
                                )
                            }
                        }
                    }

                    // 5 filas x 5 columnas
                    for (rowIndex in 0..4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(cellSpacing)
                        ) {
                            for (colIndex in 0..4) {
                                val isCenter = rowIndex == 2 && colIndex == 2
                                val cell = card.grid[rowIndex][colIndex]
                                val isWinningCell = progress.winningCells.contains(rowIndex to colIndex)
                                val isLastHit = !isCenter && lastCalledNumber != null && cell.number == lastCalledNumber && cell.isMarked
                                val colAccent = BingoColumnColors[colIndex]

                                BingoCellTile(
                                    cell = cell,
                                    isCenter = isCenter,
                                    isWinningCell = isWinningCell,
                                    isLastHit = isLastHit,
                                    colAccent = colAccent,
                                    numberFontSize = numberFontSize,
                                    starSize = starSize,
                                    cellRadius = cellRadius,
                                    showFreeText = showFreeText,
                                    showDauberCircle = showDauberCircle,
                                    compact = isTinyCard,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BingoCellTile(
    cell: BingoCell,
    isCenter: Boolean,
    isWinningCell: Boolean,
    isLastHit: Boolean,
    colAccent: Color,
    numberFontSize: TextUnit,
    starSize: Dp,
    cellRadius: Dp,
    showFreeText: Boolean,
    showDauberCircle: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val tileShape = RoundedCornerShape(cellRadius)

    val containerBrush = when {
        isLastHit -> Brush.radialGradient(listOf(Color(0xFFFDE047), Color(0xFFCA8A04)))
        isCenter && isWinningCell -> Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFFD4AF37)))
        isCenter -> Brush.linearGradient(listOf(Color(0xFFD4AF37).copy(alpha = 0.35f), Color(0xFF92400E).copy(alpha = 0.35f)))
        isWinningCell -> Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF059669)))
        cell.isMarked -> Brush.linearGradient(listOf(colAccent.copy(alpha = 0.85f), Color(0xFF7C3AED).copy(alpha = 0.9f)))
        else -> Brush.linearGradient(listOf(Color(0xFF1E1A30), Color(0xFF1A162B)))
    }

    val borderColor = when {
        isLastHit -> Color(0xFFFFFBEB)
        isWinningCell -> Color(0xFF6EE7B7)
        isCenter -> Color(0xFFD4AF37)
        cell.isMarked -> colAccent
        else -> Color(0xFF2D2745)
    }

    val borderWidth = when {
        isLastHit -> if (compact) 1.5.dp else 2.5.dp
        isWinningCell -> if (compact) 1.dp else 2.dp
        else -> 1.dp
    }

    Box(
        modifier = modifier
            .clip(tileShape)
            .background(containerBrush)
            .border(borderWidth, borderColor, tileShape),
        contentAlignment = Alignment.Center
    ) {
        if (isCenter) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = stringResource(R.string.free_space),
                    tint = if (isWinningCell) Color.White else Color(0xFFFBBF24),
                    modifier = Modifier.size(starSize)
                )
                if (showFreeText) {
                    Text(
                        text = stringResource(R.string.free_space),
                        color = if (isWinningCell) Color.White else Color(0xFFFDE68A),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 8.sp,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        } else {
            if (cell.isMarked && showDauberCircle) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.84f)
                        .clip(CircleShape)
                        .background(
                            if (isLastHit) Color.Black.copy(alpha = 0.12f)
                            else Color.White.copy(alpha = 0.14f)
                        )
                )
            }
            Text(
                text = if (cell.number == 0) "—" else cell.number.toString(),
                color = when {
                    isLastHit -> Color(0xFF111827)
                    cell.isMarked -> Color.White
                    cell.number == 0 -> Color(0xFF475569)
                    else -> Color(0xFFF1F5F9)
                },
                fontWeight = if (cell.isMarked || isLastHit) FontWeight.Black else FontWeight.Bold,
                fontSize = numberFontSize,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    compact: Boolean
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(20.dp)
    ) {
        Text(
            text = text,
            color = contentColor,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (compact) 9.sp else 11.sp,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp
            )
        )
    }
}

/**
 * Vista miniatura legible con números reales para la pantalla de Inicio (escala al ancho de la tarjeta).
 */
@Composable
fun ReadableMiniBingoGrid(
    grid: List<List<BingoCell>>,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cellHeight = (maxWidth.value / 11.5f).coerceIn(20f, 30f).dp
        val numFont = (maxWidth.value / 26f).coerceIn(10f, 13f).sp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF120F20), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFF2D2745), RoundedCornerShape(10.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                BingoColumnHeaders.forEachIndexed { idx, letter ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(BingoColumnColors[idx].copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            color = BingoColumnColors[idx],
                            fontSize = numFont,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            for (r in 0..4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (c in 0..4) {
                        val isCenter = r == 2 && c == 2
                        val cell = grid[r][c]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(cellHeight)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        isCenter -> Color(0xFFD4AF37).copy(alpha = 0.25f)
                                        cell.number > 0 -> Color(0xFF1E1A33)
                                        else -> Color(0xFF3F1D2E)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCenter) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(12.dp)
                                )
                            } else {
                                Text(
                                    text = if (cell.number > 0) cell.number.toString() else "?",
                                    color = if (cell.number > 0) Color(0xFFE2E8F0) else Color(0xFFFF6B6B),
                                    fontSize = numFont,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
