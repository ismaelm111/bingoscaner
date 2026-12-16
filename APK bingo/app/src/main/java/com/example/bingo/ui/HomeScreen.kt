package com.example.bingo.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bingo.R
import com.example.bingo.ads.AdBannerView
import com.example.bingo.ads.AdMobManager
import com.example.bingo.ads.findActivity
import com.example.bingo.billing.BillingManager
import com.example.bingo.model.BingoCard
import com.example.bingo.model.BingoStyle
import com.example.bingo.model.Screen
import com.example.bingo.viewmodel.BingoViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: BingoViewModel
) {
    val context = LocalContext.current
    val metrics = rememberResponsiveMetrics()
    var showStyleDialog by remember { mutableStateOf(false) }
    var showRemoveAdsDialog by remember { mutableStateOf(false) }

    val isAdFree by BillingManager.isAdFree.collectAsState()
    val formattedPrice by BillingManager.formattedPrice.collectAsState()
    val billingFeedback by BillingManager.feedback.collectAsState()

    LaunchedEffect(billingFeedback) {
        val fb = billingFeedback ?: return@LaunchedEffect
        Toast.makeText(context, context.getString(fb.toStringRes()), Toast.LENGTH_LONG).show()
        BillingManager.clearFeedback()
        if (BillingManager.isAdFree.value) {
            showRemoveAdsDialog = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground_art),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFF3B3459), RoundedCornerShape(10.dp))
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = if (metrics.isCompactPhone) 16.sp else 18.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isAdFree) {
                                    Surface(
                                        color = Color(0xFFFBBF24),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.pro_badge),
                                            color = Color.Black,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = viewModel.bingoStyle.localizedName(),
                                color = Color(0xFFD4AF37),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (!isAdFree) {
                        TextButton(
                            onClick = { showRemoveAdsDialog = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF34D399)),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                            if (!metrics.isCompactPhone) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.remove_ads_button),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { showStyleDialog = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFD4AF37)),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.mode), modifier = Modifier.size(18.dp))
                        if (!metrics.isCompactPhone) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(stringResource(R.string.mode), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E1B2E)
                )
            )
        },
        bottomBar = {
            AdBannerView()
        },
        containerColor = Color(0xFF12101F)
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            if (viewModel.savedCards.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = metrics.horizontalPadding, vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.PhotoCamera,
                            contentDescription = null,
                            tint = Color(0xFF8A2BE2).copy(alpha = 0.5f),
                            modifier = Modifier.size(if (metrics.isShortScreen) 64.dp else 88.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.home_empty_title),
                            color = Color.White,
                            fontSize = if (metrics.isCompactPhone) 18.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.home_empty_desc),
                            color = Color(0xFFCBD5E1),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Spacer(modifier = Modifier.height(26.dp))
                        AddButtonsBlock(viewModel = viewModel, isCompact = metrics.isCompactPhone)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 1140.dp)
                        .fillMaxSize()
                        .padding(horizontal = metrics.horizontalPadding, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_your_cards, viewModel.savedCards.size),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { viewModel.startNewCardCreation() },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFA78BFA))
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.manual), fontWeight = FontWeight.Bold)
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(metrics.homeGridColumns),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(viewModel.savedCards, key = { it.id }) { card ->
                            CardItem(
                                card = card,
                                onEdit = { viewModel.startCardEditing(card) },
                                onDelete = { viewModel.deleteCard(card.id) }
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Spacer(modifier = Modifier.height(84.dp))
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xFF12101F).copy(alpha = 0.98f))
                            )
                        )
                        .padding(horizontal = metrics.horizontalPadding, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { viewModel.startCameraScanForNewCard() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B2466)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.home_scan),
                                fontSize = if (metrics.isCompactPhone) 13.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        val hasActiveGame = viewModel.calledNumbers.isNotEmpty()
                        Button(
                            onClick = {
                                if (!hasActiveGame) {
                                    AdMobManager.showInterstitialIfReady(context.findActivity()) {
                                        viewModel.navigateTo(Screen.Game)
                                    }
                                } else {
                                    viewModel.navigateTo(Screen.Game)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A2BE2)),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (hasActiveGame) {
                                    stringResource(R.string.home_continue_game, viewModel.calledNumbers.size)
                                } else {
                                    stringResource(R.string.home_play_bingo)
                                },
                                fontSize = if (metrics.isCompactPhone) 14.sp else 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStyleDialog) {
        AlertDialog(
            onDismissRequest = { showStyleDialog = false },
            title = { Text(stringResource(R.string.home_config_title), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.home_config_desc),
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )

                    ListItem(
                        headlineContent = { Text(BingoStyle.STANDARD_75.localizedName(), fontWeight = FontWeight.SemiBold, color = Color.White) },
                        supportingContent = { Text(BingoStyle.STANDARD_75.localizedDescription(), color = Color(0xFF94A3B8)) },
                        trailingContent = {
                            if (viewModel.bingoStyle == BingoStyle.STANDARD_75) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF34D399))
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color(0xFF141122)),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (viewModel.bingoStyle == BingoStyle.STANDARD_75) Color(0xFF8A2BE2) else Color(0xFF2D2745),
                                RoundedCornerShape(12.dp)
                            )
                            .combinedClickable(onClick = {
                                viewModel.changeBingoStyle(BingoStyle.STANDARD_75)
                                showStyleDialog = false
                            })
                    )

                    ListItem(
                        headlineContent = { Text(BingoStyle.CUSTOM_90.localizedName(), fontWeight = FontWeight.SemiBold, color = Color.White) },
                        supportingContent = { Text(BingoStyle.CUSTOM_90.localizedDescription(), color = Color(0xFF94A3B8)) },
                        trailingContent = {
                            if (viewModel.bingoStyle == BingoStyle.CUSTOM_90) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF34D399))
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color(0xFF141122)),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (viewModel.bingoStyle == BingoStyle.CUSTOM_90) Color(0xFF8A2BE2) else Color(0xFF2D2745),
                                RoundedCornerShape(12.dp)
                            )
                            .combinedClickable(onClick = {
                                viewModel.changeBingoStyle(BingoStyle.CUSTOM_90)
                                showStyleDialog = false
                            })
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showStyleDialog = false }) {
                    Text(stringResource(R.string.close), color = Color(0xFFA78BFA))
                }
            },
            containerColor = Color(0xFF1E1B2E)
        )
    }

    if (showRemoveAdsDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveAdsDialog = false },
            icon = {
                Icon(
                    Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(48.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.remove_ads_title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.remove_ads_desc),
                    color = Color(0xFFCBD5E1),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            BillingManager.launchRemoveAdsPurchase(context.findActivity())
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFBBF24),
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (formattedPrice != null) {
                                stringResource(R.string.remove_ads_buy, formattedPrice!!)
                            } else {
                                stringResource(R.string.remove_ads_buy_no_price)
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }

                    OutlinedButton(
                        onClick = { BillingManager.restorePurchases() },
                        border = BorderStroke(1.dp, Color(0xFF6D28D9)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.remove_ads_restore),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    TextButton(
                        onClick = { showRemoveAdsDialog = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.cancel), color = Color(0xFF94A3B8))
                    }
                }
            },
            containerColor = Color(0xFF1E1B2E),
            shape = RoundedCornerShape(22.dp)
        )
    }
}

@Composable
fun AddButtonsBlock(
    viewModel: BingoViewModel,
    isCompact: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = { viewModel.startCameraScanForNewCard() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A2BE2)),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isCompact) stringResource(R.string.home_scan) else stringResource(R.string.home_scan_ocr),
                fontSize = if (isCompact) 13.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        OutlinedButton(
            onClick = { viewModel.startNewCardCreation() },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.5.dp, Color(0xFF6D28D9)),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.manual),
                fontSize = if (isCompact) 13.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CardItem(
    card: BingoCard,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val numberCount = remember(card.grid) {
        var count = 0
        for (r in 0..4) {
            for (c in 0..4) {
                if (r == 2 && c == 2) continue
                if (card.grid[r][c].number > 0) count++
            }
        }
        count
    }
    val isComplete = numberCount == 24

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B2E)),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isComplete) Color(0xFF3B3459) else Color(0xFFF59E0B).copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_card_numbers, numberCount),
                            color = if (isComplete) Color(0xFF34D399) else Color(0xFFFBBF24),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!isComplete) {
                            Text(
                                text = stringResource(R.string.home_card_missing, 24 - numberCount),
                                color = Color(0xFFFF6B6B),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit), tint = Color(0xFFA78BFA))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = Color(0xFFFF6B6B))
                    }
                }
            }

            ReadableMiniBingoGrid(grid = card.grid)
        }
    }
}
