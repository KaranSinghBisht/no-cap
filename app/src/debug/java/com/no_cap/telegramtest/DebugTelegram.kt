package com.no_cap.telegramtest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType

/** The Telegram test tab. Compiled into debug builds only. */
@Composable
fun RowScope.DebugTelegramTab(selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {},
        label = { Text("Telegram test", style = NoCapType.button) },
        alwaysShowLabel = true,
        colors = NavigationBarItemDefaults.colors(
            selectedTextColor = NoCapColors.ink,
            unselectedTextColor = NoCapColors.inkSoft,
            indicatorColor = NoCapColors.desk,
        ),
    )
}

/** Milestone 1 only: the Telegram check on Telegram's test servers. Starts when tapped, never on launch. */
@Composable
fun DebugTelegramPage(modifier: Modifier = Modifier) {
    PaperSheet(modifier) {
        val telegram: TelegramTestViewModel = viewModel()
        val ui by telegram.ui.collectAsStateWithLifecycle()
        Column(Modifier.fillMaxSize()) {
            if (ui.tdlibVersion == null && ui.error == null) {
                InkButton("Start Telegram test", onClick = telegram::start, modifier = Modifier.padding(16.dp))
            } else {
                TelegramTestScreen(
                    ui,
                    telegram::submitPhone,
                    telegram::submitCode,
                    telegram::submitPassword,
                    telegram::loadGroups,
                    telegram::registerTestAccount,
                )
            }
        }
    }
}
