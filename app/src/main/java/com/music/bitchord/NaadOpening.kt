package com.music.bitchord

import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser

// Sample once. Slower curves get more time and downstrokes carry more ink.
private class Ink(path: String, weight: Float) {
    private val measure = PathMeasure(checkNotNull(PathParser.createPathFromPathData(path)), false)
    private val points = Array((measure.length * 1.4f).toInt() + 1) { i ->
        FloatArray(4).also { sample ->
            val tangent = FloatArray(2)
            measure.getPosTan(i / 1.4f, sample, tangent)
            sample[3] = tangent[1]
        }
    }
    private val timing = FloatArray(points.size).apply {
        for (i in 1 until size) this[i] = this[i-1] + 1f +
            7f * kotlin.math.abs(points[i][3] - points[i-1][3])
    }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }
    // Group nearby widths so the render thread submits at most 12 batches per stroke.
    private val batches = Array(12) { bin ->
        val indices = (1 until points.size).filter {
            ((points[it][3] + 1f) * 6f).toInt().coerceIn(0, 11) == bin
        }
        val lines = FloatArray(indices.size * 4)
        val ends = FloatArray(indices.size)
        indices.forEachIndexed { j, i ->
            points[i - 1].copyInto(lines, j * 4, 0, 2)
            points[i].copyInto(lines, j * 4 + 2, 0, 2)
            ends[j] = timing[i]
        }
        Triple(lines, ends, weight * (.68f + .64f * (bin + .5f) / 12f))
    }

    fun draw(canvas: android.graphics.Canvas, fraction: Float) {
        val end = fraction.coerceIn(0f, 1f) * timing.last()
        for ((lines, ends, width) in batches) {
            val found = ends.binarySearch(end)
            val count = if (found < 0) -found - 1 else found + 1
            if (count == 0) continue
            pen.strokeWidth = width
            canvas.drawLines(lines, 0, count * 4, pen)
        }
    }
}

@Composable
internal fun NaadOpening(launchId: Int, content: @Composable () -> Unit) {
    var visible by remember(launchId) { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    Box(Modifier.fillMaxSize()) {
        content()
        if (visible) {
            val time = remember(launchId) { Animatable(0f) }
            LaunchedEffect(launchId) {
                // Let the first layout reach the screen before timing the pen strokes.
                withFrameNanos { }
                withFrameNanos { }
                time.animateTo(1f, tween(2050, easing = LinearEasing))
                visible = false
            }
            val mark = remember { Ink("M18 72C27 72 29 59 29 45C29 31 32 22 40 22C48 22 51 31 51 45C51 59 54 68 62 68C70 68 73 56 73 39C73 22 77 12 85 12C93 12 96 23 96 39C96 56 99 72 108 72", 9f) }
            val word = remember { Ink("M8 113 C32 117 44 19 58 20 C69 21 47 116 66 112 C82 109 103 8 122 14 C143 24 76 115 112 93 C125 84 142 52 162 71 C147 50 116 91 128 107 C141 123 162 75 164 68 C161 81 144 130 181 96 C195 79 209 53 226 70 C210 53 181 94 192 107 C205 122 226 75 228 68 C222 83 210 130 245 95 C255 82 271 53 290 70 C272 53 244 94 256 108 C274 126 332 5 309 11 C295 15 269 157 341 89", 8f) }
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = ((1f - time.value) / .14f).coerceIn(0f, 1f)
            }.background(Color(0xFF070911)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.widthIn(max = 230.dp).fillMaxWidth(.76f).aspectRatio(350f / 215f)) {
                        val c = drawContext.canvas.nativeCanvas
                        c.save()
                        c.scale(size.width / 350f, size.width / 350f)
                        c.save()
                        c.translate(124.6f, 0f)
                        c.scale(.8f,.8f)
                        mark.draw(c, time.value / .21f)
                        c.restore()
                        c.translate(0f, 83f)
                        word.draw(c, (time.value - .16f) / .55f)
                        c.restore()
                    }
                    Column(Modifier.graphicsLayer {
                        alpha = ((time.value - .62f) / .12f).coerceIn(0f,1f)
                        translationY = (1f - alpha) * 8.dp.toPx()
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SAI", color = Color.White, letterSpacing = 4.sp, fontSize = 12.sp)
                        Text("SOUND IN EVERY BREATH", color = Color.White.copy(alpha=.67f), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}
