package com.jqlh.lee.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jqlh.lee.app.domain.executor.TradeExecutionMode
import com.jqlh.lee.app.domain.model.StrategyInstance
import com.jqlh.lee.app.domain.model.StrategySignal
import com.jqlh.lee.app.ui.components.TradingPairSelector
import com.jqlh.lee.app.ui.screens.trading.*
import com.jqlh.lee.app.viewmodel.StrategyViewModel
import com.jqlh.lee.app.viewmodel.TradingIntent

/**
 * Optimized Trading Screen (Phase 7.4-UI-Refactor).
 * Follows ART compilation limits by delegating all logic and UI parts to modules.
 */
@Composable
fun TradingScreen(
    viewModel: StrategyViewModel,
    isRealMode: Boolean
) {
    // Unified State Collection
    val uiState by viewModel.uiState.collectAsState()

    // Local UI interactions state
    var showPairSelector by remember { mutableStateOf(false) }
    var showStrategySelector by remember { mutableStateOf(false) }
    var showTimeframeSelector by remember { mutableStateOf(false) }
    var showRunConfirmation by remember { mutableStateOf<StrategySignal?>(null) }
    var showStopConfirmation by remember { mutableStateOf<StrategyInstance?>(null) }
    val scrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF112117))) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            // Module 1: Market Header
            MarketHeader(
                state = uiState.market,
                onShowPairSelector = { showPairSelector = true },
                onShowTimeframeSelector = { showTimeframeSelector = true },
                selectedTimeframe = uiState.kline.selectedTimeframe
            )

            // Module 2: Kline Panel
            KlinePanel(
                state = uiState.kline,
                pricePrecision = uiState.market.tickerState.precision,
                onCandleSelect = { viewModel.onCandleSelected(it) },
                onPan = { viewModel.onPan(it) },
                onZoom = { viewModel.onZoom(it) },
                onCanvasSizeChanged = { w, h -> viewModel.onCanvasSizeChanged(w, h) }
            )

            // Module 3: Strategy Controls
            StrategyPanel(
                state = uiState.strategy,
                apiState = uiState.apiState,
                isSymbolSupported = uiState.market.isSymbolSupported,
                isContextReady = uiState.isContextReady,
                isRealMode = isRealMode,
                onStrategySelectorClick = { showStrategySelector = true },
                onAmountChange = { viewModel.onIntent(TradingIntent.UpdateAmount(it)) },
                onToggleSpotMode = { viewModel.onIntent(TradingIntent.ToggleSpotMode(it)) },
                onLeverageChange = { viewModel.onIntent(TradingIntent.UpdateLeverage(it)) },
                onRunStrategy = { showRunConfirmation = it },
                onStopStrategy = { attemptId ->
                   val instance = uiState.strategy.activeStrategies.find { it.attemptId == attemptId }
                   instance?.let { showStopConfirmation = it }
                },
                onIntent = { viewModel.onIntent(it) }
            )

            // Module 4: Execution Logs
            ExecutionLogPanel(
                executions = uiState.executions
            )
        }

        // Overlays & Dialogs
        TradingOverlays(
            uiState = uiState,
            viewModel = viewModel,
            showPairSelector = showPairSelector,
            showStrategySelector = showStrategySelector,
            showTimeframeSelector = showTimeframeSelector,
            showRunConfirmation = showRunConfirmation,
            showStopConfirmation = showStopConfirmation,
            onDismissPair = { showPairSelector = false },
            onDismissStrategy = { showStrategySelector = false },
            onDismissTimeframe = { showTimeframeSelector = false },
            onDismissRun = { showRunConfirmation = null },
            onDismissStop = { showStopConfirmation = null }
        )

        // Loading Overlay
        if (!uiState.isContextReady) {
            LoadingOverlay()
        }
    }
}

@Composable
private fun TradingOverlays(
    uiState: TradingUiState,
    viewModel: StrategyViewModel,
    showPairSelector: Boolean,
    showStrategySelector: Boolean,
    showTimeframeSelector: Boolean,
    showRunConfirmation: StrategySignal?,
    showStopConfirmation: StrategyInstance?,
    onDismissPair: () -> Unit,
    onDismissStrategy: () -> Unit,
    onDismissTimeframe: () -> Unit,
    onDismissRun: () -> Unit,
    onDismissStop: () -> Unit
) {
    if (showPairSelector) {
        TradingPairSelector(
            onPairSelected = { viewModel.onIntent(TradingIntent.SelectPair(it)); onDismissPair() },
            onDismiss = onDismissPair,
            allSymbols = uiState.market.allSymbols,
            selectedPair = uiState.market.selectedPair,
            searchQuery = uiState.market.searchQuery,
            onSearchQueryChange = { viewModel.onIntent(TradingIntent.SearchPair(it)) }
        )
    }

    if (showStrategySelector) {
        StrategySelector(
            onStrategySelected = { viewModel.onIntent(TradingIntent.SelectStrategy(it)) },
            onDismiss = onDismissStrategy
        )
    }

    if (showTimeframeSelector) {
        TimeframeSelector(
            onSelected = { viewModel.onIntent(TradingIntent.SelectTimeframe(it)) },
            onDismiss = onDismissTimeframe,
            selected = uiState.kline.selectedTimeframe
        )
    }

    showRunConfirmation?.let { side ->
        RunStrategyConfirmationDialog(
            side = side,
            pair = uiState.market.selectedPair,
            amount = uiState.strategy.tradeAmount,
            mode = if (uiState.strategy.isSpotMode) "现货" else "合约 (${uiState.strategy.leverage}x)",
            isReal = viewModel.executionMode.value == TradeExecutionMode.REAL,
            isMock = uiState.market.isMockSource,
            onConfirm = {
                viewModel.onIntent(TradingIntent.RunStrategy(side))
                onDismissRun()
            },
            onCancel = onDismissRun
        )
    }

    showStopConfirmation?.let { instance ->
        StopStrategyConfirmationDialog(
            instance = instance,
            onConfirm = {
                viewModel.onIntent(TradingIntent.StopStrategy(it, true))
                onDismissStop()
            },
            onCancel = onDismissStop
        )
    }
}

@Composable
private fun LoadingOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1E))) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text("同步市场数据...", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
