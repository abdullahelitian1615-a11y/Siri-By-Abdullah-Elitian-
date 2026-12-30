package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassBorderAccent
import com.example.ui.theme.GlassBorderBottom
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.GlassFillActive
import com.example.ui.theme.GlassFillCard
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidViolet

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val fillBrush = if (highlighted) {
        Brush.linearGradient(
            colors = listOf(GlassFillActive, Color(0x22A77BFF), GlassFillSubtle)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0x24FFFFFF), GlassFillCard, Color(0x10FFFFFF))
        )
    }
    val borderBrush = if (highlighted) {
        Brush.linearGradient(listOf(GlassBorderAccent, LiquidViolet.copy(alpha = 0.45f)))
    } else {
        Brush.linearGradient(listOf(GlassBorderTop, GlassBorderBottom))
    }

    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush, shape)
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(clickableMod)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    accent: Color = LiquidCyan,
    active: Boolean = false,
    cornerRadius: Dp = 999.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bg = if (active) {
        Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), LiquidViolet.copy(alpha = 0.22f)))
    } else {
        Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x10FFFFFF)))
    }
    val stroke = if (active) accent.copy(alpha = 0.72f) else GlassBorderTop.copy(alpha = 0.26f)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, stroke, shape)
            .padding(contentPadding),
        content = content
    )
}
