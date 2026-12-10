package com.no_cap.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Always E2, including when the phone is in dark mode. */
@Composable
fun NoCapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = loudScheme,
        typography = Typography,
        content = content,
    )
}
