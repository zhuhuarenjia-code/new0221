package com.jqlh.lee.app.ui.screens.trading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jqlh.lee.app.ui.components.RealtimeKlineChart
import com.jqlh.lee.app.viewmodel.*
import com.jqlh.lee.app.domain.model.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun KlinePanel(
    state: KlineUiState,
    pricePrecision: Int,
    onCandleSelect: (Long?) -> Unit,
    onPan: (Float) -> Unit = {},
    onZoom: (Float) -> Unit = {},
    onCanvasSizeChanged: (Float, Float) -> Unit = { _, _ -> }
) {
    Column {
        // Candle Metrics Section
        val currentCandle = if (state.klineState is KlineState.Data) {
            (state.klineState as KlineState.Data).candles.lastOrNull()
        } else null

        val displayInfo = state.selectedCandleInfo ?: currentCandle?.let { c ->
            SelectedCandleInfo(
                openTime = c.openTime,
                open = c.open,
                high = c.high,
                low = c.low,
                close = c.close,
                delta = c.close - c.open,
                percent = (c.close - c.open) / c.open * 100.0,
                amplitude = (c.high - c.low) / c.open * 100.0
            )
        }

        displayInfo?.let { info ->
            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                val isBullish = info.close >= info.open
                val metricsColor = if (isBullish) Color(0xFF30E87A) else Color(0xFFFF5252)
                val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.US)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                ) {
                    Text(
                        text = if (state.selectedCandleInfo != null) "Selected" else "Current",
                        color = Color.Gray,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "[${sdf.format(Date(info.openTime))}]",
                        color = Color.Gray.copy(alpha = 0.7f),
                        fontSize = 10.sp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = String.format(Locale.US, "%+.${pricePrecision}f (%+.2f%%)", info.delta, info.percent),
                        color = metricsColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.05f), MaterialTheme.shapes.extraSmall)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("O: ${String.format(Locale.US, "%.${pricePrecision}f", info.open)}", color = Color.Gray, fontSize = 10.sp)
                        Text("H: ${String.format(Locale.US, "%.${pricePrecision}f", info.high)}", color = Color.Gray, fontSize = 10.sp)
                    }
                    Column {
                        Text("L: ${String.format(Locale.US, "%.${pricePrecision}f", info.low)}", color = Color.Gray, fontSize = 10.sp)
                        Text("C: ${String.format(Locale.US, "%.${pricePrecision}f", info.close)}", color = Color.Gray, fontSize = 10.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = String.format(Locale.US, "Amp: %.2f%%", info.amplitude),
                            color = Color.Gray,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // Real-time K-Line Module
        RealtimeKlineChart(
            state = state.klineState,
            snapshot = state.snapshot,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            selectedOpenTime = state.selectedCandleOpenTime,
            onCandleSelect = onCandleSelect,
            onPan = onPan,
            onZoom = onZoom,
            onCanvasSizeChanged = onCanvasSizeChanged
        )
    }
}
