package com.example.agriculture_management.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

internal data class FarmAppearance(
    val dark: Boolean,
    val background: Color,
    val glow: Color,
    val surface: Color,
    val surfaceTop: Color,
    val surfaceBottom: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val action: Color,
    val soft: Color,
    val border: Color
)

internal val LightFarmAppearance = FarmAppearance(
    dark = false,
    background = Color(0xFFF3F7EC),
    glow = Color(0xFFE8F2DD),
    surface = Color(0xFFF5FAF0),
    surfaceTop = Color(0xF4FFFFFF),
    surfaceBottom = Color(0xB8E9F3E3),
    text = Color(0xFF18221C),
    muted = Color(0xFF4E5E53),
    accent = Color(0xFF426F36),
    action = Color(0xFF4B803B),
    soft = Color(0xFFE8F1DE),
    border = Color(0xFFCCDCCD)
)

internal val DarkFarmAppearance = FarmAppearance(
    dark = true,
    background = Color(0xFF071E12),
    glow = Color(0xFF1C4322),
    surface = Color(0xFF11321D),
    surfaceTop = Color(0xE823542E),
    surfaceBottom = Color(0xD209321D),
    text = Color(0xFFF1FAF0),
    muted = Color(0xFFB7CCBA),
    accent = Color(0xFFB7EB80),
    action = Color(0xFF537E2D),
    soft = Color(0xFF20432B),
    border = Color(0xFF3A6043)
)

internal val LocalFarmAppearance = staticCompositionLocalOf { LightFarmAppearance }
internal val FarmColors: FarmAppearance
    @Composable get() = LocalFarmAppearance.current

internal fun Modifier.farmGlass(
    appearance: FarmAppearance,
    shape: Shape = RoundedCornerShape(19.dp),
    tint: Color? = null
): Modifier {
    val top = tint ?: appearance.surfaceTop
    return clip(shape)
        .background(Brush.verticalGradient(listOf(top, appearance.surfaceBottom)))
        .border(1.dp, appearance.border.copy(alpha = if (appearance.dark) .72f else .9f), shape)
}

@Composable
internal fun FarmAppearanceButton(dark: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.farmGlass(FarmColors, RoundedCornerShape(15.dp))
    ) {
        Icon(
            if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
            if (dark) "Bật giao diện sáng" else "Bật giao diện tối",
            tint = FarmColors.accent,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
internal fun FarmSystemBars(dark: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}
