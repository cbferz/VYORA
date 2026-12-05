package com.vyora.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import androidx.compose.runtime.compositionLocalOf

private val GlassBackdropLocal = compositionLocalOf<com.kyant.backdrop.backdrops.LayerBackdrop?> { null }

@Composable
fun VYORAGlassRoot(content: @Composable BoxScope.() -> Unit) {
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .layerBackdrop(backdrop)
                .background(Color(0xFF09090E))
                .drawWithContent {
                    drawContent()
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFF6F4BC4).copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(size.width * 0.08f, size.height * 0.12f),
                            radius = size.width * 0.82f
                        ),
                        radius = size.width * 0.82f,
                        center = Offset(size.width * 0.08f, size.height * 0.12f)
                    )
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFF345D9C).copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.94f, size.height * 0.82f),
                            radius = size.width * 0.66f
                        ),
                        radius = size.width * 0.66f,
                        center = Offset(size.width * 0.94f, size.height * 0.82f)
                    )
                }
        )
        androidx.compose.runtime.CompositionLocalProvider(GlassBackdropLocal provides backdrop) {
            content()
        }
    }
}

@Composable
fun VYORAGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = GlassBackdropLocal.current
    val glassModifier = if (backdrop == null) {
        Modifier.background(Color(0xFF201B2B).copy(alpha = 0.94f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
    } else {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                blur(8.dp.toPx())
                lens(
                    refractionHeight = 12.dp.toPx(),
                    refractionAmount = 20.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = true
                )
            },
            onDrawSurface = {
                drawRect(Color.White.copy(alpha = 0.085f))
            }
        ).border(
            1.dp,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.035f))
            ),
            shape
        )
    }
    Box(modifier.then(glassModifier), content = content)
}
