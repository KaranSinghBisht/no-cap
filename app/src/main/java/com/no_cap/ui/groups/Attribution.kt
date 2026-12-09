package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/** On every screen with prices: CoinGecko's credit, as its attribution guide words it, and ours on the verdicts. */
@Composable
fun AttributionFooter(modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth().padding(GroupsStyle.padding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Data provided by CoinGecko",
            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable { uri.openUri("https://www.coingecko.com") },
        )
        Text("On-chain data provided by GeckoTerminal", style = MaterialTheme.typography.bodySmall)
        Text("Verdict by No Cap", style = MaterialTheme.typography.bodySmall)
    }
}
