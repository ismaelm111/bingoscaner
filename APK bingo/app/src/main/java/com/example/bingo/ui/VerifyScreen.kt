package com.example.bingo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bingo.R
import com.example.bingo.model.BingoCell
import com.example.bingo.model.BingoStyle
import com.example.bingo.model.Screen
import com.example.bingo.viewmodel.BingoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyScreen(
    viewModel: BingoViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val style = viewModel.bingoStyle
    val metrics = rememberResponsiveMetrics()

    var cardName by remember {
        val existingCard = viewModel.savedCards.find { it.id == viewModel.editingCardId }
        mutableStateOf(existingCard?.name ?: "")
    }

    val gridState = remember(viewModel.ocrTempGrid) {
        val initialGrid = viewModel.ocrTempGrid
        mutableStateListOf<MutableList<String>>().apply {
            for (row in 0..4) {
                val rowList = mutableStateListOf<String>()
                for (col in 0..4) {
                    val num = initialGrid[row][col].number
                    if (row == 2 && col == 2) {
                        rowList.add("FREE")
                    } else {
                        rowList.add(if (num == 0) "" else num.toString())
                    }
                }
                add(rowList)
            }
        }
    }

    val columnDuplicates = Array(5) { mutableSetOf<Int>() }
    var validCount = 0
    var emptyCount = 0
    var invalidCount = 0

    for (c in 0..4) {
        val seen = mutableSetOf<Int>()
        for (r in 0..4) {
            if (r == 2 && c == 2) continue
            val str = gridState[r][c]
            val parsed = str.toIntOrNull()
            when {
                str.isEmpty() -> emptyCount++
                parsed == null || style.getColumnIndex(parsed) != c -> invalidCount++
                !seen.add(parsed) -> {
                    columnDuplicates[c].add(parsed)
                    invalidCount++
                }
                else -> validCount++
            }
        }
    }
    val hasDuplicates = columnDuplicates.any { it.isNotEmpty() }

    fun saveAndExit() {
        val finalGrid = List(5) { r ->
            List(5) { c ->
                if (r == 2 && c == 2) {
                    BingoCell(number = 0, isMarked = true)
                } else {
                    val num = gridState[r][c].toIntOrNull() ?: 0
                    BingoCell(number = num, isMarked = false)
                }
            }
        }
        val fallbackName = context.getString(R.string.default_card_name, viewModel.savedCards.size + 1)
        viewModel.saveCard(
            name = cardName.trim().ifEmpty { fallbackName },
            grid = finalGrid
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (viewModel.editingCardId != null) {
                                stringResource(R.string.verify_edit_title)
                            } else {
                                stringResource(R.string.verify_new_title)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = if (metrics.isCompactPhone) 16.sp else 18.sp
                        )
                        Text(
                            text = stringResource(R.string.verify_valid_cells, validCount, style.localizedName()),
                            color = if (validCount == 24 && !hasDuplicates) Color(0xFF34D399) else Color(0xFFFBBF24),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (viewModel.editingCardId == null) {
                        TextButton(
                            onClick = { viewModel.navigateTo(Screen.Camera) },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF38BDF8))
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.verify_rescan), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E1B2E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        containerColor = Color(0xFF12101F)
    ) { paddingValues ->
        if (metrics.useTwoPaneLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = metrics.horizontalPadding, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .width(if (metrics.widthClass == WindowWidthClass.EXPANDED) 340.dp else 280.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OcrStatusBanner(ocrCount = viewModel.lastOcrDetectedCount)
                    CardNameField(cardName = cardName, onNameChange = { cardName = it })
                    ValidationWarningBanner(emptyCount, invalidCount, hasDuplicates)
                    Spacer(modifier = Modifier.height(4.dp))
                    SaveCardButton(onClick = { saveAndExit() })
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val maxGridWidth = minOf(maxWidth, (maxHeight - 24.dp) * 0.92f, 480.dp).coerceAtLeast(240.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        EditableBingoGrid(
                            style = style,
                            gridState = gridState,
                            columnDuplicates = columnDuplicates,
                            modifier = Modifier.widthIn(max = maxGridWidth)
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = metrics.horizontalPadding, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OcrStatusBanner(ocrCount = viewModel.lastOcrDetectedCount)
                    CardNameField(cardName = cardName, onNameChange = { cardName = it })
                    EditableBingoGrid(
                        style = style,
                        gridState = gridState,
                        columnDuplicates = columnDuplicates,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ValidationWarningBanner(emptyCount, invalidCount, hasDuplicates)
                    Spacer(modifier = Modifier.height(4.dp))
                    SaveCardButton(onClick = { saveAndExit() })
                }
            }
        }
    }
}

@Composable
private fun OcrStatusBanner(ocrCount: Int?) {
    if (ocrCount == null) return
    Surface(
        color = if (ocrCount >= 22) Color(0xFF10B981).copy(alpha = 0.14f) else Color(0xFFF59E0B).copy(alpha = 0.14f),
        border = BorderStroke(
            1.dp,
            if (ocrCount >= 22) Color(0xFF10B981).copy(alpha = 0.5f) else Color(0xFFF59E0B).copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = if (ocrCount == 24) {
                stringResource(R.string.verify_ocr_all_ok)
            } else {
                stringResource(R.string.verify_ocr_partial, ocrCount)
            },
            color = Color(0xFFE2E8F0),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(10.dp)
        )
    }
}

@Composable
private fun CardNameField(
    cardName: String,
    onNameChange: (String) -> Unit
) {
    OutlinedTextField(
        value = cardName,
        onValueChange = onNameChange,
        label = { Text(stringResource(R.string.verify_card_name_label)) },
        placeholder = { Text(stringResource(R.string.verify_card_name_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color(0xFF8A2BE2),
            unfocusedBorderColor = Color(0xFF3B3459),
            focusedLabelColor = Color(0xFFA78BFA),
            unfocusedLabelColor = Color(0xFF94A3B8),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
        )
    )
}

@Composable
private fun EditableBingoGrid(
    style: BingoStyle,
    gridState: MutableList<MutableList<String>>,
    columnDuplicates: Array<MutableSet<Int>>,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val spacing = if (maxWidth < 310.dp) 4.dp else 6.dp
        val approxCell = ((maxWidth.value - 20f - spacing.value * 4f) / 5f).coerceAtLeast(36f)
        val inputFont = (approxCell * 0.36f).coerceIn(13f, 22f).sp
        val headerFont = (approxCell * 0.38f).coerceIn(15f, 22f).sp
        val rangeFont = if (maxWidth < 310.dp) 8.sp else 10.sp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1B172C), RoundedCornerShape(16.dp))
                .border(1.dp, Color(0xFF3B3459), RoundedCornerShape(16.dp))
                .padding(if (maxWidth < 310.dp) 7.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing)
            ) {
                BingoColumnHeaders.forEachIndexed { colIndex, char ->
                    val accent = BingoColumnColors[colIndex]
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(accent.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = char,
                            color = accent,
                            fontWeight = FontWeight.Black,
                            fontSize = headerFont
                        )
                        Text(
                            text = style.getColumnRangeString(colIndex),
                            color = Color(0xFFCBD5E1),
                            fontSize = rangeFont,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            for (rowIndex in 0..4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    for (colIndex in 0..4) {
                        val isCenter = rowIndex == 2 && colIndex == 2
                        val textValue = gridState[rowIndex][colIndex]
                        val parsedValue = textValue.toIntOrNull()
                        val colAccent = BingoColumnColors[colIndex]

                        val isDuplicate = !isCenter && parsedValue != null && parsedValue in columnDuplicates[colIndex]
                        val isOutOfRange = !isCenter && textValue.isNotEmpty() &&
                            (parsedValue == null || style.getColumnIndex(parsedValue) != colIndex)
                        val isError = isDuplicate || isOutOfRange

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .border(
                                    width = if (isError) 2.dp else 1.5.dp,
                                    color = when {
                                        isCenter -> Color(0xFFD4AF37)
                                        isError -> Color(0xFFFF6B6B)
                                        textValue.isNotEmpty() -> colAccent.copy(alpha = 0.75f)
                                        else -> Color(0xFF4A4560)
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .background(
                                    color = when {
                                        isCenter -> Color(0xFFD4AF37).copy(alpha = 0.2f)
                                        isError -> Color(0xFFFF6B6B).copy(alpha = 0.18f)
                                        textValue.isNotEmpty() -> Color(0xFF141122)
                                        else -> Color(0xFF251F3B)
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCenter) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFBBF24),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.free_space),
                                        color = Color(0xFFFDE68A),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 8.sp
                                    )
                                }
                            } else {
                                BasicTextField(
                                    value = textValue,
                                    onValueChange = { newValue ->
                                        if (newValue.length <= 2 && (newValue.isEmpty() || newValue.all { it.isDigit() })) {
                                            gridState[rowIndex][colIndex] = newValue
                                        }
                                    },
                                    textStyle = TextStyle(
                                        color = if (isError) Color(0xFFFF8A8A) else Color.White,
                                        fontSize = inputFont,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    cursorBrush = SolidColor(colAccent),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(2.dp),
                                    singleLine = true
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
private fun ValidationWarningBanner(
    emptyCount: Int,
    invalidCount: Int,
    hasDuplicates: Boolean
) {
    if (emptyCount == 0 && invalidCount == 0 && !hasDuplicates) return
    val emptyText = if (emptyCount > 0) stringResource(R.string.verify_warn_empty, emptyCount) else null
    val dupText = if (hasDuplicates) stringResource(R.string.verify_warn_duplicates) else null
    val rangeText = if (invalidCount > 0 && !hasDuplicates) stringResource(R.string.verify_warn_range) else null
    val warnings = listOfNotNull(emptyText, dupText, rangeText).joinToString(", ")

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFF6B6B).copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.verify_warn_prefix, warnings),
            color = Color(0xFFFF8A8A),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(10.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SaveCardButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF8A2BE2),
            contentColor = Color.White
        )
    ) {
        Icon(Icons.Default.Check, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.verify_save_card), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
