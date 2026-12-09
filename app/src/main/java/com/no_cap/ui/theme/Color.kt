package com.no_cap.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.no_cap.core.verdict.Verdict

/** Report-card palette. Text reds, greens and oranges are darkened so small type clears 4.5:1 on paper. */
object NoCapColors {
    val paper = Color(0xFFF5EBD0)
    val desk = Color(0xFFE2D3AA)
    val ink = Color(0xFF1F2A44)
    val inkSoft = Color(0xFF56607A)
    val red = Color(0xFFD7263D)
    val redInk = Color(0xFFCC243A)
    val green = Color(0xFF1A8A4A)
    val greenInk = Color(0xFF177941)
    val orange = Color(0xFFD96F00)
    val orangeInk = Color(0xFFA55400)
    val rule = Color(0xFF9DB4CC)
    val ruleFaint = Color(0x669DB4CC)
    val sticky = Color(0xFFFFE680)
    val stickyInk = Color(0xFF3A3520)
    val tape = Color(0xAAFFFFFF)

    fun verdictInk(verdict: Verdict): Color = when (verdict) {
        Verdict.NO_CAP -> greenInk
        Verdict.MID -> orangeInk
        Verdict.CAP -> redInk
        Verdict.TOO_FEW -> inkSoft
    }
}

val paperScheme = lightColorScheme(
    primary = NoCapColors.ink,
    onPrimary = NoCapColors.paper,
    primaryContainer = NoCapColors.ink,
    onPrimaryContainer = NoCapColors.paper,
    inversePrimary = NoCapColors.paper,
    secondary = NoCapColors.inkSoft,
    onSecondary = NoCapColors.paper,
    secondaryContainer = NoCapColors.desk,
    onSecondaryContainer = NoCapColors.ink,
    tertiary = NoCapColors.greenInk,
    onTertiary = NoCapColors.paper,
    tertiaryContainer = NoCapColors.desk,
    onTertiaryContainer = NoCapColors.ink,
    background = NoCapColors.desk,
    onBackground = NoCapColors.ink,
    surface = NoCapColors.paper,
    onSurface = NoCapColors.ink,
    surfaceVariant = NoCapColors.desk,
    onSurfaceVariant = NoCapColors.inkSoft,
    surfaceTint = NoCapColors.ink,
    inverseSurface = NoCapColors.ink,
    inverseOnSurface = NoCapColors.paper,
    error = NoCapColors.redInk,
    onError = NoCapColors.paper,
    errorContainer = Color(0xFFF3D0D4),
    onErrorContainer = NoCapColors.redInk,
    outline = NoCapColors.ink,
    outlineVariant = NoCapColors.rule,
    scrim = Color(0x99000000),
    surfaceBright = NoCapColors.paper,
    surfaceDim = NoCapColors.desk,
    surfaceContainerLowest = NoCapColors.paper,
    surfaceContainerLow = NoCapColors.paper,
    surfaceContainer = NoCapColors.paper,
    surfaceContainerHigh = NoCapColors.desk,
    surfaceContainerHighest = NoCapColors.desk,
)
