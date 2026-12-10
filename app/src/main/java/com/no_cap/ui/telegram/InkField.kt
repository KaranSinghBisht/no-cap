package com.no_cap.ui.telegram

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.no_cap.ui.common.loudPlate
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

@Composable
fun InkField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    val shape = if (secret) PasswordVisualTransformation() else VisualTransformation.None
    Column(modifier.fillMaxWidth()) {
        Text(label, style = GroupsStyle.labelStyle())
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = GroupsStyle.bodyStyle(),
            singleLine = true,
            visualTransformation = shape,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            cursorBrush = SolidColor(NoCapColors.ink),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = GroupsStyle.tight)
                .heightIn(min = NoCapDimens.touch)
                .loudPlate(radius = NoCapDimens.innerRadius, shadow = NoCapDimens.shadowSmall)
                .padding(GroupsStyle.padding),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(hint, style = GroupsStyle.bodyStyle(), color = NoCapColors.inkSoft)
                    inner()
                }
            },
        )
    }
}
