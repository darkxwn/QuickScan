package com.quickscan.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.quickscan.app.model.ScanResult
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fullscreen viewfinder overlay that smoothly shrinks onto the detected barcode's bounds.
 */
@Composable
fun ScannerOverlay(
    detectedBounds: Rect?,
    isLocked: Boolean,
    showRestingFrame: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    val marginPx = with(density) { 16.dp.toPx() }
    val detectionPaddingPx = with(density) { 10.dp.toPx() }
    val minBoxSizePx = with(density) { 64.dp.toPx() }
    val maxRestingSidePx = with(density) { 340.dp.toPx() }
    val cornerRadiusPx = with(density) { 20.dp.toPx() }
    val bracketLengthPx = with(density) { 28.dp.toPx() }
    val restingStrokePx = with(density) { 3.5.dp.toPx() }
    val lockedStrokePx = with(density) { 4.5.dp.toPx() }

    val targetRect = remember(
        canvasSize,
        detectedBounds,
        showRestingFrame,
        marginPx,
        detectionPaddingPx,
        minBoxSizePx,
        maxRestingSidePx,
    ) {
        if (canvasSize.width == 0 || canvasSize.height == 0) {
            Rect.Zero
        } else if (detectedBounds != null && !detectedBounds.isEmpty) {
            clampAndPadRect(
                raw = detectedBounds,
                padding = detectionPaddingPx,
                minSize = minBoxSizePx,
                margin = marginPx,
                maxWidth = canvasSize.width.toFloat(),
                maxHeight = canvasSize.height.toFloat(),
            )
        } else if (showRestingFrame) {
            val side = min(min(canvasSize.width, canvasSize.height) * 0.58f, maxRestingSidePx)
            val left = (canvasSize.width - side) / 2f
            val top = (canvasSize.height - side) / 2f
            Rect(left, top, left + side, top + side)
        } else {
            Rect.Zero
        }
    }

    val animatedRect by animateRectAsState(
        targetValue = targetRect,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (detectedBounds != null) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
        ),
        label = "viewfinder_rect",
    )

    val bracketColor by animateColorAsState(
        targetValue = if (isLocked || detectedBounds != null) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.White.copy(alpha = 0.92f)
        },
        animationSpec = tween(durationMillis = 140),
        label = "bracket_color",
    )

    val scrimAlpha = when {
        isLocked -> 0.60f
        !showRestingFrame -> 0.30f
        else -> 0.44f
    }
    val strokeWidth = if (isLocked || detectedBounds != null) lockedStrokePx else restingStrokePx

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        drawRect(color = Color.Black.copy(alpha = scrimAlpha))

        val hasVisibleFrame = (showRestingFrame || detectedBounds != null) && !animatedRect.isEmpty
        if (!hasVisibleFrame) return@Canvas

        val effectiveCornerRadius = min(
            cornerRadiusPx,
            min(animatedRect.width, animatedRect.height) * 0.25f,
        )

        drawRoundRect(
            color = Color.Transparent,
            topLeft = animatedRect.topLeft,
            size = animatedRect.size,
            cornerRadius = CornerRadius(effectiveCornerRadius, effectiveCornerRadius),
            blendMode = BlendMode.Clear,
        )

        if (isLocked || detectedBounds != null) {
            drawRoundRect(
                color = bracketColor.copy(alpha = 0.28f),
                topLeft = animatedRect.topLeft,
                size = animatedRect.size,
                cornerRadius = CornerRadius(effectiveCornerRadius, effectiveCornerRadius),
                style = Stroke(width = strokeWidth * 0.45f),
            )
        }

        drawCornerBrackets(
            rect = animatedRect,
            color = bracketColor,
            strokeWidth = strokeWidth,
            cornerRadius = effectiveCornerRadius,
            bracketLength = min(bracketLengthPx, min(animatedRect.width, animatedRect.height) * 0.32f),
        )
    }
}

data class PositionedCode(
    val result: ScanResult,
    val mappedBounds: Rect,
)

@Composable
fun CodeDotsOverlay(
    codes: List<PositionedCode>,
    selectedResult: ScanResult?,
    onSelectCode: (PositionedCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val touchTargetPx = with(density) { 48.dp.toPx() }
    val infiniteTransition = rememberInfiniteTransition(label = "dot_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot_scale",
    )

    Box(modifier = modifier.fillMaxSize()) {
        codes.forEachIndexed { index, item ->
            if (selectedResult === item.result) return@forEachIndexed
            val center = item.mappedBounds.center
            val offsetX = (center.x - touchTargetPx / 2f).roundToInt()
            val offsetY = (center.y - touchTargetPx / 2f).roundToInt()

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember(index) { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelectCode(item) },
                    ),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(3.dp, Color.White),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(26.dp)
                        .scale(pulseScale),
                ) {}
            }
        }
    }
}

private fun clampAndPadRect(
    raw: Rect,
    padding: Float,
    minSize: Float,
    margin: Float,
    maxWidth: Float,
    maxHeight: Float,
): Rect {
    val paddedWidth = maxOf(raw.width + padding * 2f, minSize)
    val paddedHeight = maxOf(raw.height + padding * 2f, minSize)
    val centerX = raw.center.x
    val centerY = raw.center.y

    val left = (centerX - paddedWidth / 2f).coerceIn(margin, (maxWidth - margin - minSize).coerceAtLeast(margin))
    val top = (centerY - paddedHeight / 2f).coerceIn(margin, (maxHeight - margin - minSize).coerceAtLeast(margin))
    val right = (centerX + paddedWidth / 2f).coerceIn(left + minSize, (maxWidth - margin).coerceAtLeast(left + minSize))
    val bottom = (centerY + paddedHeight / 2f).coerceIn(top + minSize, (maxHeight - margin).coerceAtLeast(top + minSize))

    return Rect(left, top, right, bottom)
}

private fun DrawScope.drawCornerBrackets(
    rect: Rect,
    color: Color,
    strokeWidth: Float,
    cornerRadius: Float,
    bracketLength: Float,
) {
    val stroke = Stroke(
        width = strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )
    val r = cornerRadius.coerceAtLeast(1f)
    val arm = bracketLength.coerceAtLeast(r + 2f)

    // Top-left
    val topLeftPath = Path().apply {
        moveTo(rect.left, rect.top + arm)
        lineTo(rect.left, rect.top + r)
        quadraticTo(rect.left, rect.top, rect.left + r, rect.top)
        lineTo(rect.left + arm, rect.top)
    }
    drawPath(topLeftPath, color = color, style = stroke)

    // Top-right
    val topRightPath = Path().apply {
        moveTo(rect.right - arm, rect.top)
        lineTo(rect.right - r, rect.top)
        quadraticTo(rect.right, rect.top, rect.right, rect.top + r)
        lineTo(rect.right, rect.top + arm)
    }
    drawPath(topRightPath, color = color, style = stroke)

    // Bottom-right
    val bottomRightPath = Path().apply {
        moveTo(rect.right, rect.bottom - arm)
        lineTo(rect.right, rect.bottom - r)
        quadraticTo(rect.right, rect.bottom, rect.right - r, rect.bottom)
        lineTo(rect.right - arm, rect.bottom)
    }
    drawPath(bottomRightPath, color = color, style = stroke)

    // Bottom-left
    val bottomLeftPath = Path().apply {
        moveTo(rect.left + arm, rect.bottom)
        lineTo(rect.left + r, rect.bottom)
        quadraticTo(rect.left, rect.bottom, rect.left, rect.bottom - r)
        lineTo(rect.left, rect.bottom - arm)
    }
    drawPath(bottomLeftPath, color = color, style = stroke)
}
