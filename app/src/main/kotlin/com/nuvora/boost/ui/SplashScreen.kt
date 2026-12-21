package com.nuvora.boost.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvora.boost.R
import com.nuvora.boost.core.ui.theme.NuvoraTheme
import kotlinx.coroutines.delay

/**
 * Lightweight Splash Screen completing in ~280ms so cold-start stays fast on Helio G35 hardware.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val colors = NuvoraTheme.colors

    LaunchedEffect(Unit) {
        delay(280L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_nuvora_logo),
                contentDescription = "Nuvora Boost",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Nuvora Boost",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.primaryText,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Device Health • Safe Cleanup • Diagnostics",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryText
            )
        }
    }
}
