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
 * Atmospheric Liquid Glass Canvas:
 * Deep obsidian-indigo sky with refracted cyan/emerald/violet liquid light orbs
 * behind translucent glass panels.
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
                        Color(0xFF060B18),
                        Color(0xFF0B162C),
                        Color(0xFF071122)
                    )
                )
            )
    ) {
        val orbModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(90.dp)
        } else {
            Modifier
        }

        // Top-left cyan liquid orb
        Box(
            modifier = Modifier
                .offset(x = (-60).dp, y = (-40).dp)
                .size(280.dp)
                .then(orbModifier)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x6638BDF8),
                            Color(0x180284C7),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Mid-right violet-teal refraction orb
        Box(
            modifier = Modifier
                .offset(x = 180.dp, y = 260.dp)
                .size(300.dp)
                .then(orbModifier)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4D818CF8),
                            Color(0x1A34D399),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Bottom-left emerald orb
        Box(
            modifier = Modifier
                .offset(x = (-40).dp, y = 580.dp)
                .size(260.dp)
                .then(orbModifier)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4010B981),
                            Color(0x1406B6D4),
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
 * Translucent Liquid Glass Card with multi-stop glass fill,
 * specular top-left border highlight, and soft inner top sheen.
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
                Color(0x3D38BDF8),
                Color(0x1EFFFFFF),
                Color(0x140F172A)
            )
        } else {
            listOf(
                Color(0x28FFFFFF),
                Color(0x14FFFFFF),
                Color(0x1A0F172A)
            )
        },
        start = Offset(0f, 0f),
        end = Offset(900f, 900f)
    )

    val glassRim = Brush.linearGradient(
        colors = if (highlighted) {
            listOf(
                Color(0x99BAE6FD),
                Color(0x4D38BDF8),
                Color(0x22FFFFFF)
            )
        } else {
            listOf(
                Color(0x73FFFFFF),
                Color(0x26FFFFFF),
                Color(0x1438BDF8)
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
                // Subtle top specular highlight band simulating curved liquid glass refraction
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x55FFFFFF),
                            Color.Transparent
                        )
                    ),
                    start = Offset(cornerRadius.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - cornerRadius.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
            },
        color = Color.Transparent,
        shape = shape
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}
