package com.jqlh.lee.app.ui.screens.trading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jqlh.lee.app.R
import com.jqlh.lee.app.domain.model.StrategyInstance
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.ui.components.TradingPairSelector
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrategySelector(
    onStrategySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    val strategies = listOf("EMA_CROSS_BTC", "RSI_OVERBOUGHT", "MACD_TREND", "GRID_TRADING")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1C1C1E)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = stringResource(R.string.label_select_strategy),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            strategies.forEach { strategy ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onStrategySelected(strategy); onDismiss() }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = strategy, color = Color.White, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.Gray)
                }
                Divider(color = Color.White.copy(alpha = 0.1f))
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun TimeframeSelector(onSelected: (String) -> Unit, onDismiss: () -> Unit, selected: String) {
    val timeframes = listOf("1m", "5m", "15m", "1h", "4h", "1d")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C1E),
        title = { Text("选择周期", color = Color.White) },
        text = {
            Column {
                timeframes.forEach { tf ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onSelected(tf); onDismiss() }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tf, color = if (tf == selected) MaterialTheme.colorScheme.primary else Color.White, modifier = Modifier.weight(1f))
                        if (tf == selected) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun RunStrategyConfirmationDialog(
    side: StrategySignal,
    pair: String,
    amount: String,
    mode: String,
    isReal: Boolean,
    isMock: Boolean = false,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    var confirmInput by remember { mutableStateOf("") }
    val effectiveIsReal = isReal && !isMock
    val isReady = !effectiveIsReal || confirmInput.equals("REAL", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Color(0xFF1C1C1E),
        title = {
            Text(
                if (effectiveIsReal) "⚠ 实盘启动确认" else if (isMock) "模拟策略启动 (MOCK)" else "模拟启动确认",
                color = if (effectiveIsReal) Color(0xFFFF5252) else Color.White
            )
        },
        text = {
            Column {
                Text("交易对: $pair", color = Color.Gray)
                Text("方向: ${if (side == StrategySignal.LONG) "做多" else "做空"}", color = Color.Gray)
                Text("投入: ${amount.ifEmpty { "0.00" }} USDT", color = Color.Gray)
                Text("模式: $mode", color = Color.Gray)

                if (isMock) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("注意：当前使用模拟行情，非真实价格。", color = Color(0xFFFFD600), style = MaterialTheme.typography.labelSmall)
                }

                if (effectiveIsReal) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("请输入 'REAL' 以确认风险并启动：", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = { confirmInput = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = isReady,
                colors = ButtonDefaults.buttonColors(containerColor = if (isReal) Color(0xFFFF5252) else MaterialTheme.colorScheme.primary)
            ) {
                Text("确认启动", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("取消", color = Color.Gray) }
        }
    )
}

@Composable
fun StopStrategyConfirmationDialog(
    instance: StrategyInstance,
    onConfirm: (UUID) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Color(0xFF1C1C1E),
        title = { Text("停止策略确认", color = Color.White) },
        text = { Text("确定要停止 ${instance.symbol} 的 ${instance.side} 策略吗？\n\n停止后将自动尝试平仓（如果适用）。", color = Color.Gray) },
        confirmButton = {
            Button(
                onClick = { onConfirm(instance.attemptId) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
            ) {
                Text("确定停止", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("取消", color = Color.Gray)
            }
        }
    )
}
