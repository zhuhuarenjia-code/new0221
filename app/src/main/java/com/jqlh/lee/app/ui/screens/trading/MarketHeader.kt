package com.jqlh.lee.app.ui.screens.trading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jqlh.lee.app.viewmodel.*
import java.util.Locale

@Composable
fun MarketHeader(
    state: MarketUiState,
    onShowPairSelector: () -> Unit,
    onShowTimeframeSelector: () -> Unit,
    selectedTimeframe: String
) {
    Column {
        // Pair and Interval Selection
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onShowPairSelector,
                modifier = Modifier.weight(1.5f),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f)),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = state.selectedPair, color = Color.White)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.Gray)
            }

            Button(
                onClick = onShowTimeframeSelector,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f)),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(text = selectedTimeframe, color = Color.White)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.Gray)
            }
        }

        // Price Section
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(text = state.selectedPair, color = Color.Gray, style = MaterialTheme.typography.labelMedium)
            if (!state.isSymbolSupported) {
                Text("--", color = Color.Gray, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            } else if (state.tickerState.price == 0.0) {
                Text("Loading...", color = Color.Gray, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            } else {
                Text(
                    text = String.format(Locale.US, "%.${state.tickerState.precision}f", state.tickerState.price),
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val change = state.dailyPriceChange
                    if (change != null) {
                        val color = if (change.percent >= 0) Color(0xFF30E87A) else Color(0xFFFF5252)
                        val sourceLabel = if (change.source == DailyChangeSource.DAILY_KLINE) "今日" else "24H"

                        Text(
                            text = String.format(
                                Locale.US,
                                "%+.2f%% [%s]",
                                change.percent, sourceLabel
                            ),
                            color = color,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (state.isMockSource && state.isSymbolSupported) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "模拟行情",
                            color = Color.Gray,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.1f), MaterialTheme.shapes.extraSmall)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
                if (state.isMockSource && state.isSymbolSupported) {
                    Text(
                        "非真实交易所价格",
                        color = Color.Gray.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
