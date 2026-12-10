package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo

enum class TelegramPage { Closed, Login, Pick }

data class TelegramUi(
    val page: TelegramPage = TelegramPage.Closed,
    val connected: Boolean = false,
    val firstName: String = "",
    val login: LoginScreen = LoginScreen.Starting,
    val loginError: String? = null,
    val catalog: List<GroupInfo> = emptyList(),
    val groupsLoading: Boolean = false,
    val groupsError: String? = null,
    val query: String = "",
    val picked: List<Long> = emptyList(),
    val atLimit: Boolean = false,
    val publicQuery: String = "",
    val publicHit: GroupInfo? = null,
    val publicError: String? = null,
    val publicBusy: Boolean = false,
)
