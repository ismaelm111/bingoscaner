package com.example.bingo.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.bingo.R
import com.example.bingo.billing.BillingFeedback
import com.example.bingo.model.BingoPrize
import com.example.bingo.model.BingoStyle
import com.example.bingo.viewmodel.BingoNotification
import com.example.bingo.viewmodel.LineKind
import com.example.bingo.viewmodel.NotificationType

@Composable
fun BingoStyle.localizedName(): String = when (this) {
    BingoStyle.STANDARD_75 -> stringResource(R.string.style_75_name)
    BingoStyle.CUSTOM_90 -> stringResource(R.string.style_90_name)
}

@Composable
fun BingoStyle.localizedDescription(): String = when (this) {
    BingoStyle.STANDARD_75 -> stringResource(R.string.style_75_desc)
    BingoStyle.CUSTOM_90 -> stringResource(R.string.style_90_desc)
}

@Composable
fun BingoPrize.localizedDisplayName(): String = when (this) {
    BingoPrize.FIVE_NUMBERS -> stringResource(R.string.prize_five_display)
    BingoPrize.QUINA -> stringResource(R.string.prize_quina_display)
    BingoPrize.DOUBLE_QUINA -> stringResource(R.string.prize_double_display)
    BingoPrize.FOUR_CORNERS -> stringResource(R.string.prize_corners_display)
    BingoPrize.FULL_CARD -> stringResource(R.string.prize_full_display)
}

@Composable
fun BingoPrize.localizedShortName(): String = when (this) {
    BingoPrize.FIVE_NUMBERS -> stringResource(R.string.prize_five_short)
    BingoPrize.QUINA -> stringResource(R.string.prize_quina_short)
    BingoPrize.DOUBLE_QUINA -> stringResource(R.string.prize_double_short)
    BingoPrize.FOUR_CORNERS -> stringResource(R.string.prize_corners_short)
    BingoPrize.FULL_CARD -> stringResource(R.string.prize_full_short)
}

@Composable
fun BingoPrize.localizedDescription(): String = when (this) {
    BingoPrize.FIVE_NUMBERS -> stringResource(R.string.prize_five_desc)
    BingoPrize.QUINA -> stringResource(R.string.prize_quina_desc)
    BingoPrize.DOUBLE_QUINA -> stringResource(R.string.prize_double_desc)
    BingoPrize.FOUR_CORNERS -> stringResource(R.string.prize_corners_desc)
    BingoPrize.FULL_CARD -> stringResource(R.string.prize_full_desc)
}

@Composable
fun BingoNotification.localizedTitle(): String = when (type) {
    NotificationType.FIVE_NUMBERS -> stringResource(R.string.notif_five_title)
    NotificationType.LINE -> when (lineKind) {
        LineKind.ROW -> stringResource(R.string.notif_row_title)
        LineKind.COLUMN -> stringResource(R.string.notif_col_title)
        LineKind.MAIN_DIAGONAL, LineKind.SECONDARY_DIAGONAL -> stringResource(R.string.notif_diag_title)
        null -> title
    }
    NotificationType.DOUBLE_LINE -> stringResource(R.string.notif_double_title)
    NotificationType.FOUR_CORNERS -> stringResource(R.string.notif_corners_title)
    NotificationType.FULL_CARD -> stringResource(R.string.notif_full_title)
}

@Composable
fun BingoNotification.localizedMessage(): String {
    val name = cardName.ifBlank { "" }
    return when (type) {
        NotificationType.FIVE_NUMBERS -> stringResource(R.string.notif_five_msg, name)
        NotificationType.LINE -> when (lineKind) {
            LineKind.ROW -> stringResource(R.string.notif_row_msg, lineIndex + 1, name)
            LineKind.COLUMN -> {
                val letter = BingoColumnHeaders.getOrElse(lineIndex) { "" }
                stringResource(R.string.notif_col_msg, letter, name)
            }
            LineKind.MAIN_DIAGONAL -> stringResource(R.string.notif_diag_main_msg, name)
            LineKind.SECONDARY_DIAGONAL -> stringResource(R.string.notif_diag_sec_msg, name)
            null -> message
        }
        NotificationType.DOUBLE_LINE -> stringResource(R.string.notif_double_msg, name, completedLinesCount)
        NotificationType.FOUR_CORNERS -> stringResource(R.string.notif_corners_msg, name)
        NotificationType.FULL_CARD -> stringResource(R.string.notif_full_msg, name)
    }
}

fun BillingFeedback.toStringRes(): Int = when (this) {
    BillingFeedback.PURCHASE_SUCCESS -> R.string.billing_success
    BillingFeedback.PURCHASE_PENDING -> R.string.billing_pending
    BillingFeedback.PURCHASE_RESTORED -> R.string.billing_restored
    BillingFeedback.NO_PURCHASES_FOUND -> R.string.billing_no_purchases
    BillingFeedback.STORE_UNAVAILABLE -> R.string.billing_unavailable
    BillingFeedback.PURCHASE_ERROR -> R.string.billing_error
}
