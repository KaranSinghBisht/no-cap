package com.no_cap.ui.groups

import androidx.compose.runtime.Composable

/** Release builds have no manual alert check. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DebugCheckNow(onCheckNow: () -> Unit) = Unit
