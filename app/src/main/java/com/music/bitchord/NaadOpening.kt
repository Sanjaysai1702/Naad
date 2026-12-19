package com.music.bitchord

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun NaadOpening(content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    val intro = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    val glass = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                glass.animateTo(0f, keyframes {
                    durationMillis = 580
                    0f at 0
                    0.65f at 120
                    1f at 250
                    0.75f at 480
                    0f at 580
                })
            }
            intro.animateTo(1f, tween(580))
        }
        coroutineScope {
            launch { exit.animateTo(1f, tween(160, easing = CubicBezierEasing(0.2f, 0f, 0.72f, 1f))) }
            launch { reveal.animateTo(1f, tween(270)) }
        }
        visible = false
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = reveal.value
            scaleX = 1.08f - 0.08f * reveal.value
            scaleY = scaleX
        }) { content() }
        if (visible) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = 1f - reveal.value }
                    .background(Color.Black)
                    .background(Brush.radialGradient(listOf(Color(0xFF16161A), Color.Black))),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(156.dp)
                        .graphicsLayer {
                            alpha = glass.value
                            scaleX = 0.65f + 0.35f * intro.value
                            scaleY = scaleX
                        }
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF7D93DF), Color(0xFF22243C), Color(0xFF5C426E))),
                            RoundedCornerShape((78f - 43f * intro.value).dp),
                        ),
                )
                Column(
                    Modifier.graphicsLayer {
                        scaleX = 1f - 0.41f * exit.value
                        scaleY = scaleX
                        alpha = ((intro.value - 0.25f) / 0.45f).coerceIn(0f, 1f) * (1f - exit.value)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(painterResource(R.drawable.naad_mark), null, Modifier.size(176.dp, 128.dp))
                    Text("Naad", color = Color.White, fontSize = 36.sp)
                    Text("SAI", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                    Text("SOUND IN EVERY BREATH", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)
                }
            }
        }
    }
}
