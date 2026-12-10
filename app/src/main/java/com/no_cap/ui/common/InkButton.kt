package com.no_cap.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import java.util.Locale

@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    underlined: Boolean = false,
) {
    val fill = when {
        !enabled -> NoCapColors.surface2
        filled -> NoCapColors.highlight
        else -> NoCapColors.surface
    }
    val style = NoCapType.button.copy(
        textDecoration = if (underlined) TextDecoration.Underline else null,
        color = if (enabled) NoCapColors.ink else NoCapColors.text3,
    )
    Box(
        modifier
            .heightIn(min = NoCapDimens.button)
            .loudPlate(radius = NoCapDimens.buttonRadius, shadow = NoCapDimens.shadowSmall, fill = fill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(Locale.US), style = style, textAlign = TextAlign.Center)
    }
}
