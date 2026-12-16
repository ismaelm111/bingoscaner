package com.example.bingo.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowWidthClass {
    COMPACT,  // Teléfonos en vertical (< 600dp)
    MEDIUM,   // Tablets pequeñas, plegables o teléfonos en horizontal (600dp - 839dp)
    EXPANDED  // Tablets grandes / horizontal amplio (>= 840dp)
}

@Immutable
data class ResponsiveMetrics(
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val widthClass: WindowWidthClass,
    val isLandscape: Boolean,
    val isCompactPhone: Boolean,
    val isShortScreen: Boolean,
    val horizontalPadding: Dp,
    val verticalSpacing: Dp,
    val homeGridColumns: Int,
    val gameGridColumns: Int,
    val useTwoPaneLayout: Boolean,
    val maxSingleColumnWidth: Dp
)

@Composable
fun rememberResponsiveMetrics(): ResponsiveMetrics {
    val config = LocalConfiguration.current
    val w = config.screenWidthDp
    val h = config.screenHeightDp

    val widthClass = when {
        w >= 840 -> WindowWidthClass.EXPANDED
        w >= 600 -> WindowWidthClass.MEDIUM
        else -> WindowWidthClass.COMPACT
    }
    val isLandscape = w > h
    val isCompactPhone = w < 360
    val isShortScreen = h < 660

    val horizontalPadding = when {
        widthClass == WindowWidthClass.EXPANDED -> 28.dp
        widthClass == WindowWidthClass.MEDIUM -> 20.dp
        isCompactPhone -> 10.dp
        else -> 14.dp
    }

    val verticalSpacing = when {
        isShortScreen -> 8.dp
        widthClass == WindowWidthClass.EXPANDED -> 14.dp
        else -> 10.dp
    }

    val homeGridColumns = when {
        w >= 960 -> 3
        w >= 600 -> 2
        else -> 1
    }

    val gameGridColumns = when {
        w >= 1100 -> 4
        w >= 760 -> 3
        else -> 2
    }

    val useTwoPaneLayout = widthClass != WindowWidthClass.COMPACT || (isLandscape && w >= 560)

    val maxSingleColumnWidth = when (widthClass) {
        WindowWidthClass.EXPANDED -> 1120.dp
        WindowWidthClass.MEDIUM -> 820.dp
        WindowWidthClass.COMPACT -> Dp.Unspecified
    }

    return ResponsiveMetrics(
        screenWidthDp = w,
        screenHeightDp = h,
        widthClass = widthClass,
        isLandscape = isLandscape,
        isCompactPhone = isCompactPhone,
        isShortScreen = isShortScreen,
        horizontalPadding = horizontalPadding,
        verticalSpacing = verticalSpacing,
        homeGridColumns = homeGridColumns,
        gameGridColumns = gameGridColumns,
        useTwoPaneLayout = useTwoPaneLayout,
        maxSingleColumnWidth = maxSingleColumnWidth
    )
}
