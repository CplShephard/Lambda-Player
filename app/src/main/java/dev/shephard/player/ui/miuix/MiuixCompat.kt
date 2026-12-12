// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2025-2026 InstallerX Revived contributors
@file:OptIn(ExperimentalFoundationApi::class)

package dev.shephard.player.ui.miuix

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import dev.shephard.player.ui.theme.miuixSheetCardColorDark
import dev.shephard.player.ui.theme.miuixSheetColorDark
import dev.shephard.player.ui.theme.miuixSheetColorLight
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import dev.shephard.player.ui.util.TrackOverlayForBack
import top.yukonga.miuix.kmp.nav.gesture.WindowNavigationEventBridge

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
annotation class ExperimentalMaterial3Api

@Stable
class MiuixColorScheme {
    private val c
        @Composable get() = MiuixTheme.colorScheme
    val primary: Color
        @Composable get() = c.primary
    val onPrimary: Color
        @Composable get() = c.onPrimary
    val secondary: Color
        @Composable get() = c.secondary
    val tertiary: Color
        @Composable get() = c.primaryVariant
    val background: Color
        @Composable get() = c.background
    val onBackground: Color
        @Composable get() = c.onBackground
    val surface: Color
        @Composable get() = c.surface
    val onSurface: Color
        @Composable get() = c.onSurface
    val onSecondary: Color
        @Composable get() = c.onSecondary
    val surfaceVariant: Color
        @Composable get() = c.surfaceVariant
    val onSurfaceVariant: Color
        @Composable get() = c.onSurfaceVariantSummary
    val surfaceContainer: Color
        @Composable get() = c.surfaceContainer
    val surfaceContainerLow: Color
        @Composable get() = c.surface
    val surfaceContainerHigh: Color
        @Composable get() = c.surfaceContainerHigh
    val surfaceContainerHighest: Color
        @Composable get() = c.surfaceContainerHighest
    val error: Color
        @Composable get() = c.error
    val onError: Color
        @Composable get() = c.onError
    val errorContainer: Color
        @Composable get() = c.errorContainer
    val onErrorContainer: Color
        @Composable get() = c.onErrorContainer
    val outline: Color
        @Composable get() = c.outline
    val outlineVariant: Color
        @Composable get() = c.dividerLine
    val scrim: Color
        @Composable get() = c.windowDimming
}

@Stable
class MiuixTypography {
    val displayMedium: TextStyle
        @Composable get() = MiuixTheme.textStyles.title1
    val headlineMedium: TextStyle
        @Composable get() = MiuixTheme.textStyles.title1
    val headlineSmall: TextStyle
        @Composable get() = MiuixTheme.textStyles.title2
    val titleLarge: TextStyle
        @Composable get() = MiuixTheme.textStyles.title2
    val titleMedium: TextStyle
        @Composable get() = MiuixTheme.textStyles.title3
    val titleSmall: TextStyle
        @Composable get() = MiuixTheme.textStyles.headline1
    val bodyLarge: TextStyle
        @Composable get() = MiuixTheme.textStyles.main
    val bodyMedium: TextStyle
        @Composable get() = MiuixTheme.textStyles.body1
    val bodySmall: TextStyle
        @Composable get() = MiuixTheme.textStyles.body2
    val labelLarge: TextStyle
        @Composable get() = MiuixTheme.textStyles.headline1
    val labelMedium: TextStyle
        @Composable get() = MiuixTheme.textStyles.body2
    val labelSmall: TextStyle
        @Composable get() = MiuixTheme.textStyles.footnote1
}

object MiuixAppTheme {
    val colorScheme = MiuixColorScheme()
    val typography = MiuixTypography()
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MiuixAppTheme.typography.bodyMedium,
    fontWeight: FontWeight? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) = top.yukonga.miuix.kmp.basic.Text(
    text = text,
    modifier = modifier,
    color = color,
    style = style,
    fontWeight = fontWeight,
    fontSize = fontSize,
    textAlign = textAlign,
    maxLines = maxLines,
    overflow = overflow,
)

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = top.yukonga.miuix.kmp.basic.Icon(
    imageVector = imageVector,
    contentDescription = contentDescription,
    modifier = modifier,
    tint = tint,
)

@Composable
fun Icon(
    painter: androidx.compose.ui.graphics.painter.Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = top.yukonga.miuix.kmp.basic.Icon(
    painter = painter,
    contentDescription = contentDescription,
    modifier = modifier,
    tint = tint,
)

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) = top.yukonga.miuix.kmp.basic.IconButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    content = content,
)

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    top.yukonga.miuix.kmp.basic.Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        content = content,
    )
}

class CardColors(val containerColor: Color)
object CardDefaults {
    @Composable fun cardColors(containerColor: Color = MiuixAppTheme.colorScheme.surfaceVariant) = CardColors(containerColor)
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    colors: CardColors = CardDefaults.cardColors(),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.containerColor)
            .padding(0.dp),
        content = content,
    )
}

class SliderColors
object SliderDefaults {
    @Composable fun colors(
        thumbColor: Color = Color.White,
        activeTrackColor: Color = MiuixAppTheme.colorScheme.primary,
        inactiveTrackColor: Color = MiuixAppTheme.colorScheme.onSurfaceVariant,
    ) = SliderColors()
}

@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    colors: SliderColors = SliderDefaults.colors(),
    onValueChangeFinished: (() -> Unit)? = null,
) = top.yukonga.miuix.kmp.basic.Slider(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    valueRange = valueRange,
    onValueChangeFinished = onValueChangeFinished,
    colors = top.yukonga.miuix.kmp.basic.SliderDefaults.sliderColors(
        thumbColor = Color.White,
        disabledThumbColor = Color.White.copy(alpha = 0.5f),
    ),
)

@Composable
fun Checkbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    top.yukonga.miuix.kmp.basic.Checkbox(
        state = androidx.compose.ui.state.ToggleableState(checked),
        onClick = if (onCheckedChange != null) { { onCheckedChange(!checked) } } else null,
        modifier = modifier,
        enabled = enabled,
        colors = top.yukonga.miuix.kmp.basic.CheckboxDefaults.checkboxColors()
    )
}

class SwitchColors internal constructor(
    internal val miuixColors: top.yukonga.miuix.kmp.basic.SwitchColors
)

object SwitchDefaults {
    /**
     * The real Miuix switch colors, exactly like the library's own
     * `SwitchDefaults.switchColors()`: white thumb in both states, blue
     * (primary) track when checked, gray (secondary) track when unchecked.
     * When dynamic/Monet colors are active the library resolves these from
     * the custom scheme, so the toggle follows the seed color too.
     */
    @Composable fun colors() = SwitchColors(
        top.yukonga.miuix.kmp.basic.SwitchDefaults.switchColors()
    )

    @Composable fun colors(
        checkedThumbColor: Color,
        checkedTrackColor: Color,
        uncheckedThumbColor: Color,
        uncheckedTrackColor: Color,
    ) = SwitchColors(
        top.yukonga.miuix.kmp.basic.SwitchDefaults.switchColors(
            checkedThumbColor = checkedThumbColor,
            checkedTrackColor = checkedTrackColor,
            uncheckedThumbColor = uncheckedThumbColor,
            uncheckedTrackColor = uncheckedTrackColor,
        )
    )
}

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    colors: SwitchColors = SwitchDefaults.colors(),
    enabled: Boolean = true,
) = top.yukonga.miuix.kmp.basic.Switch(
    checked = checked,
    onCheckedChange = onCheckedChange,
    modifier = modifier,
    colors = colors.miuixColors,
    enabled = enabled,
)

@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    singleLine: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(modifier) {
        label?.invoke()
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            textStyle = MiuixAppTheme.typography.bodyLarge.copy(color = MiuixAppTheme.colorScheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (isError) MiuixAppTheme.colorScheme.error.copy(alpha = 0.12f) else MiuixAppTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (value.isEmpty() && placeholder != null) placeholder()
                inner()
            }
        )
    }
}

@Composable
fun HorizontalDivider(
    modifier: Modifier = Modifier,
    color: Color = MiuixAppTheme.colorScheme.outlineVariant,
    thickness: Dp = 1.dp,
) = Box(modifier.fillMaxWidth().height(thickness).background(color))

@Composable
fun CircularProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = MiuixAppTheme.colorScheme.primary,
) = top.yukonga.miuix.kmp.basic.CircularProgressIndicator(modifier = modifier)

@Composable
fun FloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    containerColor: Color = MiuixAppTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
            .clip(shape)
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Button(onClick = onClick, modifier = modifier, content = content)

@Composable
fun MiuixDeleteConfirmationDialog(
    show: Boolean,
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String = "Delete",
    cancelText: String = "Cancel",
) {
    var visible by remember { mutableStateOf(show) }
    var confirmed by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(show) { if (show) visible = true else visible = false }
    TrackOverlayForBack(active = visible)
    WindowDialog(
        show = visible,
        onDismissRequest = { visible = false },
        onDismissFinished = {
            if (confirmed) { confirmed = false; onConfirm() } else onDismiss()
        },
        title = title,
        backgroundColor = MiuixAppTheme.colorScheme.surfaceVariant,
        content = {
            // Separate Android window: forward its predictive back gesture (see MiuixSpinnerRow).
            WindowNavigationEventBridge()
            Column {
                Text(
                    text = message,
                    color = MiuixTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    top.yukonga.miuix.kmp.basic.TextButton(
                        modifier = Modifier.weight(1f),
                        onClick = { visible = false },
                        text = cancelText
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    top.yukonga.miuix.kmp.basic.TextButton(
                        modifier = Modifier.weight(1f),
                        onClick = { confirmed = true; visible = false },
                        text = confirmText,
                        colors = ButtonDefaults.textButtonColors(
                            color = MiuixTheme.colorScheme.errorContainer,
                            textColor = MiuixTheme.colorScheme.error
                        )
                    )
                }
            }
        }
    )
}

/**
 * Generic confirm dialog backed by [top.yukonga.miuix.kmp.window.WindowDialog]
 * so it matches the OS-level liquid-glass surface used by
 * [MiuixDeleteConfirmationDialog] (rather than a plain Compose `Dialog`,
 * which renders with the default Material 3 look and breaks the visual
 * consistency in Miuix mode).
 *
 * The previous implementation used `androidx.compose.ui.window.Dialog`; that
 * is what made the cover / playlist delete confirmations look
 * like Material 3 popups while the track delete dialog (which goes through
 * [MiuixDeleteConfirmationDialog]) rendered as Miuix. Routing this overload
 * through `WindowDialog` fixes the inconsistency.
 */
@Composable
fun MiuixDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
    backgroundColor: Color = MiuixAppTheme.colorScheme.surfaceVariant,
) {
    // Wrap the imperative `onDismissRequest` callback in a `show` state so we
    // can drive the imperative `WindowDialog` API while keeping the existing
    // call sites unchanged.
    var show by remember { mutableStateOf(true) }
    TrackOverlayForBack(active = show)
    WindowDialog(
        show = show,
        onDismissRequest = { show = false },
        onDismissFinished = onDismissRequest,
        title = title,
        backgroundColor = backgroundColor,
        content = {
            // Separate Android window: forward its predictive back gesture (see MiuixSpinnerRow).
            WindowNavigationEventBridge()
            Column {
                Box(modifier = Modifier.padding(top = 12.dp)) {
                    text()
                }
                Box(modifier = Modifier.padding(top = 20.dp)) {
                    buttons()
                }
            }
        }
    )
}
