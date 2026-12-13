package dev.shephard.player.ui.glass.bgeffect

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.skydoves.cloudy.cloudy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import kotlin.math.floor

@Composable
fun BgEffectBackground(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    dynamicBackground: Boolean = true,
    effectBackground: Boolean = true,
    isFullSize: Boolean = false,
    surface: Color = Color.Transparent,
    alpha: () -> Float = { 1f },
    content: @Composable (BoxScope.() -> Unit),
) {
    val shaderSupported = remember { isRuntimeShaderSupported() }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !shaderSupported) {
        val colors = if (isDarkTheme) listOf(Color(0xFF092C27), Color(0xFF102C37), Color(0xFF10151B))
            else listOf(Color(0xFFC8F2D8), Color(0xFFCEEAF4), Color(0xFFE6F6DF))
        Box(modifier = modifier) {
            // Keep the fallback blur scoped to the gradient; foreground UI stays crisp.
            Box(Modifier.fillMaxSize().cloudy(radius = 48)) {
                Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(colors)))
            }
            content()
        }
        return
    }

    Box(modifier = modifier) {
        val painter = remember { BgEffectPainter() }
        val preset = remember(isDarkTheme) { BgEffectConfig.get(isDarkTheme) }

        val colorStage = remember { Animatable(0f) }

        LaunchedEffect(dynamicBackground, preset) {
            if (!dynamicBackground) return@LaunchedEffect
            val animatesColors =
                preset.colors1 !== preset.colors2 || preset.colors2 !== preset.colors3
            if (!animatesColors) return@LaunchedEffect

            var targetStage = floor(colorStage.value) + 1f
            while (isActive) {
                delay((preset.colorInterpPeriod * 500).toLong())
                colorStage.animateTo(
                    targetValue = targetStage,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 35f),
                )
                targetStage += 1f
            }
        }

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .bgEffectDraw(
                    painter = painter,
                    preset = preset,
                    isDarkTheme = isDarkTheme,
                    surface = surface,
                    effectBackground = effectBackground,
                    isFullSize = isFullSize,
                    playing = dynamicBackground,
                    colorStage = { colorStage.value },
                    alpha = alpha,
                ),
        )
        content()
    }
}
