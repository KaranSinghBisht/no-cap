package com.no_cap

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.alerts.AlertIntent
import com.no_cap.alerts.OpenedAlert
import com.no_cap.telegramtest.DebugTelegramPage
import com.no_cap.telegramtest.DebugTelegramTab
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.ui.call.CallScreen
import com.no_cap.ui.groups.GroupDetailScreen
import com.no_cap.ui.groups.GroupRow
import com.no_cap.ui.groups.GroupsScreen
import com.no_cap.ui.groups.GroupsUi
import com.no_cap.ui.groups.GroupsViewModel
import com.no_cap.ui.groups.RowStatus
import com.no_cap.ui.telegram.TelegramLoginScreen
import com.no_cap.ui.telegram.TelegramPage
import com.no_cap.ui.telegram.TelegramPickScreen
import com.no_cap.ui.telegram.TelegramUi
import com.no_cap.ui.common.GroupsNavIcon
import com.no_cap.ui.common.LoudTab
import com.no_cap.ui.common.WalletNavIcon
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapTheme
import com.no_cap.ui.wallet.WalletTab
import com.no_cap.ui.wallet.WalletViewModel
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {
    private val openedAlert = mutableStateOf<OpenedAlert?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val white = NoCapColors.surface.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(white, white),
        )
        openedAlert.value = AlertIntent.read(intent)

        setContent {
            NoCapTheme {
                val viewModel: MainViewModel = viewModel()
                val walletModel: WalletViewModel = viewModel()
                val you by walletModel.ui.collectAsStateWithLifecycle()
                val opened by openedAlert

                var tab by rememberSaveable { mutableStateOf(Tab.Groups) }
                LaunchedEffect(opened) {
                    if (opened != null) tab = Tab.Groups
                }
                val shown = if (!BuildConfig.DEBUG && tab == Tab.Telegram) Tab.Groups else tab
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = NoCapColors.ground,
                    contentColor = NoCapColors.ink,
                    bottomBar = { TabBar(shown) { tab = it } },
                ) { innerPadding ->
                    val body = Modifier.padding(innerPadding)
                    when (shown) {
                        Tab.Groups -> GroupsTab(body, opened, ::dismissAlert)
                        Tab.Wallet -> WalletTab(
                            you = you,
                            onSignIn = { walletModel.signIn(this@MainActivity, viewModel.wallet) },
                            onDisconnect = {
                                viewModel.disconnect()
                                walletModel.onDisconnected()
                            },
                            onGrade = walletModel::grade,
                            onSession = walletModel::loadSeekerOnce,
                            modifier = body,
                        )
                        Tab.Telegram -> if (BuildConfig.DEBUG) DebugTelegramPage(body)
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

private enum class Tab { Groups, Wallet, Telegram }

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(NoCapColors.surface)
            .drawBehind {
                val y = 1.5.dp.toPx()
                drawLine(NoCapColors.ink, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
            }
            .navigationBarsPadding()
            .height(NoCapDimens.nav),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoudTab("Groups", selected == Tab.Groups, { onSelect(Tab.Groups) }, { GroupsNavIcon(it) }, Modifier.weight(1f))
        LoudTab("Wallet", selected == Tab.Wallet, { onSelect(Tab.Wallet) }, { WalletNavIcon(it) }, Modifier.weight(1f))
        if (BuildConfig.DEBUG) DebugTelegramTab(selected == Tab.Telegram) { onSelect(Tab.Telegram) }
    }
}

@Composable
private fun GroupsTab(modifier: Modifier, opened: OpenedAlert?, onDismissAlert: () -> Unit) {
    val groups: GroupsViewModel = viewModel()
    val ui by groups.ui.collectAsStateWithLifecycle()
    var callKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = ui.selected
    val row = ui.rows.firstOrNull { it.group.id == selected }
    val report = (row?.status as? RowStatus.Done)?.report
    val call = report?.calls?.firstOrNull { selected != null && callKeyOf(selected, it) == callKey }
    val telegramOpen = ui.telegram.page != TelegramPage.Closed
    SideEffect {
        if (callKey != null && callKeyGroup(callKey) != selected) callKey = null
    }
    BackHandler(enabled = opened != null || report != null || telegramOpen) {
        when {
            opened != null -> onDismissAlert()
            telegramOpen -> groups.closeTelegram()
            call != null -> callKey = null
            else -> groups.open(null)
        }
    }
    when {
        opened != null -> CallScreen(opened.call, opened.groupTitle, opened.rule, false, onDismissAlert, modifier)
        telegramOpen -> TelegramFlow(ui.telegram, groups, modifier)
        else -> GroupPages(ui, groups, call, report, row, callKey, modifier) { callKey = it }
    }
}

@Composable
private fun GroupPages(
    ui: GroupsUi,
    groups: GroupsViewModel,
    call: CallReport?,
    report: GroupReport?,
    row: GroupRow?,
    callKey: String?,
    modifier: Modifier,
    onCallKey: (String?) -> Unit,
) {
    when {
        call != null && report != null -> CallScreen(
            call = call,
            groupTitle = report.group.title,
            rule = report.rule,
            canOpenPost = false,
            onBack = { onCallKey(null) },
            modifier = modifier,
            verdict = report.verdict,
        )
        report != null && row != null -> GroupDetailScreen(
            report,
            onBack = { groups.open(null) },
            onOpenCall = { onCallKey(callKeyOf(report.group.id, it)) },
            modifier = modifier,
            yours = row.yours,
        )
        else -> GroupsScreen(
            ui,
            onOpen = groups::open,
            onRetry = groups::retry,
            onReload = groups::start,
            onAlerts = groups::setAlerts,
            onAlertsRefused = groups::alertsRefused,
            onCheckNow = groups::checkAlertsNow,
            onConnect = groups::connectTelegram,
            onDisconnect = groups::disconnectTelegram,
            onPickGroups = groups::openGroupPicker,
            onRefreshLive = groups::refreshLive,
            modifier = modifier,
        )
    }
}

@Composable
private fun TelegramFlow(telegram: TelegramUi, groups: GroupsViewModel, modifier: Modifier) {
    when (telegram.page) {
        TelegramPage.Login -> TelegramLoginScreen(
            screen = telegram.login,
            error = telegram.loginError,
            onPhone = groups::submitPhone,
            onCode = groups::submitCode,
            onPassword = groups::submitPassword,
            onBack = groups::closeTelegram,
            modifier = modifier,
        )
        TelegramPage.Pick -> TelegramPickScreen(
            groups = telegram.catalog,
            query = telegram.query,
            picked = telegram.picked,
            loading = telegram.groupsLoading,
            error = telegram.groupsError,
            atLimit = telegram.atLimit,
            onQuery = groups::setGroupQuery,
            onToggle = groups::toggleGroup,
            onRetry = groups::reloadTelegramGroups,
            onBack = groups::closeTelegram,
            modifier = modifier,
        )
        TelegramPage.Closed -> Unit
    }
}

private fun callKeyOf(groupId: Long, call: CallReport) = "$groupId:${call.mint}:${call.postedAt.toEpochMilli()}"

private fun callKeyGroup(key: String?) = key?.substringBefore(':')?.toLongOrNull()

