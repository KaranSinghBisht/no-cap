package com.no_cap.ui.telegram

import com.no_cap.data.api.ApiError
import com.no_cap.telegram.SourceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginScreenTest {
    @Test fun everyLoginStateMapsWithoutThePhoneNumber() {
        assertEquals(LoginScreen.Starting, toLoginScreen(SourceState.Starting))
        assertEquals(LoginScreen.Phone, toLoginScreen(SourceState.NeedsPhone))
        val code = toLoginScreen(SourceState.NeedsCode("+19995550100", "sms, 5 digits"))
        assertEquals(LoginScreen.Code("sms, 5 digits"), code)
        assertEquals("Telegram sent a code to your Telegram app", CODE_LEAD)
        assertFalse(code.toString().contains("19995550100"))
        assertEquals(LoginScreen.Password("pet"), toLoginScreen(SourceState.NeedsPassword("pet")))
        assertEquals(LoginScreen.Ready, toLoginScreen(SourceState.Ready))
        listOf("email login", "creating the account", "Telegram Premium", "login from another device").forEach { step ->
            assertEquals(LoginScreen.Finish(FINISH_IN_TELEGRAM), toLoginScreen(SourceState.FinishInTelegram(step)))
        }
        assertEquals("Finish this step in the Telegram app first", FINISH_IN_TELEGRAM)
        assertEquals(LoginScreen.SignedOut, toLoginScreen(SourceState.SignedOut))
        assertEquals(LoginScreen.Failed("Setup failed"), toLoginScreen(SourceState.Failed("Setup failed")))
        val leaked = toLoginScreen(SourceState.Failed("see +19995550100"))
        assertFalse(leaked.toString().contains("19995550100"))
        assertEquals(LoginScreen.Failed("Wrong code."), toLoginScreen(SourceState.Failed("PHONE_CODE_INVALID")))
    }

    @Test fun everyLoginErrorIsAPlainSentence() {
        assertEquals("Wrong code.", plainTelegramError("PHONE_CODE_INVALID"))
        assertEquals("That code has expired.", plainTelegramError("PHONE_CODE_EXPIRED"))
        assertEquals("Enter the code Telegram sent.", plainTelegramError("PHONE_CODE_EMPTY"))
        assertEquals("Wrong password.", plainTelegramError("PASSWORD_HASH_INVALID"))
        assertEquals(
            "That phone number doesn't look right. Include the country code.",
            plainTelegramError("PHONE_NUMBER_INVALID"),
        )
        assertEquals("Telegram won't sign in this number.", plainTelegramError("PHONE_NUMBER_BANNED"))
        assertEquals("Telegram asks to wait before another code.", plainTelegramError("PHONE_NUMBER_FLOOD"))
        assertEquals("Telegram asks to wait 1 minutes", plainTelegramError("FLOOD_WAIT_1"))
        assertEquals("Telegram asks to wait 1 minutes", plainTelegramError("FLOOD_WAIT_60"))
        assertEquals("Telegram asks to wait 2 minutes", plainTelegramError("FLOOD_WAIT_61"))
        assertEquals("Telegram asks to wait 2 minutes", plainTelegramError("FLOOD_WAIT_90"))
        assertEquals("Telegram asks to wait 60 minutes", plainTelegramError("FLOOD_WAIT_3600"))
        assertEquals("Telegram couldn't do that. Try again.", plainTelegramError(""))
        assertEquals("Telegram couldn't do that. Try again.", plainTelegramError("call +19995550100"))
        assertEquals("Telegram asks to wait before trying again.", plainTelegramError("FLOOD"))
        assertEquals("Can't reach the server", failureText(ApiError.Offline()))
        assertEquals("Server not configured", failureText(ApiError.NotConfigured()))
    }

    @Test fun releaseUsesProductionServers() {
        assertFalse(telegramUseTestDc(debugBuild = false))
        assertTrue(telegramUseTestDc(debugBuild = true))
    }

    @Test fun connectedLineNamesTheAccount() {
        assertEquals("Telegram: connected as Ada. Disconnect", connectedLine("Ada"))
        assertEquals("Telegram: connected. Disconnect", connectedLine(""))
        assertEquals("Telegram: connected. Disconnect", connectedLine(" "))
    }
}
