package com.example.bingo.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bingo.R
import com.example.bingo.ads.AdBannerView
import com.example.bingo.ads.AdMobManager
import com.example.bingo.ads.findActivity
import com.example.bingo.model.BingoPrize
import com.example.bingo.viewmodel.BingoNotification
import com.example.bingo.viewmodel.BingoViewModel
import com.example.bingo.viewmodel.NotificationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun GameScreen(
    viewModel: BingoViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val metrics = rememberResponsiveMetrics()

    var numberInput by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var showPrizesDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(pageCount = { viewModel.savedCards.size.coerceAtLeast(1) })

    fun submitNumber() {
        val num = numberInput.toIntOrNull()
        val maxNum = viewModel.bingoStyle.maxNumber
        when {
            num == null || num !in 1..maxNum -> {
                Toast.makeText(context, context.getString(R.string.game_invalid_number, maxNum), Toast.LENGTH_SHORT).show()
            }
            viewModel.calledNumbers.contains(num) -> {
                Toast.makeText(context, context.getString(R.string.game_already_called, num), Toast.LENGTH_SHORT).show()
                numberInput = ""
            }
            else -> {
                viewModel.enterCalledNumber(num)
                numberInput = ""
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.game_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = if (metrics.isCompactPhone) 16.sp else 18.sp
                        )
                        Text(
                            text = stringResource(R.string.game_balls_called, viewModel.calledNumbers.size, viewModel.bingoStyle.maxNumber),
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (viewModel.savedCards.size > 1) {
                        IconButton(onClick = { isGridView = !isGridView }) {
                            Icon(
                                imageVector = if (isGridView) Icons.Default.ViewCarousel else Icons.Default.GridView,
                                contentDescription = if (isGridView) stringResource(R.string.game_view_large) else stringResource(R.string.game_view_grid),
                                tint = Color(0xFF38BDF8)
                            )
                        }
                    }
                    IconButton(onClick = { showPrizesDialog = true }) {
                        Icon(
                            Icons.Default.EmojiEvents,
                            contentDescription = stringResource(R.string.game_prizes_icon),
                            tint = Color(0xFFFBBF24)
                        )
                    }
                    IconButton(onClick = { showResetConfirm = true }) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.game_reset_icon),
                            tint = Color(0xFFFF6B6B)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E1B2E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        bottomBar = {
            AdBannerView()
        },
        containerColor = Color(0xFF12101F)
    ) { paddingValues ->
        if (metrics.useTwoPaneLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = metrics.horizontalPadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val sidePanelWidth = when (metrics.widthClass) {
                    WindowWidthClass.EXPANDED -> 350.dp
                    WindowWidthClass.MEDIUM -> 290.dp
                    WindowWidthClass.COMPACT -> 260.dp
                }

                Column(
                    modifier = Modifier
                        .width(sidePanelWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NumberEntryPanel(
                        viewModel = viewModel,
                        numberInput = numberInput,
                        onInputChange = { numberInput = it },
                        onSubmit = { submitNumber() },
                        compact = true
                    )

                    PrizesSection(
                        viewModel = viewModel,
                        useFlowWrap = true
                    )

                    if (viewModel.calledNumbersHistory.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.game_called_side_header, viewModel.calledNumbersHistory.size),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                viewModel.calledNumbersHistory.forEachIndexed { idx, num ->
                                    CalledNumberBall(
                                        num = num,
                                        colIndex = viewModel.bingoStyle.getColumnIndex(num),
                                        isLatest = idx == 0,
                                        onClick = { viewModel.removeCalledNumber(num) }
                                    )
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TablesDisplayArea(
                        viewModel = viewModel,
                        isGridView = isGridView,
                        onExitGridToPage = { idx ->
                            isGridView = false
                            coroutineScope.launch { pagerState.scrollToPage(idx) }
                        },
                        pagerState = pagerState,
                        coroutineScope = coroutineScope,
                        gridColumns = if (metrics.widthClass == WindowWidthClass.EXPANDED) 3 else 2,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = metrics.horizontalPadding, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(metrics.verticalSpacing),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NumberEntryPanel(
                    viewModel = viewModel,
                    numberInput = numberInput,
                    onInputChange = { numberInput = it },
                    onSubmit = { submitNumber() },
                    compact = metrics.isCompactPhone
                )

                PrizesSection(
                    viewModel = viewModel,
                    useFlowWrap = false
                )

                if (viewModel.calledNumbersHistory.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.game_called_label),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                        }
                        itemsIndexed(viewModel.calledNumbersHistory) { idx, num ->
                            CalledNumberBall(
                                num = num,
                                colIndex = viewModel.bingoStyle.getColumnIndex(num),
                                isLatest = idx == 0,
                                onClick = { viewModel.removeCalledNumber(num) }
                            )
                        }
                    }
                }

                TablesDisplayArea(
                    viewModel = viewModel,
                    isGridView = isGridView,
                    onExitGridToPage = { idx ->
                        isGridView = false
                        coroutineScope.launch { pagerState.scrollToPage(idx) }
                    },
                    pagerState = pagerState,
                    coroutineScope = coroutineScope,
                    gridColumns = metrics.gameGridColumns,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        if (viewModel.activeNotifications.isNotEmpty()) {
            val notification = viewModel.activeNotifications.first()
            NotificationOverlay(
                notification = notification,
                onDismiss = { viewModel.dismissNotification(notification.id) },
                onMarkClaimed = { viewModel.dismissAndClaimPrize(notification) }
            )
        }

        if (showPrizesDialog) {
            PrizesManagerDialog(
                claimedPrizes = viewModel.claimedPrizes,
                onTogglePrize = { viewModel.togglePrizeClaimed(it) },
                onDismiss = { showPrizesDialog = false }
            )
        }

        if (showResetConfirm) {
            AlertDialog(
                onDismissRequest = { showResetConfirm = false },
                title = { Text(stringResource(R.string.game_reset_title), color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = stringResource(R.string.game_reset_message),
                        color = Color(0xFFCBD5E1)
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val hadActiveRound = viewModel.calledNumbers.size >= 5
                            showResetConfirm = false
                            if (hadActiveRound) {
                                AdMobManager.showInterstitialIfReady(context.findActivity()) {
                                    viewModel.resetGame()
                                }
                            } else {
                                viewModel.resetGame()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF6B6B))
                    ) {
                        Text(stringResource(R.string.game_reset_confirm), fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirm = false }) {
                        Text(stringResource(R.string.cancel), color = Color.LightGray)
                    }
                },
                containerColor = Color(0xFF1E1B2E)
            )
        }
    }
}

@Composable
private fun NumberEntryPanel(
    viewModel: BingoViewModel,
    numberInput: String,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    compact: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B2E)),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFF3B3459)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            val lastNum = viewModel.lastCalledNumber
            val lastCol = lastNum?.let { viewModel.bingoStyle.getColumnIndex(it) }
            val lastAccent = if (lastCol != null) BingoColumnColors[lastCol] else Color(0xFF475569)
            val ballSize = if (compact) 42.dp else 48.dp

            Box(
                modifier = Modifier
                    .size(ballSize)
                    .clip(CircleShape)
                    .background(lastAccent.copy(alpha = if (lastNum != null) 0.25f else 0.1f))
                    .border(2.dp, lastAccent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (lastNum != null && lastCol != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = BingoColumnHeaders[lastCol],
                            color = lastAccent,
                            fontSize = if (compact) 9.sp else 10.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 10.sp
                        )
                        Text(
                            text = lastNum.toString(),
                            color = Color.White,
                            fontSize = if (compact) 14.sp else 16.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 15.sp
                        )
                    }
                } else {
                    Text("—", color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                }
            }

            OutlinedTextField(
                value = numberInput,
                onValueChange = { newValue ->
                    if (newValue.length <= 2 && (newValue.isEmpty() || newValue.all { it.isDigit() })) {
                        onInputChange(newValue)
                    }
                },
                placeholder = {
                    Text(
                        text = if (compact) "1-${viewModel.bingoStyle.maxNumber}" else stringResource(R.string.game_input_placeholder, viewModel.bingoStyle.maxNumber),
                        fontSize = 13.sp
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF8A2BE2),
                    unfocusedBorderColor = Color(0xFF3B3459),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    unfocusedPlaceholderColor = Color(0xFF94A3B8),
                    focusedPlaceholderColor = Color(0xFF94A3B8)
                )
            )

            Button(
                onClick = onSubmit,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A2BE2)),
                contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.game_call_button), modifier = Modifier.size(18.dp))
                if (!compact) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.game_call_button), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrizesSection(
    viewModel: BingoViewModel,
    useFlowWrap: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.game_prizes_header),
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.game_prizes_active, BingoPrize.entries.size - viewModel.claimedPrizes.size),
                color = Color(0xFF34D399),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (useFlowWrap) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BingoPrize.entries.forEach { prize ->
                    PrizeStatusChip(
                        prize = prize,
                        isClaimed = viewModel.isPrizeClaimed(prize),
                        onClick = { viewModel.togglePrizeClaimed(prize) }
                    )
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(BingoPrize.entries) { prize ->
                    PrizeStatusChip(
                        prize = prize,
                        isClaimed = viewModel.isPrizeClaimed(prize),
                        onClick = { viewModel.togglePrizeClaimed(prize) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalledNumberBall(
    num: Int,
    colIndex: Int?,
    isLatest: Boolean,
    onClick: () -> Unit
) {
    val accent = if (colIndex != null) BingoColumnColors[colIndex] else Color(0xFF8A2BE2)
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (isLatest) Color(0xFFFACC15) else accent.copy(alpha = 0.2f))
            .border(
                width = if (isLatest) 2.dp else 1.dp,
                color = if (isLatest) Color.White else accent,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = num.toString(),
            color = if (isLatest) Color.Black else Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TablesDisplayArea(
    viewModel: BingoViewModel,
    isGridView: Boolean,
    onExitGridToPage: (Int) -> Unit,
    pagerState: PagerState,
    coroutineScope: CoroutineScope,
    gridColumns: Int,
    modifier: Modifier = Modifier
) {
    if (viewModel.savedCards.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.game_no_cards),
                color = Color.LightGray,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(viewModel.savedCards) { index, card ->
                    val progress = viewModel.getCardProgress(card)
                    BingoTableCard(
                        card = card,
                        progress = progress,
                        lastCalledNumber = viewModel.lastCalledNumber,
                        isFiveNumbersActive = !viewModel.isPrizeClaimed(BingoPrize.FIVE_NUMBERS),
                        compact = true,
                        onClick = { onExitGridToPage(index) }
                    )
                }
            }
        } else {
            if (viewModel.savedCards.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(viewModel.savedCards) { index, card ->
                        val progress = viewModel.getCardProgress(card)
                        val selected = pagerState.currentPage == index
                        val borderColor = when {
                            selected -> Color(0xFF8A2BE2)
                            progress.matchedLastCalled -> Color(0xFFFACC15)
                            progress.completedLinesCount > 0 -> Color(0xFF10B981)
                            else -> Color(0xFF332D4F)
                        }

                        Surface(
                            onClick = {
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            },
                            color = if (selected) Color(0xFF8A2BE2).copy(alpha = 0.28f) else Color(0xFF1B172C),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                if (selected || progress.matchedLastCalled) 1.5.dp else 1.dp,
                                borderColor
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (progress.matchedLastCalled) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFACC15))
                                    )
                                } else if (progress.completedLinesCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                    )
                                }
                                Text(
                                    text = card.name,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = "${progress.markedNumbersCount}/24",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val heightFittedWidth = ((maxHeight - 104.dp).coerceAtLeast(220.dp) * 0.90f)
                val idealCardWidth = minOf(maxWidth, heightFittedWidth, 520.dp).coerceAtLeast(240.dp)

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    if (pageIndex < viewModel.savedCards.size) {
                        val card = viewModel.savedCards[pageIndex]
                        val progress = viewModel.getCardProgress(card)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            BingoTableCard(
                                card = card,
                                progress = progress,
                                lastCalledNumber = viewModel.lastCalledNumber,
                                isFiveNumbersActive = !viewModel.isPrizeClaimed(BingoPrize.FIVE_NUMBERS),
                                compact = false,
                                modifier = Modifier
                                    .widthIn(max = idealCardWidth)
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrizeStatusChip(
    prize: BingoPrize,
    isClaimed: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (isClaimed) Color(0xFF252038) else Color(0xFF8A2BE2).copy(alpha = 0.22f)
    val borderColor = if (isClaimed) Color(0xFF475569) else Color(0xFFA78BFA)
    val textColor = if (isClaimed) Color(0xFF94A3B8) else Color.White
    val shortName = prize.localizedShortName()

    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isClaimed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isClaimed) Color(0xFF94A3B8) else Color(0xFF34D399),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isClaimed) stringResource(R.string.game_prize_won_chip, shortName) else shortName,
                color = textColor,
                fontSize = 11.sp,
                fontWeight = if (isClaimed) FontWeight.Normal else FontWeight.Bold,
                textDecoration = if (isClaimed) TextDecoration.LineThrough else TextDecoration.None
            )
        }
    }
}

@Composable
private fun PrizesManagerDialog(
    claimedPrizes: Set<BingoPrize>,
    onTogglePrize: (BingoPrize) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFFBBF24))
                Text(stringResource(R.string.game_prizes_dialog_title), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.game_prizes_dialog_desc),
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
                BingoPrize.entries.forEach { prize ->
                    val isClaimed = claimedPrizes.contains(prize)
                    Surface(
                        onClick = { onTogglePrize(prize) },
                        color = if (isClaimed) Color(0xFF252038) else Color(0xFF141122),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isClaimed) Color(0xFF64748B) else Color(0xFF8A2BE2).copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prize.localizedDisplayName(),
                                    color = if (isClaimed) Color(0xFF94A3B8) else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    textDecoration = if (isClaimed) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = prize.localizedDescription(),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = if (isClaimed) Color(0xFF475569) else Color(0xFF10B981).copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (isClaimed) stringResource(R.string.game_prize_status_won) else stringResource(R.string.game_prize_status_active),
                                    color = if (isClaimed) Color.White else Color(0xFF34D399),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A2BE2))
            ) {
                Text(stringResource(R.string.done), fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Color(0xFF1E1B2E),
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
fun NotificationOverlay(
    notification: BingoNotification,
    onDismiss: () -> Unit,
    onMarkClaimed: () -> Unit
) {
    val accentColor = when (notification.type) {
        NotificationType.FULL_CARD -> Color(0xFFFFD700)
        NotificationType.DOUBLE_LINE -> Color(0xFFF59E0B)
        NotificationType.LINE -> Color(0xFF10B981)
        NotificationType.FOUR_CORNERS -> Color(0xFFA78BFA)
        NotificationType.FIVE_NUMBERS -> Color(0xFF38BDF8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = when (notification.type) {
                    NotificationType.FIVE_NUMBERS -> Icons.Default.Looks5
                    NotificationType.LINE -> Icons.Default.FilterFrames
                    NotificationType.DOUBLE_LINE -> Icons.Default.AutoAwesome
                    NotificationType.FOUR_CORNERS -> Icons.Default.CropFree
                    NotificationType.FULL_CARD -> Icons.Default.EmojiEvents
                },
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(58.dp)
            )
        },
        title = {
            Text(
                text = notification.localizedTitle(),
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                textAlign = TextAlign.Center,
                color = Color.White
            )
        },
        text = {
            Text(
                text = notification.localizedMessage(),
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                color = Color(0xFFE2E8F0),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(stringResource(R.string.game_notif_ok), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                OutlinedButton(
                    onClick = onMarkClaimed,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.game_notif_mark_won, notification.prize.localizedShortName()),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        containerColor = Color(0xFF1E1B2E),
        shape = RoundedCornerShape(24.dp)
    )
}
