package com.no_cap.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    underlined: Boolean = false,
) {
    val colors = if (filled) filledInk() else outlinedInk()
    val style = if (underlined) NoCapType.button.copy(textDecoration = TextDecoration.Underline) else NoCapType.button
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = NoCapDimens.button),
        shape = RoundedCornerShape(NoCapDimens.corner),
        border = BorderStroke(NoCapDimens.stroke, NoCapColors.ink),
        colors = colors,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, style = style, color = if (filled) NoCapColors.paper else NoCapColors.ink, textAlign = TextAlign.Center)
    }
}

@Composable
private fun filledInk() = ButtonDefaults.buttonColors(
    containerColor = NoCapColors.ink,
    contentColor = NoCapColors.paper,
    disabledContainerColor = NoCapColors.ink.copy(alpha = 0.38f),
    disabledContentColor = NoCapColors.paper.copy(alpha = 0.7f),
)

@Composable
private fun outlinedInk() = ButtonDefaults.buttonColors(
    containerColor = NoCapColors.paper,
    contentColor = NoCapColors.ink,
    disabledContainerColor = NoCapColors.paper,
    disabledContentColor = NoCapColors.inkSoft,
)
