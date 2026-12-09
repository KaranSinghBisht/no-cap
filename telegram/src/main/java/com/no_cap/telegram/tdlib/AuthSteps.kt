package com.no_cap.telegram.tdlib

import com.no_cap.telegram.SourceState
import org.drinkless.tdlib.TdApi

/** Maps each TDLib login step to what the app shows. Null means a passing step that changes nothing on screen. */
internal object AuthSteps {
    fun toState(step: TdApi.AuthorizationState): SourceState? = when (step) {
        is TdApi.AuthorizationStateWaitTdlibParameters -> SourceState.Starting
        is TdApi.AuthorizationStateWaitPhoneNumber -> SourceState.NeedsPhone
        is TdApi.AuthorizationStateWaitCode -> SourceState.NeedsCode(step.codeInfo.phoneNumber)
        is TdApi.AuthorizationStateWaitPassword -> SourceState.NeedsPassword(step.passwordHint)
        is TdApi.AuthorizationStateReady -> SourceState.Ready
        is TdApi.AuthorizationStateWaitEmailAddress,
        is TdApi.AuthorizationStateWaitEmailCode -> SourceState.FinishInTelegram("email login")
        is TdApi.AuthorizationStateWaitRegistration -> SourceState.FinishInTelegram("creating the account")
        is TdApi.AuthorizationStateWaitPremiumPurchase -> SourceState.FinishInTelegram("Telegram Premium")
        is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> SourceState.FinishInTelegram("login from another device")
        is TdApi.AuthorizationStateLoggingOut,
        is TdApi.AuthorizationStateClosing -> null
        is TdApi.AuthorizationStateClosed -> SourceState.SignedOut
        else -> SourceState.Failed("Telegram asked for a login step this version doesn't know")
    }
}
