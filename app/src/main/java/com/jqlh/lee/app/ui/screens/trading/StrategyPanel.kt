package com.jqlh.lee.app.ui.screens.trading

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jqlh.lee.app.R
import com.jqlh.lee.app.domain.executor.ApiVerificationState
import com.jqlh.lee.app.domain.executor.TradeExecutionMode
import com.jqlh.lee.app.domain.model.StrategyInstance
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.ui.UiTranslationHelper
import com.jqlh.lee.app.viewmodel.ExecutionUiState
import java.util.*
import kotlin.math.roundToInt

@Composable
fun StrategyPanel(
    state: StrategyUiState,
    apiState: ApiVerificationState,
    isSymbolSupported: Boolean,
    isContextReady: Boolean,
    isRealMode: Boolean,
    onStrategySelectorClick: () -> Unit,
    onAmountChange: (String) -> Unit,
    onToggleSpotMode: (Boolean) -> Unit,
    onLeverageChange: (Int) -> Unit,
    onRunStrategy: (StrategySignal) -> Unit,
    onStopStrategy: (UUID) -> Unit,
    onIntent: (com.jqlh.lee.app.viewmodel.TradingIntent) -> Unit = {}
) {
    Column {
        // Strategy Selection
        Button(
            onClick = onStrategySelectorClick,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp)
                .fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f)),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Default.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = state.selectedStrategyName, color = Color.White)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.Gray)
        }

        // Amount and Balance
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.label_available_balance), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                    if (apiState != ApiVerificationState.VERIFIED) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("(API 未验证)", color = Color(0xFFFF5252), style = MaterialTheme.typography.labelSmall, fontSize = 8.sp)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = if (apiState == ApiVerificationState.VERIFIED) state.availableBalance else "0.00",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    suffix = { Text("USDT", color = Color.Gray) },
                    readOnly = true,
                    enabled = false,
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledContainerColor = Color.White.copy(alpha = 0.05f),
                        disabledBorderColor = Color.Transparent
                    )
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.label_trade_amount), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = state.tradeAmount,
                    onValueChange = onAmountChange,
                    modifier = Modifier.fillMaxWidth(),
                    suffix = { Text("USDT", color = Color.Gray) },
                    placeholder = { Text("e.g. 100", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White.copy(alpha = 0.1f),
                        unfocusedBorderColor = Color.Transparent
                    )
                )
            }
        }

        // Mode Toggler
        TabRow(
            selectedTabIndex = if (state.isSpotMode) 0 else 1,
            containerColor = Color.White.copy(alpha = 0.05f),
            modifier = Modifier.padding(horizontal = 16.dp).height(48.dp),
            indicator = {},
            divider = {}
        ) {
            Tab(
                selected = state.isSpotMode,
                onClick = { onToggleSpotMode(true) },
                modifier = Modifier.background(if (state.isSpotMode) MaterialTheme.colorScheme.primary else Color.Transparent)
            ) {
                Text(stringResource(R.string.label_trading_mode_spot), color = if (state.isSpotMode) Color(0xFF112117) else Color.Gray, fontWeight = FontWeight.Bold)
            }
            Tab(
                selected = !state.isSpotMode,
                onClick = { onToggleSpotMode(false) },
                modifier = Modifier.background(if (!state.isSpotMode) MaterialTheme.colorScheme.primary else Color.Transparent)
            ) {
                Text(stringResource(R.string.label_trading_mode_futures), color = if (!state.isSpotMode) Color(0xFF112117) else Color.Gray, fontWeight = FontWeight.Bold)
            }
        }

        // Leverage Slider
        Column(
            modifier = Modifier
                .padding(16.dp)
                .then(if (state.isSpotMode || !isSymbolSupported) Modifier.alpha(0.3f) else Modifier)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.label_leverage), color = Color.Gray, modifier = Modifier.weight(1f))
                Text(text = "${state.leverage}x", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = state.leverage.toFloat(),
                onValueChange = { onLeverageChange(it.roundToInt()) },
                valueRange = 1f..state.maxLeverage.toFloat(),
                steps = if (state.maxLeverage > 1) state.maxLeverage - 1 else 0,
                enabled = !state.isSpotMode && isSymbolSupported,
                colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
            )
        }

        // Battery Optimization Warning
        if (!state.isIgnoringBatteryOptimizations) {
            BatteryOptimizationWarning {
                onIntent(com.jqlh.lee.app.viewmodel.TradingIntent.RequestIgnoreBatteryOptimizations)
            }
        }

        // Execution Status
        ExecutionStatusView(state.executionUiState)

        // Unsupported Symbol Warning
        if (!isSymbolSupported) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF321414))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF5252))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("暂不支持该交易对（无行情源）", color = Color(0xFFFF5252), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Action Buttons
        ActionButtons(
            isContextReady = isContextReady,
            isSymbolSupported = isSymbolSupported,
            isRealMode = isRealMode,
            onRunStrategy = onRunStrategy
        )

        // Multi-Strategy Running Instances Area (R1, R6: Execution Reality Mirror)
        if (state.activeStrategies.isNotEmpty()) {
            Text("正在运行的策略 (Reality Mirror)", color = Color.Gray, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp, start = 16.dp))
            state.activeStrategies.forEach { instance ->
                // Stop button rules (R3) are enforced by only allowing EXECUTED strategies in this list
                ActiveStrategyCard(instance, onStopStrategy)
            }
        }

        // Statistics Grid
        StatisticsGrid(state.statistics)
    }
}

@Composable
private fun BatteryOptimizationWarning(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF322814))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.BatteryAlert, contentDescription = null, tint = Color(0xFFF9A825))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text("电池优化已开启", color = Color(0xFFF9A825), style = MaterialTheme.typography.titleSmall)
                Text("为保证后台运行，请将本应用加入白名单（点击设置）", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ExecutionStatusView(state: ExecutionUiState) {
    val context = LocalContext.current
    when (state) {
        is ExecutionUiState.Executing -> {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f))) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.executing), style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
        is ExecutionUiState.Denied -> {
            Card(modifier = Modifier.fillMaxWidth().padding(16.dp), colors = CardDefaults.cardColors(containerColor = Color.Red.copy(alpha = 0.2f))) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "系统拦截: ${UiTranslationHelper.translateReasonTitle(context, state.reason)}", style = MaterialTheme.typography.titleSmall, color = Color(0xFFFF5252), modifier = Modifier.weight(1f))
                    }
                    Text(UiTranslationHelper.translateReasonDescription(context, state.reason), style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
        else -> {}
    }
}

@Composable
private fun ActionButtons(
    isContextReady: Boolean,
    isSymbolSupported: Boolean,
    isRealMode: Boolean,
    onRunStrategy: (StrategySignal) -> Unit
) {
    Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Button(
            onClick = { onRunStrategy(StrategySignal.LONG) },
            enabled = isContextReady && isSymbolSupported,
            modifier = Modifier.weight(1f).height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (isRealMode) MaterialTheme.colorScheme.primary else Color.Gray),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(text = stringResource(R.string.btn_open_long), color = if (isRealMode) Color(0xFF112117) else Color.White, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = { onRunStrategy(StrategySignal.SHORT) },
            enabled = isContextReady && isSymbolSupported,
            modifier = Modifier.weight(1f).height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (isRealMode) Color(0xFFFF5252) else Color.Gray.copy(alpha = 0.5f)),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(text = stringResource(R.string.btn_open_short), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActiveStrategyCard(instance: StrategyInstance, onStopStrategy: (UUID) -> Unit) {
    val infiniteTransition = rememberInfiniteTransition()
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        )
    )

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).alpha(dotAlpha).background(MaterialTheme.colorScheme.primary, CircleShape))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("${instance.symbol} · ${instance.side}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                val modeStr = if (instance.mode == TradeExecutionMode.REAL) "实盘" else "模拟"
                Text("$modeStr · ${instance.size} USDT · ${instance.leverage}x", color = Color.Gray, fontSize = 11.sp)
            }
            IconButton(onClick = { onStopStrategy(instance.attemptId) }) {
                Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color(0xFFFF5252))
            }
        }
    }
}

@Composable
private fun StatisticsGrid(statistics: com.jqlh.lee.app.domain.executor.StatisticsSnapshot) {
    val hasData = statistics.totalTrades > 0
    val locale = java.util.Locale.US

    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("统计分析 (Facts)", color = Color.Gray, style = MaterialTheme.typography.labelSmall)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                StatisticCard(stringResource(R.string.stat_total_trades), statistics.totalTrades.toString())
            }
            Box(modifier = Modifier.weight(1f)) {
                val winRateStr = if (hasData) String.format(locale, "%.1f%%", statistics.winRate * 100) else "--"
                StatisticCard(stringResource(R.string.stat_win_rate), winRateStr)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                val pnlStr = if (hasData) String.format(locale, "%+.2f USDT", statistics.totalPnL) else "--"
                val pnlColor = if (statistics.totalPnL >= 0) Color(0xFF30E87A) else Color(0xFFFF5252)
                StatisticCard(stringResource(R.string.stat_pnl), pnlStr, pnlColor)
            }
            Box(modifier = Modifier.weight(1f)) {
                val ddStr = if (hasData) String.format(locale, "%.1f%%", statistics.maxDrawdown * 100) else "--"
                StatisticCard(stringResource(R.string.stat_drawdown), ddStr, Color(0xFFFF5252))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                val pfStr = when {
                    !hasData -> "--"
                    statistics.profitFactor == null -> "--"
                    statistics.profitFactor.isInfinite() -> "∞"
                    else -> String.format(locale, "%.2f", statistics.profitFactor)
                }
                StatisticCard("盈亏比 (PF)", pfStr)
            }
            Box(modifier = Modifier.weight(1f)) {
                val apvStr = when {
                    !hasData || statistics.annualizedReturn == null -> "--"
                    else -> String.format(locale, "%.1f%%", statistics.annualizedReturn * 100)
                }
                StatisticCard("年化收益 (Fact)", apvStr, MaterialTheme.colorScheme.primary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                val winStreak = if (hasData) statistics.maxConsecutiveWins.toString() else "--"
                StatisticCard("最大连胜", winStreak)
            }
            Box(modifier = Modifier.weight(1f)) {
                val lossStreak = if (hasData) statistics.maxConsecutiveLosses.toString() else "--"
                StatisticCard("最大连亏", lossStreak)
            }
        }
    }
}

@Composable
private fun StatisticCard(label: String, value: String, valueColor: Color = Color.White) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.05f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, color = Color.Gray, style = MaterialTheme.typography.labelSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, color = valueColor, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
