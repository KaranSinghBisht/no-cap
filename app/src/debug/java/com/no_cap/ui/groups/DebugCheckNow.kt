package com.no_cap.ui.groups

import androidx.compose.runtime.Composable
import com.no_cap.ui.common.InkButton

/** One immediate alert pass. Debug builds only. */
@Composable
fun DebugCheckNow(onCheckNow: () -> Unit) {
    InkButton("Check now", onClick = onCheckNow, filled = false)
}
