package com.jqlh.lee.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jqlh.lee.app.domain.model.Candle
import com.jqlh.lee.app.domain.model.KlineState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*

/**
 * 销售级 K线图组件。
 * 指令 7.4-A: 真实行情驱动、支持标记。
 */
@Composable
fun RealtimeKlineChart(
    state: KlineState,
    snapshot: com.jqlh.lee.app.ui.screens.trading.KlineUiSnapshot,
    modifier: Modifier = Modifier,
    selectedOpenTime: Long? = null,
    onCandleSelect: (Long?) -> Unit = {},
    onPan: (Float) -> Unit = {},
    onZoom: (Float) -> Unit = {},
    onCanvasSizeChanged: (Float, Float) -> Unit = { _, _ -> }
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(Color(0xFF0D1712)),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            is KlineState.Loading -> {
                Text("行情加载中...", color = Color.Gray, fontSize = 12.sp)
            }
            is KlineState.Error -> {
                Text("行情加载失败: ${state.reason}", color = Color(0xFFFF5252), fontSize = 12.sp)
            }
            is KlineState.Data -> {
                val textMeasurer = rememberTextMeasurer()
                KlineCanvas(
                    state.candles,
                    snapshot,
                    selectedOpenTime,
                    onCandleSelect,
                    onPan,
                    onZoom,
                    onCanvasSizeChanged,
                    textMeasurer
                )
            }
        }
    }
}

@Composable
private fun KlineCanvas(
    candles: List<Candle>,
    snapshot: com.jqlh.lee.app.ui.screens.trading.KlineUiSnapshot,
    selectedOpenTime: Long?,
    onCandleSelect: (Long?) -> Unit,
    onPan: (Float) -> Unit,
    onZoom: (Float) -> Unit,
    onCanvasSizeChanged: (Float, Float) -> Unit,
    textMeasurer: TextMeasurer
) {
    if (candles.isEmpty()) return

    val labelStyle = TextStyle(
        color = Color.Gray,
        fontSize = 10.sp,
        fontWeight = FontWeight.Normal
    )

    val density = androidx.compose.ui.platform.LocalDensity.current
    Canvas(modifier = Modifier
        .fillMaxSize()
        .onSizeChanged {
            // Phase 7.6.7: Geometry Truth - Report total available height to ViewModel
            onCanvasSizeChanged(it.width.toFloat(), it.height.toFloat())
        }
        .pointerInput(Unit) {
            // Phase 7.6.4: Regression to official API for continuous zoom & pan
            detectTransformGestures { _, pan, zoom, _ ->
                if (zoom != 1f) onZoom(zoom)
                if (abs(pan.x) > abs(pan.y) && pan.x != 0f) onPan(pan.x)
            }
        }
        .pointerInput(snapshot) {
            // Phase 7.6.4: Tap gestures for candle selection
            detectTapGestures { offset ->
                val width = size.width
                val baseCandleWidth = width / 40f
                val candleWidth = baseCandleWidth * snapshot.zoomScale
                val hit = snapshot.candles.minByOrNull {
                    abs(it.x + candleWidth / 2f - offset.x)
                }
                if (hit != null && abs(hit.x + candleWidth / 2f - offset.x) < candleWidth) {
                    onCandleSelect(hit.openTime)
                } else {
                    onCandleSelect(null)
                }
            }
        }
    ) {
        val width = size.width
        val height = size.height
        // Phase 7.6.7: Geometry Truth - Use chartHeight from snapshot as the plot boundary
        val plotBottom = snapshot.chartHeight

        // --- Draw Grid & Y Axis ---
        snapshot.yAxisLabels.forEach { label ->
            // Only draw if within chart plot area
            if (label.y <= plotBottom) {
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(0f, label.y),
                    end = Offset(width, label.y),
                    strokeWidth = 0.5.dp.toPx()
                )
                drawText(
                    textLayoutResult = textMeasurer.measure(label.price, labelStyle),
                    topLeft = Offset(label.x, label.y - 7.dp.toPx())
                )
            }
        }

        // --- Draw X Axis (Anchored below plotBottom) ---
        snapshot.xAxisLabels.forEach { label ->
            drawText(
                textLayoutResult = textMeasurer.measure(label.time, labelStyle),
                topLeft = Offset(label.x, plotBottom + 4.dp.toPx())
            )
        }

        // --- Draw Markers ---
        snapshot.markers.forEach { marker ->
            val markerColor = Color(marker.color)
            val textStyle = TextStyle(color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            val layoutResult = textMeasurer.measure(marker.label, textStyle)

            val safeY = marker.y.coerceIn(0f, plotBottom)
            drawRoundRect(
                color = markerColor,
                topLeft = Offset(marker.x - layoutResult.size.width / 2f - 4.dp.toPx(), safeY - layoutResult.size.height / 2f - 2.dp.toPx()),
                size = Size(layoutResult.size.width.toFloat() + 8.dp.toPx(), layoutResult.size.height.toFloat() + 4.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawText(
                textLayoutResult = layoutResult,
                topLeft = Offset(marker.x - layoutResult.size.width / 2f, safeY - layoutResult.size.height / 2f)
            )
        }

        // --- Draw Indicators ---
        snapshot.indicators.forEach { render ->
            val color = Color(render.color)
            for (i in 0 until (render.points.size - 1)) {
                val p1 = render.points[i]
                val p2 = render.points[i+1]
                drawLine(
                    color = color,
                    start = Offset(p1.x, p1.y.coerceIn(0f, plotBottom)),
                    end = Offset(p2.x, p2.y.coerceIn(0f, plotBottom)),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }

        // --- Draw Candles ---
        val baseCandleWidth = width / 40f
        val candleWidth = snapshot.zoomScale * baseCandleWidth
        val rectWidth = candleWidth * 0.7f

        snapshot.candles.forEach { render ->
            val color = if (render.isBullish) Color(0xFF30E87A) else Color(0xFFFF5252)
            val effectiveColor = if (render.isFinal) color else color.copy(alpha = 0.8f)

            // Wick (Coerced to plotBottom)
            drawLine(
                color = effectiveColor,
                start = Offset(render.x + rectWidth / 2, render.highY.coerceIn(0f, plotBottom)),
                end = Offset(render.x + rectWidth / 2, render.lowY.coerceIn(0f, plotBottom)),
                strokeWidth = 1.dp.toPx()
            )

            // Body (Coerced to plotBottom)
            val top = minOf(render.openY, render.closeY).coerceIn(0f, plotBottom)
            val bottom = maxOf(render.openY, render.closeY).coerceIn(0f, plotBottom)
            drawRect(
                color = effectiveColor,
                topLeft = Offset(render.x, top),
                size = Size(rectWidth, maxOf(bottom - top, 1f))
            )

            // Selection
            if (render.openTime == selectedOpenTime) {
                drawRect(
                    color = Color.White.copy(alpha = 0.2f),
                    topLeft = Offset(render.x - candleWidth * 0.15f, 0f),
                    size = Size(candleWidth, plotBottom)
                )
            }
        }

        // --- Draw Anchor Lines ---
        snapshot.priceAnchorY?.let { y ->
            val safeY = y.coerceIn(0f, plotBottom)
            drawLine(
                color = Color.Gray.copy(alpha = 0.5f),
                start = Offset(0f, safeY),
                end = Offset(width, safeY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            )
        }
        snapshot.timeAnchorX?.let { x ->
            if (x in 0f..width) {
                drawLine(
                    color = Color.Gray.copy(alpha = 0.3f),
                    start = Offset(x, 0f),
                    end = Offset(x, plotBottom), // Anchor time line to plotBottom
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                )
            }
        }
    }
}
