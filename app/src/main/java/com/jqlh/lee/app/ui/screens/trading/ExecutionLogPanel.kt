package com.jqlh.lee.app.ui.screens.trading

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jqlh.lee.app.R
import com.jqlh.lee.app.domain.executor.ExecutionRecord
import com.jqlh.lee.app.domain.executor.ExecutionStatus
import com.jqlh.lee.app.ui.components.*
import com.jqlh.lee.app.ui.UiTranslationHelper
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ExecutionLogPanel(
    executions: kotlinx.collections.immutable.ImmutableList<ExecutionRecord>
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 32.dp)
    ) {
        Text(
            text = stringResource(R.string.log_title),
            modifier = Modifier.padding(16.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        TradingJournalHeader()

        // 🔒 固定高度日志窗口（约 6 条）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)   // 6 条左右的显示高度
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                items(executions.reversed()) { record ->
                    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                    val timeStr = sdf.format(Date(record.createdAt))
                    val isLong = record.signalType == "LONG"

                    TradingJournalItem(
                        time = timeStr,
                        side = if (isLong) "LONG" else "SHORT",
                        isLong = isLong,
                        openPrice = record.executionPrice?.toString() ?: "-",
                        closePrice = "-",
                        pnl = if (record.status == ExecutionStatus.EXECUTED) "+0.00" else "-",
                        isProfit = true,
                        status = UiTranslationHelper.translateOutcome(
                            context,
                            record.status.toOutcome()
                        ) + " (ID: ${record.attemptId.toString().take(4)})"
                    )
                }
            }
        }
    }
}
