package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.model.AnimationIntensity
import com.example.ui.theme.LocalNytoColors
import kotlin.math.ceil
import kotlin.random.Random

private class BinaryStream(
    val columnIndex: Int,
    var headY: Float,
    val speedPxPerSec: Float,
    val trailLength: Int,
    val depth: Float, // 0.35..1.0
    val isCyanTint: Boolean,
    val seedOffset: Int
)

/**
 * Subtle, battery-friendly animated digital backdrop featuring gently falling 0s and 1s.
 * - Purely decorative: never intercepts touches, keyboard, or scrolling.
 * - Pauses automatically when the Activity leaves RESUMED state.
 * - Respects system reduced-motion (ANIMATOR_DURATION_SCALE == 0).
 * - Uses native Canvas text drawing throttled to ~30fps to minimize GC and battery load.
 */
@Composable
fun BinaryRainBackground(
    enabled: Boolean,
    intensity: AnimationIntensity,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    val bgColor = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val systemReducedMotion = remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }

    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isLifecycleResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> false
                else -> isLifecycleResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldAnimate = enabled && !systemReducedMotion && isLifecycleResumed
    var tickNanos by remember { mutableLongStateOf(0L) }
    var lastFrameNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                // Cap updates near ~30fps (33ms) for smooth motion with low battery use
                if (lastFrameNanos == 0L || (frameNanos - lastFrameNanos) >= 33_000_000L) {
                    lastFrameNanos = frameNanos
                    tickNanos = frameNanos
                }
            }
        }
    }

    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }
    val glowPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }

    val rng = remember { Random(2026) }
    val streams = remember { mutableListOf<BinaryStream>() }
    var lastWidth by remember { mutableLongStateOf(0L) }
    var prevTick by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (extra.isDark) {
                        listOf(
                            bgColor,
                            Color(0xFF0A1222),
                            bgColor
                        )
                    } else {
                        listOf(
                            bgColor,
                            Color(0xFFECF2FA),
                            bgColor
                        )
                    }
                )
            )
    ) {
        if (enabled) {
            val cyanBase = extra.binaryCyan
            val blueBase = extra.binaryBlue
            val baseOpacity = if (extra.isDark) 0.22f else 0.11f

            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                if (width <= 0f || height <= 0f) return@Canvas

                val stepX = (if (intensity == AnimationIntensity.VIVID) 26f else 34f) * density
                val columnCount = maxOf(6, ceil(width / stepX).toInt())
                val charStepY = 18f * density

                val widthKey = (width.toLong() shl 16) xor columnCount.toLong()
                if (widthKey != lastWidth || streams.isEmpty()) {
                    lastWidth = widthKey
                    streams.clear()
                    val activeColumns = (0 until columnCount).filterIndexed { idx, _ ->
                        idx % 2 == 0 || rng.nextFloat() < 0.55f
                    }
                    activeColumns.forEach { col ->
                        val depth = 0.35f + rng.nextFloat() * 0.65f
                        streams += BinaryStream(
                            columnIndex = col,
                            headY = rng.nextFloat() * (height + 300f) - 150f,
                            speedPxPerSec = (18f + depth * 36f) * density,
                            trailLength = 5 + rng.nextInt(10),
                            depth = depth,
                            isCyanTint = rng.nextFloat() < 0.58f,
                            seedOffset = rng.nextInt(1000)
                        )
                    }
                }

                val dtSec = if (shouldAnimate && prevTick != 0L && tickNanos > prevTick) {
                    ((tickNanos - prevTick) / 1_000_000_000f).coerceIn(0f, 0.08f)
                } else {
                    0f
                }
                prevTick = tickNanos

                val visibleRatio = intensity.streamFactor.coerceIn(0.4f, 1.0f)
                val maxStreams = maxOf(4, (streams.size * visibleRatio).toInt())
                val pulseBucket = (tickNanos / 450_000_000L).toInt()

                drawIntoCanvas { canvas ->
                    val nativeCanvas = canvas.nativeCanvas
                    for (sIdx in 0 until minOf(maxStreams, streams.size)) {
                        val stream = streams[sIdx]
                        if (shouldAnimate && dtSec > 0f) {
                            stream.headY += stream.speedPxPerSec * intensity.speedFactor * dtSec
                            val tailEnd = stream.headY - stream.trailLength * charStepY
                            if (tailEnd > height + charStepY) {
                                stream.headY = -rng.nextFloat() * height * 0.4f
                            }
                        }

                        val x = stream.columnIndex * stepX + stepX * 0.5f
                        val fontSize = (10f + stream.depth * 4.5f) * density
                        paint.textSize = fontSize
                        val tint = if (stream.isCyanTint) cyanBase else blueBase

                        for (k in 0 until stream.trailLength) {
                            val y = stream.headY - k * charStepY
                            if (y < -charStepY || y > height + charStepY) continue

                            val fade = 1f - (k.toFloat() / stream.trailLength.toFloat())
                            val alpha = (baseOpacity * stream.depth * fade * intensity.alphaScale)
                                .coerceIn(0.01f, if (extra.isDark) 0.42f else 0.16f)

                            val digit = if (((stream.seedOffset + k * 7 + (if (k == 0) pulseBucket else 0)) and 1) == 0) {
                                "0"
                            } else {
                                "1"
                            }

                            if (k == 0 && extra.isDark && stream.depth > 0.72f) {
                                glowPaint.textSize = fontSize
                                glowPaint.color = tint.copy(alpha = (alpha * 1.45f).coerceAtMost(0.55f)).toArgb()
                                nativeCanvas.drawText(digit, x, y, glowPaint)
                            } else {
                                paint.color = tint.copy(alpha = alpha).toArgb()
                                nativeCanvas.drawText(digit, x, y, paint)
                            }
                        }
                    }
                }
            }
        }
    }
}
