package com.no_cap.ui.telegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.BackBar
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors

@Composable
fun TelegramLoginScreen(
    screen: LoginScreen,
    error: String?,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LoudScreen(modifier) {
        BackBar(onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        ) {
            LoudCard { LoginBody(screen, error, onPhone, onCode, onPassword) }
        }
    }
}

@Composable
private fun LoginBody(
    screen: LoginScreen,
    error: String?,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
) {
    when (screen) {
        LoginScreen.Starting -> {
            Text("Connecting to Telegram", style = GroupsStyle.nameStyle())
            CircularProgressIndicator(color = NoCapColors.ink)
        }
        LoginScreen.Phone -> SecretStep(PHONE_HINT, "+1", "Send code", KeyboardType.Phone, false, onPhone)
        is LoginScreen.Code -> CodeStep(screen.how, onCode)
        is LoginScreen.Password -> PasswordStep(screen.hint, onPassword)
        LoginScreen.Ready -> Text("Connected", style = GroupsStyle.nameStyle())
        is LoginScreen.Finish -> Text(screen.message, style = GroupsStyle.bodyStyle())
        LoginScreen.SignedOut -> Text("Signed out", style = GroupsStyle.bodyStyle())
        is LoginScreen.Failed -> Text(screen.message, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
    }
    error?.let { Text(it, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle()) }
}

@Composable
private fun CodeStep(how: String, onCode: (String) -> Unit) {
    Text(CODE_LEAD, style = GroupsStyle.bodyStyle())
    if (how.isNotBlank()) Text(how, style = GroupsStyle.smallStyle())
    SecretStep("Code", "Code", "Check code", KeyboardType.Text, false, onCode)
}

@Composable
private fun PasswordStep(hint: String, onPassword: (String) -> Unit) {
    Text("Two-step password", style = GroupsStyle.nameStyle())
    if (hint.isNotBlank()) Text("Hint: $hint", style = GroupsStyle.smallStyle())
    SecretStep("Password", "Password", "Unlock", KeyboardType.Password, true, onPassword)
}

@Composable
private fun SecretStep(
    label: String,
    hint: String,
    button: String,
    keyboard: KeyboardType,
    secret: Boolean,
    onSubmit: (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    InkField(
        value = value,
        onValueChange = { value = it },
        label = label,
        hint = hint,
        secret = secret,
        keyboard = keyboard,
        onDone = { submit(value, onSubmit) { value = "" } },
        modifier = Modifier.fillMaxWidth(),
    )
    InkButton(
        button,
        onClick = { submit(value, onSubmit) { value = "" } },
        enabled = value.isNotBlank(),
        modifier = Modifier.padding(top = GroupsStyle.gap).fillMaxWidth(),
    )
}

private fun submit(value: String, onSubmit: (String) -> Unit, clear: () -> Unit) {
    val typed = value.trim()
    if (typed.isEmpty()) return
    clear()
    onSubmit(typed)
}
