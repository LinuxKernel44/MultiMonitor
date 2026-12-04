package app.multimonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.RoundedRectangle

/** Backdrop to refract, or null when the classic (flat) rendering is active. */
val LocalGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/** Page background (a natural scene painted in code); in glass mode it also records the layer that glass cards refract. */
@Composable
fun GlassScaffold(liquid: Boolean, dark: Boolean, scene: Scene, content: @Composable BoxScope.() -> Unit) {
    val bg = Modifier.fillMaxSize().drawBehind { drawScene(scene, dark) }
    if (liquid) {
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.layerBackdrop(backdrop).then(bg))
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) { Box(Modifier.fillMaxSize(), content = content) }
        }
    } else {
        Box(bg, content = content)
    }
}

/** A card: Liquid Glass (refraction + blur) when enabled, a flat Material surface otherwise. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    tint: Color = Color.Unspecified,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = LocalGlassBackdrop.current
    val dark = MaterialTheme.colorScheme.background.red < 0.5f
    if (backdrop != null) {
        Box(
            modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedRectangle(corner) },
                effects = {
                    vibrancy()
                    blur(6f.dp.toPx())
                    lens(14f.dp.toPx(), 28f.dp.toPx())
                },
                onDrawSurface = {
                    drawRect(if (dark) Color(0x22FFFFFF) else Color(0x66FFFFFF))
                    if (tint != Color.Unspecified) drawRect(tint.copy(alpha = 0.18f))
                },
            ),
            content = content,
        )
    } else {
        val shape = RoundedCornerShape(corner.coerceAtMost(16.dp))
        Box(
            modifier.clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (dark) 0.55f else 0.9f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape),
            content = content,
        )
    }
}
