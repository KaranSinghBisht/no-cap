package com.no_cap.ui.call

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType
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
    val ring: Dp,
    val ringStroke: Dp,
    val yAxis: Dp,
    val xAxis: Dp,
    val inset: Dp,
    val labelGap: Dp,
    val noteLane: Dp,
)

data class ChartColors(
    val line: Color,
    val post: Color,
    val entry: Color,
    val horizon: Color,
    val peak: Color,
    val grid: Color,
    val label: Color,
    val area: Color,
)

/** Colours, sizes, and type for the call page. The screen reads this and nothing else visual. */
object CallStyle {
    val padding = GroupsStyle.padding
    val gap = GroupsStyle.gap
    val sectionGap = GroupsStyle.gap
    val rowRule = 1.dp
    val tableRule = 1.5.dp
    val rowHeight = 40.dp

    const val QUIZ = "POP QUIZ"
    const val WORKING = "Show your working."
    const val POST_NOTE = "the post (you in, 1 min later)"

    val sizes = ChartSizes(
        height = 268.dp,
        line = 2.4.dp,
        frame = 1.dp,
        dashOn = 6.dp,
        dashOff = 4.dp,
        entry = 5.dp,
        horizon = 3.5.dp,
        peak = 6.dp,
        ring = 8.dp,
        ringStroke = 2.4.dp,
        yAxis = 72.dp,
        xAxis = 22.dp,
        inset = 6.dp,
        labelGap = 4.dp,
        noteLane = 32.dp,
    )

    private val postFormat = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US)

    /** English weekday and month, in [zone]. "Tue Dec 8, 2:20 PM". */
    fun postTime(at: Instant, zone: ZoneId = ZoneId.systemDefault()): String = postFormat.withZone(zone).format(at)

    @Composable fun titleStyle(): TextStyle = NoCapType.callTitle
    @Composable fun bodyStyle(): TextStyle = NoCapType.body
    @Composable fun italicStyle(): TextStyle = NoCapType.italic
    @Composable fun smallStyle(): TextStyle = NoCapType.small
    @Composable fun labelStyle(): TextStyle = NoCapType.label
    @Composable fun buttonStyle(): TextStyle = NoCapType.button
    @Composable fun noteStyle(): TextStyle = NoCapType.eyebrow
    @Composable fun handStyle(): TextStyle = NoCapType.small

    @Composable fun textColor(): Color = NoCapColors.ink
    @Composable fun mutedColor(): Color = NoCapColors.inkSoft
    @Composable fun errorColor(): Color = NoCapColors.redInk
    @Composable fun penColor(): Color = NoCapColors.redInk
    @Composable fun progressColor(): Color = NoCapColors.ink

    @Composable fun filledButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = NoCapColors.ink,
        contentColor = NoCapColors.paper,
    )

    @Composable fun backButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = NoCapColors.paper,
        contentColor = NoCapColors.ink,
    )

    @Composable
    fun chartColors(): ChartColors = ChartColors(
        line = NoCapColors.ground,
        post = NoCapColors.loss,
        entry = NoCapColors.loss,
        horizon = NoCapColors.text3,
        peak = NoCapColors.gain,
        grid = NoCapColors.grid,
        label = NoCapColors.text3,
        area = NoCapColors.chartArea,
    )
}
