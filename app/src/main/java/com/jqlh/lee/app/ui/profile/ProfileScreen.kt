package com.jqlh.lee.app.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jqlh.lee.app.R
import com.jqlh.lee.app.data.settings.OkxApiConfig
import com.jqlh.lee.app.data.settings.ProxyConfig
import com.jqlh.lee.app.data.settings.ProxyType
import com.jqlh.lee.app.network.connectivity.NetworkTestResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory())
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showOkxSheet by rememberSaveable { mutableStateOf(false) }
    var showProxySheet by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var showAuthDialog by rememberSaveable { mutableStateOf(false) }

    val okxSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val proxySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(uiState.snackbarMessage) {
        if (!showOkxSheet && !showProxySheet) {
            uiState.snackbarMessage?.let {
                snackbarHostState.showSnackbar(it)
                viewModel.snackbarMessageShown()
            }
        }
    }


    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color(0xFF112117)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
        ) {
            TrialCountdownBanner()
            EquitySection()
            StatisticsSection()
            SystemConfigSection(
                onOkxClick = { showOkxSheet = true },
                onProxyClick = { showProxySheet = true }
            )
            ActionButtonsSection(
                onResetClick = { showResetDialog = true },
                onAuthClick = { showAuthDialog = true }
            )
            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showOkxSheet) {
        val okxSnackbarHostState = remember { SnackbarHostState() }
        val okxScope = rememberCoroutineScope()

        LaunchedEffect(uiState.snackbarMessage) {
            uiState.snackbarMessage?.let {
                okxScope.launch {
                    okxSnackbarHostState.showSnackbar(it)
                }
                viewModel.snackbarMessageShown()
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showOkxSheet = false },
            sheetState = okxSheetState,
            containerColor = Color(0xFF1c2a22),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF3c5345)) }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(okxSnackbarHostState) },
                containerColor = Color(0xFF1c2a22)
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    OkxConfigContent(
                        initialConfig = uiState.settings.okxApi,
                        onSave = {
                            viewModel.saveOkx(it)
                            okxScope.launch {
                                okxSnackbarHostState.showSnackbar("保存成功")
                            }
                        },
                        onTestApi = { viewModel.testOkxApi() },
                        isTestingApi = viewModel.isTestingApi
                    )
                }
            }
        }
    }

    if (showProxySheet) {
        val proxySnackbarHostState = remember { SnackbarHostState() }
        val proxyScope = rememberCoroutineScope()

        LaunchedEffect(uiState.snackbarMessage) {
            uiState.snackbarMessage?.let {
                proxyScope.launch {
                    proxySnackbarHostState.showSnackbar(it)
                }
                viewModel.snackbarMessageShown()
            }
        }

        LaunchedEffect(Unit) {
            viewModel.resetTestResult()
        }
        ModalBottomSheet(
            onDismissRequest = { showProxySheet = false },
            sheetState = proxySheetState,
            containerColor = Color(0xFF1c2a22),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF3c5345)) }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(proxySnackbarHostState) },
                containerColor = Color(0xFF1c2a22)
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    ProxyConfigContent(
                        initialConfig = uiState.settings.proxy,
                        testResult = uiState.testResult,
                        isTesting = uiState.isTestingConnection,
                        isTestingPrivate = uiState.isTestingPrivateApi,
                        privateResult = uiState.privateApiResult,
                        onSave = {
                            viewModel.saveProxy(it)
                            proxyScope.launch {
                                proxySnackbarHostState.showSnackbar("保存成功")
                            }
                        },
                        onToggleEnabled = {
                            viewModel.toggleProxyEnabled(it)
                        },
                        onTestConnection = {
                            viewModel.testConnection(it)
                        },
                        onTestPrivateApi = {
                            viewModel.testPrivateApi()
                        }
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        ResetConfirmDialog(
            onDismiss = { showResetDialog = false },
            onConfirm = {
                viewModel.clearAll()
                showResetDialog = false
            }
        )
    }

    if (showAuthDialog) {
        AuthManagementDialog(
            onDismiss = { showAuthDialog = false }
        )
    }
}

@Composable
fun TrialCountdownBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF422200))
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, null, tint = Color(0xFFFFD54F), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "试用时间倒计时：3天",
                color = Color(0xFFFFD54F),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun EquitySection() {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.label_equity_chart),
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF29382f))
                .border(1.dp, Color(0xFF3c5345).copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                .padding(4.dp)
        ) {
            val ranges = listOf(
                stringResource(R.string.label_one_week),
                stringResource(R.string.label_one_month),
                stringResource(R.string.label_three_months),
                stringResource(R.string.label_six_months)
            )
            var selectedRange by remember { mutableStateOf(ranges[0]) }
            ranges.forEach { range ->
                val isSelected = range == selectedRange
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isSelected) Color(0xFF30e87a) else Color.Transparent)
                        .clickable { selectedRange = range }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = range,
                        color = if (isSelected) Color(0xFF112117) else Color(0xFF9db8a8),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "$15,230.50",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "All Time", color = Color(0xFF9db8a8), fontSize = 14.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "+25.8%", color = Color(0xFF0bda43), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(modifier = Modifier.height(16.dp))

        MockEquityChart()
    }
}

@Composable
fun MockEquityChart() {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .padding(vertical = 16.dp)
    ) {
        val path = Path()
        val width = size.width
        val height = size.height

        val points = listOf(0.7f, 0.2f, 0.3f, 0.6f, 0.2f, 0.7f, 0.4f, 0.3f, 0.8f, 0.9f, 0.1f, 0.5f, 0.8f, 0.2f, 0.1f)
        val stepX = width / (points.size - 1)

        path.moveTo(0f, height * points[0])
        points.forEachIndexed { index, p ->
            if (index > 0) {
                path.lineTo(index * stepX, height * p)
            }
        }

        drawPath(
            path = path,
            color = Color(0xFF30e87a),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val fillPath = Path().apply {
            addPath(path)
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF30e87a).copy(alpha = 0.3f), Color.Transparent),
                startY = 0f,
                endY = height
            )
        )
    }
}

@Composable
fun StatisticsSection() {
    val stats = listOf(
        stringResource(R.string.stat_total_trades) to "1,280",
        stringResource(R.string.stat_win_rate) to "62.5%",
        stringResource(R.string.stat_pnl) to "+$5,230.50",
        stringResource(R.string.stat_drawdown) to "-8.2%",
        stringResource(R.string.stat_profit_factor) to "1.8:1",
        stringResource(R.string.stat_apy) to "45.3%"
    )

    Column(modifier = Modifier.padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (i in 0 until stats.size step 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        val (label, value) = stats[i]
                        StatCard(label, value)
                    }
                    if (i + 1 < stats.size) {
                        Box(modifier = Modifier.weight(1f)) {
                            val (label, value) = stats[i + 1]
                            StatCard(label, value)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF3c5345), RoundedCornerShape(8.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(text = stringResource(R.string.stat_max_win_streak), color = Color(0xFF9db8a8), fontSize = 14.sp)
                Text(text = "12 ${stringResource(R.string.unit_times)}", color = Color(0xFF0bda43), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Box(modifier = Modifier.width(1.dp).height(32.dp).background(Color(0xFF3c5345)))
            Column(horizontalAlignment = Alignment.End) {
                Text(text = stringResource(R.string.stat_max_loss_streak), color = Color(0xFF9db8a8), fontSize = 14.sp)
                Text(text = "4 ${stringResource(R.string.unit_times)}", color = Color.Red, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF3c5345), RoundedCornerShape(8.dp))
            .padding(16.dp)
    ) {
        Text(text = label, color = Color(0xFF9db8a8), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            color = if (value.startsWith("+")) Color(0xFF0bda43) else if (value.startsWith("-")) Color.Red else Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SystemConfigSection(onOkxClick: () -> Unit, onProxyClick: () -> Unit) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = stringResource(R.string.label_system_config),
            color = Color(0xFF9db8a8),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        ConfigButton(
            title = stringResource(R.string.label_okx_config),
            subtitle = stringResource(R.string.label_okx_config_desc),
            icon = Icons.Default.Api,
            onClick = onOkxClick
        )

        Spacer(modifier = Modifier.height(12.dp))

        ConfigButton(
            title = stringResource(R.string.label_proxy_config),
            subtitle = stringResource(R.string.label_proxy_config_desc),
            icon = Icons.Default.Language,
            onClick = onProxyClick
        )
    }
}

@Composable
fun ConfigButton(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF29382f))
            .clickable { onClick() }
            .border(1.dp, Color(0xFF3c5345).copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0xFF30e87a).copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = Color(0xFF30e87a), modifier = Modifier.size(20.dp))
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Color(0xFF9db8a8), fontSize = 12.sp)
        }

        Icon(imageVector = Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF9db8a8))
    }
}

@Composable
fun ActionButtonsSection(onResetClick: () -> Unit, onAuthClick: () -> Unit) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Button(
            onClick = onResetClick,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(text = stringResource(R.string.btn_reset_data), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }

        Button(
            onClick = onAuthClick,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF29382f)),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3c5345).copy(alpha = 0.3f))
        ) {
            Text(text = stringResource(R.string.btn_auth_mgmt), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }

        Text(
            text = "隐私政策",
            color = Color(0xFF9db8a8),
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().clickable {}.padding(vertical = 4.dp),
            textAlign = TextAlign.Center
        )

        Text(
            text = "APP使用说明",
            color = Color(0xFF9db8a8),
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().clickable {}.padding(vertical = 4.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun OkxConfigContent(
    initialConfig: OkxApiConfig,
    onSave: (OkxApiConfig) -> Unit,
    onTestApi: () -> Unit,
    isTestingApi: Boolean
) {
    var apiKey by remember { mutableStateOf(initialConfig.apiKey) }
    var secretKey by remember { mutableStateOf(initialConfig.secretKey) }
    var passphrase by remember { mutableStateOf(initialConfig.passphrase) }
    var isSimulated by remember { mutableStateOf(initialConfig.isSimulated) }

    Column(
        modifier = Modifier
            .padding(16.dp)
            .fillMaxWidth()
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "OKX API 配置", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Column {
            Text("API Key", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                placeholder = { Text("Enter your API Key", color = Color(0xFF9db8a8)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF30e87a),
                    unfocusedBorderColor = Color(0xFF3c5345),
                    focusedContainerColor = Color(0xFF29382f),
                    unfocusedContainerColor = Color(0xFF29382f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column {
            Text("Secret Key", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                value = secretKey,
                onValueChange = { secretKey = it },
                placeholder = { Text("Enter your Secret Key", color = Color(0xFF9db8a8)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF30e87a),
                    unfocusedBorderColor = Color(0xFF3c5345),
                    focusedContainerColor = Color(0xFF29382f),
                    unfocusedContainerColor = Color(0xFF29382f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column {
            Text("Passphrase", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                placeholder = { Text("Enter your Passphrase", color = Color(0xFF9db8a8)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF30e87a),
                    unfocusedBorderColor = Color(0xFF3c5345),
                    focusedContainerColor = Color(0xFF29382f),
                    unfocusedContainerColor = Color(0xFF29382f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { isSimulated = !isSimulated }
        ) {
            Checkbox(
                checked = isSimulated,
                onCheckedChange = { isSimulated = it },
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF30e87a),
                    uncheckedColor = Color(0xFF3c5345),
                    checkmarkColor = Color(0xFF112117)
                )
            )
            Text(
                text = "使用模拟盘",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Button(
            onClick = { onSave(OkxApiConfig(apiKey, secretKey, passphrase, isSimulated)) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30e87a)),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("保存 OKX 配置", color = Color(0xFF112117), fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onTestApi() },
            enabled = !isTestingApi,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF29382f)),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3c5345))
        ) {
            if (isTestingApi) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFF30e87a)
                )
            } else {
                Text("测试 API 连接", color = Color.White)
            }
        }
    }
}

@Composable
fun ProxyConfigContent(
    initialConfig: ProxyConfig,
    testResult: NetworkTestResult?,
    isTesting: Boolean,
    isTestingPrivate: Boolean,
    privateResult: String?,
    onSave: (ProxyConfig) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTestConnection: (ProxyConfig) -> Unit,
    onTestPrivateApi: () -> Unit
) {
    var enabled by remember(initialConfig.enabled) { mutableStateOf(initialConfig.enabled) }
    var type by remember { mutableStateOf(initialConfig.type) }
    var host by remember { mutableStateOf(initialConfig.host) }
    var port by remember { mutableStateOf(initialConfig.port.toString()) }
    var username by remember { mutableStateOf(initialConfig.username) }
    var password by remember { mutableStateOf(initialConfig.password) }
    var isPasswordVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .padding(16.dp)
            .fillMaxWidth()
            .padding(bottom = 32.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "代理网络配置", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("启用 API 代理", color = Color.White, fontSize = 14.sp)
            Switch(
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    onToggleEnabled(it)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF30e87a),
                    uncheckedThumbColor = Color.Gray,
                    uncheckedTrackColor = Color(0xFF29382f)
                )
            )
        }

        Column {
            Text("代理类型", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedTextField(
                    value = type.name,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, tint = Color.White) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF3c5345),
                        unfocusedBorderColor = Color(0xFF3c5345),
                        focusedContainerColor = Color(0xFF29382f),
                        unfocusedContainerColor = Color(0xFF29382f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        disabledBorderColor = Color(0xFF3c5345),
                        disabledContainerColor = Color(0xFF29382f),
                        disabledTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = false
                )
                Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(Color(0xFF29382f))
                ) {
                    listOf(ProxyType.SOCKS5, ProxyType.HTTP).forEach { proxyType ->
                        DropdownMenuItem(
                            text = { Text(proxyType.name, color = Color.White) },
                            onClick = {
                                type = proxyType
                                expanded = false
                            }
                        )
                    }
                }
            }
            Text("注：SOCKS5 性能更好，是 API 交易的首选", color = Color(0xFF9db8a8), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(3f)) {
                Text("服务器地址 (Host)", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    placeholder = { Text("127.0.0.1", color = Color(0xFF9db8a8).copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF30e87a),
                        unfocusedBorderColor = Color(0xFF3c5345),
                        focusedContainerColor = Color(0xFF29382f),
                        unfocusedContainerColor = Color(0xFF29382f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("端口", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(
                    value = port,
                    onValueChange = { if (it.isEmpty() || it.toIntOrNull() != null) port = it },
                    placeholder = { Text("1080", color = Color(0xFF9db8a8).copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF30e87a),
                        unfocusedBorderColor = Color(0xFF3c5345),
                        focusedContainerColor = Color(0xFF29382f),
                        unfocusedContainerColor = Color(0xFF29382f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }

        Column {
            Text("用户名 (选填)", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                placeholder = { Text("Proxy Username", color = Color(0xFF9db8a8).copy(alpha = 0.5f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF30e87a),
                    unfocusedBorderColor = Color(0xFF3c5345),
                    focusedContainerColor = Color(0xFF29382f),
                    unfocusedContainerColor = Color(0xFF29382f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column {
            Text("密码 (选填)", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                placeholder = { Text("Proxy Password", color = Color(0xFF9db8a8).copy(alpha = 0.5f)) },
                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(
                            imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = Color(0xFF9db8a8)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF30e87a),
                    unfocusedBorderColor = Color(0xFF3c5345),
                    focusedContainerColor = Color(0xFF29382f),
                    unfocusedContainerColor = Color(0xFF29382f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (isTesting) {
            Text("🟡 测试中...", color = Color(0xFFFFD54F), fontSize = 12.sp)
        } else if (testResult != null) {
            if (testResult.success) {
                Text("🟢 连接成功 (延迟: ${testResult.latencyMs} ms)", color = Color(0xFF0bda43), fontSize = 12.sp)
            } else {
                Text("🔴 连接失败: ${testResult.errorMessage}", color = Color.Red, fontSize = 12.sp)
            }
        }

        if (testResult?.success == true) {
            OutlinedButton(
                onClick = onTestPrivateApi,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF30e87a))
            ) {
                Text("测试私有接口", color = Color(0xFF30e87a))
            }

            if (isTestingPrivate) {
                Text("🟡 私有接口测试中...", color = Color(0xFFFFD54F), fontSize = 12.sp)
            } else if (privateResult != null) {
                Text(
                    text = privateResult,
                    color = if (privateResult.contains("code: 0") || privateResult.contains("\"code\":\"0\"")) Color(0xFF0bda43) else Color.Red,
                    fontSize = 12.sp
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = {
                    onTestConnection(ProxyConfig(enabled, type, host, port.toIntOrNull() ?: 0, username, password))
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3c5345))
            ) {
                Text("连接测试", color = Color.White)
            }
            Button(
                onClick = {
                    onSave(ProxyConfig(enabled, type, host, port.toIntOrNull() ?: 0, username, password))
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30e87a))
            ) {
                Text("保存", color = Color(0xFF112117), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ResetConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1c2a22),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Red.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red)
            }
        },
        title = {
            Text(
                text = "确认清除所有数据？",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Text(
                text = "此操作不可撤销。所有交易记录、配置信息将被永久删除，应用将恢复至初始状态。",
                color = Color(0xFF9db8a8),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3c5345))
                ) {
                    Text("取消", color = Color.White)
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("确认清除", color = Color.White)
                }
            }
        }
    )
}

@Composable
fun AuthManagementDialog(onDismiss: () -> Unit) {
    val clipboardManager = LocalClipboardManager.current
    val machineCode = "A8F9-2K3L-9M4N-5P6Q"
    var registrationCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1c2a22),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("授权管理", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, null, tint = Color(0xFF9db8a8))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text("设备机器码", color = Color(0xFF9db8a8), fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF112117))
                            .border(1.dp, Color(0xFF3c5345), RoundedCornerShape(8.dp))
                            .clickable {
                                clipboardManager.setText(AnnotatedString(machineCode))
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = machineCode,
                            color = Color(0xFF30e87a),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("复制", color = Color(0xFF9db8a8), fontSize = 12.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.ContentCopy, null, tint = Color(0xFF9db8a8), modifier = Modifier.size(14.dp))
                        }
                    }
                }

                Column {
                    Text("输入注册码", color = Color(0xFF9db8a8), fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                    OutlinedTextField(
                        value = registrationCode,
                        onValueChange = { registrationCode = it },
                        placeholder = { Text("请输入您的授权注册码", color = Color(0xFF9db8a8).copy(alpha = 0.5f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF30e87a),
                            unfocusedBorderColor = Color(0xFF3c5345),
                            focusedContainerColor = Color(0xFF29382f),
                            unfocusedContainerColor = Color(0xFF29382f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30e87a)),
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("验证授权", color = Color(0xFF112117), fontWeight = FontWeight.Bold)
            }
        }
    )
}
