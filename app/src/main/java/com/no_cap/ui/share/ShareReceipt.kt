package com.no_cap.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.CapMark
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun ShareReceiptCard(
    data: ShareCardData,
    tilt: Tilt,
    frozen: Boolean,
    modifier: Modifier = Modifier,
) {
    val shadow = ShareTiltMath.shadowOffsetDp(tilt, NoCapDimens.shadow.value)
    val (rotX, rotY) = ShareTiltMath.cardRotation(tilt)

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationX = rotX
                    rotationY = rotY
                    cameraDistance = 12f * density
                }
                .receiptPlate(shadowShiftX = shadow.first, shadowShiftY = shadow.second),
        ) {
            ShareReceiptBody(data, tilt, frozen)
            FoilSeal(
                tilt,
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 6.dp),
            )
            if (data.seekerHolder) SeekerSticker(Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun ShareReceiptBody(data: ShareCardData, tilt: Tilt, frozen: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(NoCapDimens.gap),
    ) {
        BrandRow()
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TitleBlock(data, Modifier.weight(1f))
            if (frozen) StaticVerdictStamp(data.verdict) else ShareVerdictStamp(data.verdict)
        }
        FoilStripe(tilt, Modifier.fillMaxWidth())
        Text(investLine(data), style = NoCapType.small)
        if (frozen) StaticHeroMoney(data.investedUsd, data.backUsd) else ShareHeroMoney(data.investedUsd, data.backUsd)
        if (frozen) StaticFillBars(shareBarsFor(data)) else ShareFillBars(data)
        TearDivider()
        Footer(data)
    }
}

/** The small print. It keeps clear of the seal, which sits over the receipt's lower right corner. */
@Composable
private fun Footer(data: ShareCardData) {
    Column(
        Modifier.fillMaxWidth().padding(end = SEAL_SIZE - 14.dp).heightIn(min = SEAL_SIZE - 34.dp),
        verticalArrangement = Arrangement.spacedBy(NoCapDimens.gap),
    ) {
        Text(data.period, style = NoCapType.small)
        Text("Prices: CoinGecko\nVerdict: No Cap", style = NoCapType.eyebrow)
        data.receipt?.let { SolanaReceipt(it) }
    }
}

@Composable
private fun BrandRow() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CapMark(Modifier.size(36.dp, 22.dp))
        Text(GroupsStyle.MASTHEAD, style = NoCapType.name)
    }
}

@Composable
private fun TitleBlock(data: ShareCardData, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        data.tag?.let { Text(it.uppercase(), style = NoCapType.eyebrow) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(data.title.uppercase(), style = NoCapType.heading, modifier = Modifier.weight(1f, fill = false))
            if (data.sample) Text("SAMPLE", style = NoCapType.chip, color = NoCapColors.ink)
        }
    }
}

@Composable
private fun TearDivider() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawBehind {
                val stroke = 2.dp.toPx()
                drawLine(
                    NoCapColors.ink,
                    Offset(0f, size.height / 2f),
                    Offset(size.width, size.height / 2f),
                    strokeWidth = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke * 3f, stroke * 2.5f)),
                )
            },
    )
}

@Composable
private fun SolanaReceipt(receipt: ShareReceipt) {
    val clusterNote = if (receipt.cluster.equals("devnet", ignoreCase = true)) " (devnet)" else ""
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("ON SOLANA", style = NoCapType.eyebrow)
        Text("${shortenSignature(receipt.signature)}$clusterNote", style = NoCapType.chip, color = NoCapColors.text2)
    }
}

@Composable
private fun SeekerSticker(modifier: Modifier = Modifier) {
    Text(
        "SEEKER",
        style = NoCapType.chip,
        color = NoCapColors.ink,
        modifier = modifier
            .offset(x = (-8).dp, y = 6.dp)
            .graphicsLayer { rotationZ = -7f }
            .background(NoCapColors.highlight, RoundedCornerShape(4.dp))
            .border(NoCapDimens.borderIn, NoCapColors.ink, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}