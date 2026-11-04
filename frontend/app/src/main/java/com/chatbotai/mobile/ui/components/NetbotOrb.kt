package com.chatbotai.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.ui.theme.Emerald
import com.chatbotai.mobile.ui.theme.LimeGlow

/**
 * The NETBOT mark: a lit sphere built from layered radial gradients so it stays
 * crisp at every size and in both themes.
 */
@Composable
fun NetbotOrb(
    modifier: Modifier = Modifier,
    size: Dp = 126.dp,
) {
    Canvas(modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val sphereRadius = radius * 0.84f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Emerald.copy(alpha = 0.30f),
                    Emerald.copy(alpha = 0.10f),
                    Color.Transparent,
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFD8FA93),
                    Color(0xFF9BE38C),
                    Color(0xFF33BE90),
                    Color(0xFF0E8C6C),
                    Color(0xFF0A5B49),
                ),
                center = Offset(
                    x = center.x - sphereRadius * 0.34f,
                    y = center.y - sphereRadius * 0.42f,
                ),
                radius = sphereRadius * 1.45f,
            ),
            radius = sphereRadius,
            center = center,
        )

        val highlightCenter = Offset(
            x = center.x - sphereRadius * 0.32f,
            y = center.y - sphereRadius * 0.44f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LimeGlow.copy(alpha = 0.95f), Color.Transparent),
                center = highlightCenter,
                radius = sphereRadius * 0.55f,
            ),
            radius = sphereRadius * 0.55f,
            center = highlightCenter,
        )
    }
}
