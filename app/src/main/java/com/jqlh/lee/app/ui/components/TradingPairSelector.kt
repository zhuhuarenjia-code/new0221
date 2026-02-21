package com.jqlh.lee.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.util.Log
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jqlh.lee.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradingPairSelector(
    onPairSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    allSymbols: List<String> = emptyList(),
    selectedPair: String = "",
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState()

    // Phase 7.3-C: 搜索流程：FullSymbolList → filter(query) → render
    // 此时 allSymbols 已经是经过 ViewModel 过滤后的列表
    val filteredPairs = allSymbols

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1C1C1E)
    ) {
        Column(modifier = Modifier.fillMaxHeight(0.8f)) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.label_select_pair),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.Gray)
                }
            }

            // Search
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = { Text(stringResource(R.string.search_hint), color = Color.Gray) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF2C2C2E),
                    unfocusedContainerColor = Color(0xFF2C2C2E),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = MaterialTheme.shapes.large
            )

            // Hot Assets
            Text(
                text = stringResource(R.string.label_hot_assets),
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("BTC", "ETH", "SOL", "DOGE").forEach { asset ->
                    Surface(
                        onClick = { onPairSelected("$asset/USDT"); onDismiss() },
                        color = Color(0xFF2C2C2E),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(
                            text = asset,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // All Markets
            Text(
                text = stringResource(R.string.label_all_markets),
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(filteredPairs) { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPairSelected(pair); onDismiss() }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = pair, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(text = if (pair.startsWith("ETH")) "Ethereum" else "Crypto", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                        }
                        if (pair == selectedPair) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Divider(color = Color.White.copy(alpha = 0.05f))
                }
            }
        }
    }
}
