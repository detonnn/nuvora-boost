package com.nuvora.boost.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvora.boost.R
import com.nuvora.boost.core.ui.theme.NuvoraBrand
import com.nuvora.boost.core.ui.theme.NuvoraMotion
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import kotlinx.coroutines.delay

/**
 * Refined Forest Green (#003320) & Warm Ivory (#FDF9E6) brand splash matching the official Nuvora logo.
 * Respects system Reduce Motion preferences and completes quickly (~420ms).
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val reduceMotion = NuvoraTheme.reduceMotion
    val scale = remember { Animatable(if (reduceMotion) 1f else 0.86f) }
    val alpha = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            alpha.animateTo(1f, tween(240, easing = NuvoraMotion.EasingCurve))
            scale.animateTo(1f, tween(300, easing = NuvoraMotion.EasingCurve))
            delay(180L)
        } else {
            delay(120L)
        }
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NuvoraBrand.ForestGreen),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_nuvora_logo),
                contentDescription = "Nuvora Boost",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(28.dp))
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Nuvora Boost",
                style = MaterialTheme.typography.headlineMedium,
                color = NuvoraBrand.WarmIvory,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Device Health • Safe Cleanup • AI Agent",
                style = MaterialTheme.typography.bodySmall,
                color = NuvoraBrand.Sage.copy(alpha = 0.82f)
            )
        }
    }
}
