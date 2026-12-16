package com.example.bingo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.bingo.billing.BillingManager
import com.example.bingo.data.SharedPreferencesBingoStorage
import com.example.bingo.model.Screen
import com.example.bingo.ui.CameraScreen
import com.example.bingo.ui.GameScreen
import com.example.bingo.ui.HomeScreen
import com.example.bingo.ui.VerifyScreen
import com.example.bingo.viewmodel.BingoViewModel

@Composable
fun MainNavigation() {
    val context = LocalContext.current
    val factory = remember(context) {
        BingoViewModel.Factory(SharedPreferencesBingoStorage(context))
    }
    val viewModel: BingoViewModel = viewModel(factory = factory)
    val billingAdFree by BillingManager.isAdFree.collectAsState()

    LaunchedEffect(billingAdFree) {
        viewModel.updateAdFreeStatus(billingAdFree)
    }

    when (viewModel.currentScreen) {
        is Screen.Home -> {
            HomeScreen(viewModel = viewModel)
        }
        is Screen.Camera -> {
            CameraScreen(
                viewModel = viewModel,
                onBack = { viewModel.navigateTo(Screen.Home) }
            )
        }
        is Screen.Verify -> {
            VerifyScreen(
                viewModel = viewModel,
                onBack = { viewModel.navigateTo(Screen.Home) }
            )
        }
        is Screen.Game -> {
            GameScreen(
                viewModel = viewModel,
                onBack = { viewModel.navigateTo(Screen.Home) }
            )
        }
    }
}
