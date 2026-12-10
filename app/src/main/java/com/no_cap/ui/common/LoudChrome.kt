package com.no_cap.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.no_cap.ui.common.motion.MotionMath
import com.no_cap.ui.common.motion.NO_LIVE_CALLS
import com.no_cap.ui.common.motion.animationsRemoved
import com.no_cap.ui.common.motion.motionSpring
import com.no_cap.ui.common.motion.popIn
import com.no_cap.ui.groups.LiveFeed
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import java.util.Locale

@Composable
fun LoudScreen(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().background(NoCapColors.ground).statusBarsPadding(),
        content = content,
    )
}

@Composable
fun Wordmark(subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = NoCapDimens.screenPad, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CapMark(
                Modifier.size(38.dp, 23.dp).graphicsLayer { rotationZ = -8f },
                fill = Color.White,
                strike = NoCapColors.highlight,
                halo = NoCapColors.ground,
            )
            Text("NO CAP", style = NoCapType.masthead)
        }
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = NoCapType.credit)
    }
}

@Composable
fun BackBar(label: String = "‹ Back", title: String = "", onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InkButton(label, onClick = onBack, filled = true)
        if (title.isNotBlank()) {
            Text(title, style = NoCapType.screenTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun LoudTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (selected) NoCapColors.ink else NoCapColors.text3
    Column(
        modifier
            .heightIn(min = NoCapDimens.touch)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val pill = if (selected) {
            Modifier.border(NoCapDimens.borderIn, NoCapColors.ink, RoundedCornerShape(15.dp)).background(NoCapColors.highlight, RoundedCornerShape(15.dp))
        } else {
            Modifier
        }
        Box(pill.size(58.dp, 30.dp), contentAlignment = Alignment.Center) { icon(color) }
        Text(label.uppercase(Locale.US), style = NoCapType.nav.copy(fontSize = 12.sp, color = color))
    }
}

@Composable
fun GroupsNavIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = Stroke(2.2.dp.toPx())
        val r = 2.dp.toPx()
        drawRoundRect(color, Offset(4.dp.toPx(), 4.dp.toPx()), Size(7.dp.toPx(), 7.dp.toPx()), CornerRadius(r, r), style = stroke)
        drawRoundRect(color, Offset(13.dp.toPx(), 4.dp.toPx()), Size(7.dp.toPx(), 7.dp.toPx()), CornerRadius(r, r), style = stroke)
        drawRoundRect(color, Offset(4.dp.toPx(), 13.dp.toPx()), Size(7.dp.toPx(), 7.dp.toPx()), CornerRadius(r, r), style = stroke)
        drawLine(color, Offset(13.dp.toPx(), 16.5.dp.toPx()), Offset(20.dp.toPx(), 16.5.dp.toPx()), 2.2.dp.toPx())
    }
}

@Composable
fun WalletNavIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = Stroke(2.2.dp.toPx())
        drawRoundRect(color, Offset(4.dp.toPx(), 7.dp.toPx()), Size(16.dp.toPx(), 12.dp.toPx()), CornerRadius(3.dp.toPx(), 3.dp.toPx()), style = stroke)
        drawLine(color, Offset(6.dp.toPx(), 7.dp.toPx()), Offset(6.dp.toPx(), 5.dp.toPx()), 2.2.dp.toPx())
        drawLine(color, Offset(6.dp.toPx(), 5.dp.toPx()), Offset(17.dp.toPx(), 5.dp.toPx()), 2.2.dp.toPx())
        drawLine(color, Offset(17.dp.toPx(), 5.dp.toPx()), Offset(17.dp.toPx(), 8.dp.toPx()), 2.2.dp.toPx())
        drawLine(color, Offset(16.dp.toPx(), 13.dp.toPx()), Offset(18.dp.toPx(), 13.dp.toPx()), 2.2.dp.toPx())
    }
}

@Composable
fun SampleBanner(text: String) {
    val progress = motionSpring("banner", 0)
    Text(
        text,
        style = NoCapType.name.copy(color = NoCapColors.ink),
        modifier = Modifier.fillMaxWidth().popIn(progress).loudPlate(
            radius = NoCapDimens.rowRadius,
            shadow = NoCapDimens.shadowSmall,
            fill = NoCapColors.highlight,
        ).padding(horizontal = 14.dp, vertical = 12.dp),
    )
}

@Composable
fun LiveStrip(feed: LiveFeed) {
    when (feed) {
        LiveFeed.Off -> Unit
        LiveFeed.Quiet -> TickerBar(NO_LIVE_CALLS, moving = false)
        is LiveFeed.Lines -> TickerBar(feed.lines.joinToString("    ·    "), moving = true)
    }
}

@Composable
private fun TickerBar(text: String, moving: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(28.dp).background(NoCapColors.highlight).drawBehind {
            val bar = NoCapDimens.border.toPx()
            drawRect(NoCapColors.ink, size = Size(size.width, bar))
            drawRect(NoCapColors.ink, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.zIndex(1f).background(NoCapColors.highlight).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(7.dp).background(NoCapColors.ink, CircleShape))
            Text("LIVE", style = NoCapType.eyebrow.copy(color = NoCapColors.ink))
        }
        val removed = animationsRemoved()
        Box(Modifier.weight(1f).clipToBounds()) {
            if (moving && !removed) {
                Marquee(text)
            } else {
                Text(text, style = NoCapType.eyebrow.copy(color = NoCapColors.ink), maxLines = 1, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

@Composable
private fun Marquee(text: String) {
    val shift by rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(MotionMath.TICKER_MS, easing = LinearEasing)),
    )
    val chunk = "$text     "
    Row(Modifier.graphicsLayer { translationX = -shift * size.width / 2f }) {
        Text(chunk, style = NoCapType.eyebrow.copy(color = NoCapColors.ink), maxLines = 1, softWrap = false)
        Text(chunk, style = NoCapType.eyebrow.copy(color = NoCapColors.ink), maxLines = 1, softWrap = false)
    }
}
