package com.no_cap.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

/** Plain white page. The debug Telegram screen still uses this. */
@Composable
fun PaperSheet(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.fillMaxSize().background(NoCapColors.surface).padding(NoCapDimens.screenPad),
        content = content,
    )
}
