package com.no_cap

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.alerts.AlertIntent
import com.no_cap.alerts.OpenedAlert
import com.no_cap.telegramtest.TelegramTestScreen
import com.no_cap.telegramtest.TelegramTestViewModel
import com.no_cap.grading.CallReport
import com.no_cap.ui.call.CallScreen
import com.no_cap.ui.groups.GroupDetailScreen
import com.no_cap.ui.groups.GroupsScreen
import com.no_cap.ui.groups.GroupsViewModel
import com.no_cap.ui.groups.RowStatus
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapTheme
import com.no_cap.ui.theme.NoCapType
import com.no_cap.ui.wallet.WalletTab
import com.no_cap.ui.wallet.WalletViewModel
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {
    private val openedAlert = mutableStateOf<OpenedAlert?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val paper = NoCapColors.paper.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(paper, paper),
        )
        openedAlert.value = AlertIntent.read(intent)

        setContent {
            NoCapTheme {
                val viewModel: MainViewModel = viewModel()
                val walletModel: WalletViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val you by walletModel.ui.collectAsStateWithLifecycle()
                val opened by openedAlert

                var tab by rememberSaveable { mutableStateOf(Tab.Groups) }
                LaunchedEffect(opened) {
                    if (opened != null) tab = Tab.Groups
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = NoCapColors.desk,
                    contentColor = NoCapColors.ink,
                    bottomBar = { TabBar(tab) { tab = it } },
                ) { innerPadding ->
                    val body = Modifier.padding(innerPadding)
                    when (tab) {
                        Tab.Groups -> GroupsTab(body, opened, ::dismissAlert)
                        Tab.Wallet -> WalletTab(
                            wallet = state,
                            you = you,
                            onConnect = { viewModel.connect(this@MainActivity) },
                            onSignMessage = { viewModel.signMessage(this@MainActivity, "Hello from No Cap!") },
                            onSignIn = { walletModel.signIn(this@MainActivity, viewModel.wallet) },
                            onDisconnect = {
                                viewModel.disconnect()
                                walletModel.onDisconnected()
                            },
                            onGrade = walletModel::grade,
                            modifier = body,
                        )
                        Tab.Telegram -> PaperSheet(body) { TelegramTestSection(Modifier.fillMaxSize()) }
                    }
                }
                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val opened = AlertIntent.read(intent) ?: return
        openedAlert.value = opened
    }

    private fun dismissAlert() {
        openedAlert.value = null
        AlertIntent.clear(intent)
    }
}

private enum class Tab(val label: String) { Groups("Groups"), Wallet("Wallet"), Telegram("Telegram test") }

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = NoCapColors.paper, contentColor = NoCapColors.ink) {
        Tab.entries.filter { it != Tab.Telegram || BuildConfig.DEBUG }.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = {},
                label = { Text(tab.label, style = NoCapType.button) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedTextColor = NoCapColors.ink,
                    unselectedTextColor = NoCapColors.inkSoft,
                    indicatorColor = NoCapColors.desk,
                ),
            )
        }
    }
}

@Composable
private fun GroupsTab(modifier: Modifier, opened: OpenedAlert?, onDismissAlert: () -> Unit) {
    val groups: GroupsViewModel = viewModel()
    val ui by groups.ui.collectAsStateWithLifecycle()
    var callKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = ui.selected
    val report = (ui.rows.firstOrNull { it.group.id == selected }?.status as? RowStatus.Done)?.report
    val call = report?.calls?.firstOrNull { selected != null && callKeyOf(selected, it) == callKey }
    SideEffect {
        if (callKey != null && callKeyGroup(callKey) != selected) callKey = null
    }
    BackHandler(enabled = opened != null || report != null) {
        when {
            opened != null -> onDismissAlert()
            call != null -> callKey = null
            else -> groups.open(null)
        }
    }
    when {
        opened != null -> CallScreen(opened.call, opened.groupTitle, opened.rule, false, onDismissAlert, modifier)
        call != null -> CallScreen(
            call = call,
            groupTitle = report.group.title,
            rule = report.rule,
            canOpenPost = false,
            onBack = { callKey = null },
            modifier = modifier,
        )
        report != null -> GroupDetailScreen(
            report,
            onBack = { groups.open(null) },
            onOpenCall = { callKey = callKeyOf(report.group.id, it) },
            modifier = modifier,
        )
        else -> GroupsScreen(
            ui,
            onOpen = groups::open,
            onRetry = groups::retry,
            onReload = groups::start,
            onAlerts = groups::setAlerts,
            onAlertsRefused = groups::alertsRefused,
            onCheckNow = groups::checkAlertsNow,
            modifier = modifier,
        )
    }
}

private fun callKeyOf(groupId: Long, call: CallReport) = "$groupId:${call.mint}:${call.postedAt.toEpochMilli()}"

private fun callKeyGroup(key: String?) = key?.substringBefore(':')?.toLongOrNull()

/** Milestone 1 only: the Telegram check on Telegram's test servers. Starts when tapped, never on launch. */
@Composable
private fun TelegramTestSection(modifier: Modifier = Modifier) {
    val telegram: TelegramTestViewModel = viewModel()
    val ui by telegram.ui.collectAsStateWithLifecycle()
    Column(modifier) {
        if (ui.tdlibVersion == null && ui.error == null) {
            InkButton("Start Telegram test", onClick = telegram::start, modifier = Modifier.padding(16.dp))
        } else {
            TelegramTestScreen(ui, telegram::submitPhone, telegram::submitCode, telegram::submitPassword, telegram::loadGroups, telegram::registerTestAccount)
        }
    }
}

