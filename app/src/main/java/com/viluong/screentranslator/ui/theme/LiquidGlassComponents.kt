package com.viluong.screentranslator.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * White & Blue-Violet Liquid Glass Backdrop:
 * Crisp luminous white canvas infused with soft azure-indigo and violet-lavender
 * light orbs behind translucent frosted white glass cards.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF3F6FF),
                        Color(0xFFEEF2FF)
                    )
                )
            )
    ) {
        val orbModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(95.dp)
        } else {
            Modifier
        }

        // Top-left azure-indigo liquid glow
        Box(
            modifier = Modifier
                .offset(x = (-70).dp, y = (-50).dp)
                .size(290.dp)
                .then(orbModifier)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4D60A5FA),
                            Color(0x1F6366F1),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Mid-right violet-lavender liquid orb
        Box(
            modifier = Modifier
                .offset(x = 180.dp, y = 240.dp)
                .size(310.dp)
                .then(orbModifier)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x478B5CF6),
                            Color(0x1A6366F1),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Bottom-left soft blue-cyan refraction orb
        Box(
            modifier = Modifier
                .offset(x = (-40).dp, y = 560.dp)
                .size(270.dp)
                .then(orbModifier)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4038BDF8),
                            Color(0x146366F1),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        content()
    }
}

/**
 * White & Blue-Violet Translucent Liquid Glass Card:
 * Frosted crystal white surface with soft indigo-violet tint,
 * luminous white top specular rim, and subtle refraction border.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val glassFill = Brush.linearGradient(
        colors = if (highlighted) {
            listOf(
                Color(0xEBFFFFFF),
                Color(0xCCE0E7FF),
                Color(0xB8EDE9FE)
            )
        } else {
            listOf(
                Color(0xE6FFFFFF),
                Color(0xBFF5F7FF),
                Color(0xB2EEF2FF)
            )
        },
        start = Offset(0f, 0f),
        end = Offset(900f, 900f)
    )

    val glassRim = Brush.linearGradient(
        colors = if (highlighted) {
            listOf(
                Color(0xFFFFFFFF),
                Color(0x996366F1),
                Color(0x668B5CF6)
            )
        } else {
            listOf(
                Color(0xFFFFFFFF),
                Color(0x80A5B4FC),
                Color(0x4D818CF8)
            )
        },
        start = Offset(0f, 0f),
        end = Offset(700f, 700f)
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(glassFill, shape)
            .border(BorderStroke(1.dp, glassRim), shape)
            .drawBehind {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xCCFFFFFF),
                            Color.Transparent
                        )
                    ),
                    start = Offset(cornerRadius.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - cornerRadius.toPx(), 1.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            },
        color = Color.Transparent,
        shape = shape
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}
