package com.no_cap.ui.receipt

import androidx.activity.ComponentActivity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.BuildConfig
import com.no_cap.MainViewModel
import com.no_cap.data.receipt.HttpReceiptApi
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import com.no_cap.ui.wallet.WalletViewModel
import com.no_cap.ui.wallet.sessionAddress
import com.no_cap.ui.wallet.stamping
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun ReceiptAction(draft: ReceiptDraft, modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current) {
        ReceiptPanel(ReceiptUi.Idle, signedIn = true, browserNote = null, onStamp = {}, onView = {}, modifier = modifier)
        return
    }
    val walletModel: WalletViewModel = viewModel()
    val mainModel: MainViewModel = viewModel()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val flow = remember(context) { receiptFlow(context) }
    var ui by remember(draft.kind, draft.groupId) { mutableStateOf<ReceiptUi>(ReceiptUi.Idle) }
    val busy = remember(draft.kind, draft.groupId) { mutableStateOf(false) }
    var browserNote by remember(draft.kind, draft.groupId) { mutableStateOf<String?>(null) }
    val current by rememberUpdatedState(draft)
    val scope = rememberCoroutineScope()
    val you by walletModel.ui.collectAsStateWithLifecycle()
    LaunchedEffect(draft.kind, draft.groupId, draft.calls, draft.inUsd, draft.outUsd) {
        if (!busy.value) ui = flow.load(draft)
    }
    ReceiptPanel(
        ui = ui,
        signedIn = sessionAddress(you.phase) != null,
        browserNote = browserNote,
        onStamp = {
            browserNote = null
            scope.launchStamp(flow, { current }, activity, walletModel, mainModel, busy) { ui = it }
        },
        onView = { url -> browserNote = if (openExplorer(context, url)) null else ReceiptCopy.NO_BROWSER },
        modifier = modifier,
    )
}

private fun receiptFlow(context: Context): ReceiptFlow {
    val store = NoCapStore(LocalStore.open(context.applicationContext))
    return ReceiptFlow(store, ReceiptMachine(HttpReceiptApi(BuildConfig.API_BASE)))
}

private fun CoroutineScope.launchStamp(
    flow: ReceiptFlow,
    latest: () -> ReceiptDraft,
    activity: ComponentActivity,
    wallet: WalletViewModel,
    main: MainViewModel,
    busy: MutableState<Boolean>,
    onUi: (ReceiptUi) -> Unit,
) {
    if (busy.value) return
    busy.value = true
    val tapped = latest()
    launch {
        var shown: ReceiptUi = ReceiptUi.Idle
        try {
            flow.signAndStamp(
                draft = tapped,
                token = wallet::sessionToken,
                signIn = { wallet.signInNow(activity, main.wallet) },
                signer = main.wallet.stamping(activity),
                acceptSave = wallet::receiptsKept,
                onUi = {
                    shown = it
                    onUi(it)
                },
            )
            val finished = shown
            if (finished is ReceiptUi.Failed && finished.message == ReceiptCopy.SIGN_IN_AGAIN) wallet.dropSession()
            val now = latest()
            if (finished is ReceiptUi.Done && !tapped.sameNumbers(now)) onUi(flow.load(now))
        } finally {
            busy.value = false
        }
    }
}
