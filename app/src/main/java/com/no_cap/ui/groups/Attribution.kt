package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

/** On every screen with prices: CoinGecko's credit, as its attribution guide words it, and ours on the verdicts. */
@Composable
fun AttributionFooter(modifier: Modifier = Modifier, onDark: Boolean = true) {
    val uri = LocalUriHandler.current
    val color = if (onDark) NoCapColors.onGround else NoCapColors.text3
    Column(
        modifier.fillMaxWidth().padding(vertical = GroupsStyle.tight),
        verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Data provided by CoinGecko",
            style = GroupsStyle.creditStyle().copy(textDecoration = TextDecoration.Underline),
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .defaultMinSize(minHeight = NoCapDimens.touch)
                .wrapContentHeight(Alignment.CenterVertically)
                .clickable { uri.openUri("https://www.coingecko.com") },
        )
        Text("On-chain data provided by GeckoTerminal", style = GroupsStyle.creditStyle(), color = color, textAlign = TextAlign.Center)
        Text("Verdict by No Cap", style = GroupsStyle.creditStyle(), color = color, textAlign = TextAlign.Center)
    }
}
