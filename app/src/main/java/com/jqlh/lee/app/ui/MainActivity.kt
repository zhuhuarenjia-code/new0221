package com.jqlh.lee.app.ui

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jqlh.lee.app.R
import com.jqlh.lee.app.domain.executor.TradeExecutionMode
import com.jqlh.lee.app.ui.profile.ProfileScreen
import com.jqlh.lee.app.ui.screens.TradingScreen
import com.jqlh.lee.app.viewmodel.*

class MainActivity : ComponentActivity() {

    private val viewModel: StrategyViewModel by viewModels { StrategyViewModelFactory() }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Request notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {

                requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }

        setContent {
            AppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF112117) // background-dark
                ) {
                    MainApp(viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkBatteryOptimizations(this)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            Log.i("MainActivity", "Notification permission result: granted=$granted")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainApp(viewModel: StrategyViewModel) {
    val navTarget by viewModel.navigationTarget.collectAsState()
    val executionMode by viewModel.executionMode.collectAsState()
    val executionUiState by viewModel.executionUiState.collectAsState()

    Scaffold(
        topBar = {
            Column {
                if (executionMode == TradeExecutionMode.REAL) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFD32F2F))
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.real_mode_banner),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (navTarget) {
                                NavigationTarget.REAL -> stringResource(R.string.nav_real)
                                NavigationTarget.PAPER -> stringResource(R.string.nav_paper)
                                NavigationTarget.BACKTEST -> stringResource(R.string.nav_backtest)
                                NavigationTarget.PROFILE -> stringResource(R.string.nav_profile)
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color(0xFF112117)
                    )
                )
                Divider(color = Color.White.copy(alpha = 0.1f))
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF112117),
                contentColor = Color.Gray
            ) {
                NavigationBarItem(
                    selected = navTarget == NavigationTarget.REAL,
                    onClick = { viewModel.onIntent(TradingIntent.Navigate(NavigationTarget.REAL)) },
                    icon = { Icon(Icons.Default.TrendingUp, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_real), fontSize = 10.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color.Transparent
                    )
                )
                NavigationBarItem(
                    selected = navTarget == NavigationTarget.PAPER,
                    onClick = { viewModel.onIntent(TradingIntent.Navigate(NavigationTarget.PAPER)) },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_paper), fontSize = 10.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color.Transparent
                    )
                )
                NavigationBarItem(
                    selected = navTarget == NavigationTarget.BACKTEST,
                    onClick = { viewModel.onIntent(TradingIntent.Navigate(NavigationTarget.BACKTEST)) },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_backtest), fontSize = 10.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color.Transparent
                    )
                )
                NavigationBarItem(
                    selected = navTarget == NavigationTarget.PROFILE,
                    onClick = { viewModel.onIntent(TradingIntent.Navigate(NavigationTarget.PROFILE)) },
                    icon = { Icon(Icons.Default.Person, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_profile), fontSize = 10.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color.Transparent
                    )
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (navTarget) {
                NavigationTarget.REAL -> TradingScreen(viewModel, isRealMode = true)
                NavigationTarget.PAPER -> TradingScreen(viewModel, isRealMode = false)
                NavigationTarget.PROFILE -> ProfileScreen()
                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Coming Soon", color = Color.Gray)
                    }
                }
            }

            // Debug Tool Button (Reflection-based to avoid release compilation failure)
            if (com.jqlh.lee.app.BuildConfig.DEBUG) {
                val context = androidx.compose.ui.platform.LocalContext.current
                Button(
                    onClick = {
                        try {
                            val clazz = Class.forName("com.jqlh.lee.app.debug.DebugPositionInjector")
                            val method = clazz.getMethod("injectMockPosition", android.content.Context::class.java)
                            method.invoke(null, context)
                        } catch (e: Exception) {
                            Log.e("MainActivity", "Failed to inject mock position", e)
                        }
                    },
                    modifier = Modifier
                        .padding(16.dp)
                        .align(Alignment.BottomCenter),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Magenta)
                ) {
                    Text("Inject Mock Position (Debug)")
                }
            }
        }
    }

    // Confirmation Dialogs (Phase 7.3-A logic)
    if (executionUiState is ExecutionUiState.AwaitingConfirmation) {
        RealTradeConfirmationDialog(viewModel, executionUiState as ExecutionUiState.AwaitingConfirmation)
    }
}

@Composable
fun RealTradeConfirmationDialog(
    viewModel: StrategyViewModel,
    state: ExecutionUiState.AwaitingConfirmation
) {
    val executionMode by viewModel.executionMode.collectAsState()
    val signal = state.signal
    val isReal = executionMode == TradeExecutionMode.REAL
    var confirmInput by remember { mutableStateOf("") }
    val isInputCorrect = !isReal || confirmInput.equals("REAL", ignoreCase = true)

    AlertDialog(
        onDismissRequest = { /* 不可自动关闭 */ },
        title = {
            Text(
                text = if (isReal) stringResource(R.string.confirm_real_title) else "确认交易下单",
                color = if (isReal) Color.Red else Color.Unspecified
            )
        },
        text = {
            Column {
                if (isReal) {
                    Text(
                        text = stringResource(R.string.confirm_real_warning),
                        color = Color.Red,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Text("Symbol: ${signal.symbol}")
                Text("Side: ${signal.side}")
                Text("Size: ${signal.size}")
                Text("Leverage: ${signal.leverage ?: "NA"}")
                Spacer(modifier = Modifier.height(8.dp))

                if (isReal) {
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = { confirmInput = it },
                        label = { Text(stringResource(R.string.confirm_real_input_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                } else {
                    Text("请核对交易信息，确认后将执行下单。")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.onIntent(TradingIntent.ConfirmTrade) },
                enabled = isInputCorrect,
                colors = if (isReal) ButtonDefaults.buttonColors(containerColor = Color.Red) else ButtonDefaults.buttonColors()
            ) {
                Text(if (isReal) stringResource(R.string.confirm_real_btn) else "确认")
            }
        },
        dismissButton = {
            Button(onClick = { viewModel.onIntent(TradingIntent.CancelTrade) }) {
                Text(stringResource(R.string.confirm_cancel_btn))
            }
        }
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val darkColorScheme = darkColorScheme(
        primary = Color(0xFF30E87A), // primary from HTML
        background = Color(0xFF112117), // background-dark
        surface = Color(0xFF112117),
        error = Color(0xFFFF5252)
    )
    MaterialTheme(
        colorScheme = darkColorScheme,
        content = content
    )
}
