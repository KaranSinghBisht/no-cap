package com.no_cap.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Always the paper report card, including when the phone is in dark mode. */
@Composable
fun NoCapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = paperScheme,
        typography = Typography,
        content = content,
    )
}
