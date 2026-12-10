package com.no_cap.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.no_cap.core.verdict.Verdict

/** E2 "Loud". Light only: Cap Blue ground, white cards, ink borders. */
object NoCapColors {
    val ground = Color(0xFF2B45FF)
    val surface = Color(0xFFFFFFFF)
    val surface2 = Color(0xFFF2F0E8)
    val ink = Color(0xFF0D0D12)
    val text2 = Color(0xFF33333F)
    val text3 = Color(0xFF55555F)
    val onGround = Color(0xFFFFFFFF)
    val highlight = Color(0xFFFFE14D)
    val loss = Color(0xFFC8301F)
    val lossBg = Color(0xFFFFE3DF)
    val gain = Color(0xFF066B43)
    val gainBg = Color(0xFFC9F5DD)
    val capFill = Color(0xFFFF5A47)
    val midFill = Color(0xFFFFB020)
    val noCapFill = Color(0xFF2BD67B)
    val fewFill = Color(0xFFD9DBE3)
    val grid = Color(0xFFC9C9D4)
    val chartArea = Color(0x1F2B45FF)
    val accentSoft = Color(0xFFDDE3FF)
    val seam = Color(0x8C0D0D12)

    val paper = surface
    val desk = surface2
    val inkSoft = text3
    val red = loss
    val redInk = loss
    val green = gain
    val greenInk = gain
    val rule = grid
    val ruleFaint = grid

    fun verdictFill(verdict: Verdict): Color = when (verdict) {
        Verdict.CAP -> capFill
        Verdict.MID -> midFill
        Verdict.NO_CAP -> noCapFill
        Verdict.TOO_FEW -> fewFill
    }

    /** Ink on every sticker. The old grade ink was a notebook color. */
    fun verdictInk(verdict: Verdict): Color = ink
}

val loudScheme = lightColorScheme(
    primary = NoCapColors.ground,
    onPrimary = NoCapColors.onGround,
    primaryContainer = NoCapColors.highlight,
    onPrimaryContainer = NoCapColors.ink,
    secondary = NoCapColors.ink,
    onSecondary = NoCapColors.surface,
    secondaryContainer = NoCapColors.surface2,
    onSecondaryContainer = NoCapColors.ink,
    tertiary = NoCapColors.gain,
    onTertiary = NoCapColors.surface,
    background = NoCapColors.ground,
    onBackground = NoCapColors.onGround,
    surface = NoCapColors.surface,
    onSurface = NoCapColors.ink,
    surfaceVariant = NoCapColors.surface2,
    onSurfaceVariant = NoCapColors.text2,
    surfaceTint = NoCapColors.ground,
    error = NoCapColors.loss,
    onError = NoCapColors.surface,
    errorContainer = NoCapColors.lossBg,
    onErrorContainer = NoCapColors.loss,
    outline = NoCapColors.ink,
    outlineVariant = NoCapColors.grid,
    scrim = Color(0x940D0D12),
    surfaceBright = NoCapColors.surface,
    surfaceDim = NoCapColors.surface2,
    surfaceContainerLowest = NoCapColors.surface,
    surfaceContainerLow = NoCapColors.surface,
    surfaceContainer = NoCapColors.surface,
    surfaceContainerHigh = NoCapColors.surface2,
    surfaceContainerHighest = NoCapColors.surface2,
)
