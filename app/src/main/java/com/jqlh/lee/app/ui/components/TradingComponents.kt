package com.jqlh.lee.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jqlh.lee.app.R

@Composable
fun StatisticCard(label: String, value: String, valueColor: Color = Color.White) {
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

@Composable
fun TradingJournalHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(stringResource(R.string.log_header_time), modifier = Modifier.weight(1.5f), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
        Text(stringResource(R.string.log_header_side), modifier = Modifier.weight(1f), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
        Text(stringResource(R.string.log_header_price), modifier = Modifier.weight(2f), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
        Text(stringResource(R.string.log_header_pnl), modifier = Modifier.weight(1.5f), color = Color.Gray, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Right)
    }
}

@Composable
fun TradingJournalItem(
    time: String,
    side: String,
    isLong: Boolean,
    openPrice: String,
    closePrice: String,
    pnl: String,
    isProfit: Boolean,
    status: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1.5f)) {
                Text(text = time, color = Color.Gray, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                Text(text = side, color = if (isLong) Color(0xFF4CAF50) else Color(0xFFF44336), fontWeight = FontWeight.Bold)
            }
            Column(modifier = Modifier.weight(2f)) {
                Text(text = "Open: $openPrice", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                Text(text = "Close: $closePrice", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
            Column(modifier = Modifier.weight(1.5f), horizontalAlignment = Alignment.End) {
                Text(text = pnl, color = if (isProfit) Color(0xFF4CAF50) else Color(0xFFF44336), fontWeight = FontWeight.Bold)
                Text(text = status, color = Color.Gray, style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Divider(color = Color.White.copy(alpha = 0.05f))
    }
}
