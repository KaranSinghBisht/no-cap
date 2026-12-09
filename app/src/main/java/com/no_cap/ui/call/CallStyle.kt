package com.no_cap.ui.call

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.no_cap.ui.groups.GroupsStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ChartSizes(
    val height: Dp,
    val line: Dp,
    val frame: Dp,
    val dashOn: Dp,
    val dashOff: Dp,
    val entry: Dp,
    val horizon: Dp,
    val peak: Dp,
    val yAxis: Dp,
    val xAxis: Dp,
    val inset: Dp,
    val labelGap: Dp,
)

data class ChartColors(
    val line: Color,
    val post: Color,
    val entry: Color,
    val horizon: Color,
    val peak: Color,
    val grid: Color,
    val label: Color,
)

/** Colours, sizes, and type for the call page. The screen reads this and nothing else visual. */
object CallStyle {
    val padding = GroupsStyle.padding
    val gap = GroupsStyle.gap
    val sectionGap = GroupsStyle.padding

    val sizes = ChartSizes(
        height = 240.dp,
        line = 2.dp,
        frame = 1.dp,
        dashOn = 6.dp,
        dashOff = 4.dp,
        entry = 5.dp,
        horizon = 3.5.dp,
        peak = 5.dp,
        yAxis = 84.dp,
        xAxis = 32.dp,
        inset = 8.dp,
        labelGap = 4.dp,
    )

    private val postFormat = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US)

    /** English weekday and month, in [zone]. "Tue Dec 8, 2:20 PM". */
    fun postTime(at: Instant, zone: ZoneId = ZoneId.systemDefault()): String = postFormat.withZone(zone).format(at)

    @Composable fun titleStyle(): TextStyle = MaterialTheme.typography.headlineSmall

    @Composable fun bodyStyle(): TextStyle = MaterialTheme.typography.bodyMedium

    @Composable fun smallStyle(): TextStyle = MaterialTheme.typography.bodySmall

    @Composable fun labelStyle(): TextStyle = MaterialTheme.typography.labelSmall

    @Composable fun buttonStyle(): TextStyle = MaterialTheme.typography.labelLarge

    @Composable fun textColor(): Color = MaterialTheme.colorScheme.onSurface

    @Composable fun mutedColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable fun errorColor(): Color = MaterialTheme.colorScheme.error

    @Composable fun progressColor(): Color = MaterialTheme.colorScheme.primary

    @Composable fun filledButtonColors(): ButtonColors = ButtonDefaults.buttonColors()

    @Composable fun backButtonColors(): ButtonColors = ButtonDefaults.outlinedButtonColors()

    @Composable
    fun chartColors(): ChartColors = ChartColors(
        line = MaterialTheme.colorScheme.primary,
        post = MaterialTheme.colorScheme.outline,
        entry = MaterialTheme.colorScheme.primary,
        horizon = MaterialTheme.colorScheme.secondary,
        peak = MaterialTheme.colorScheme.tertiary,
        grid = MaterialTheme.colorScheme.outlineVariant,
        label = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
