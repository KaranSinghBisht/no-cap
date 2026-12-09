package com.no_cap.data.api

import kotlinx.serialization.Serializable

@Serializable
data class SampleLiveResponse(
    val group: SampleLiveGroupDto,
    val calls: List<SampleLiveCallDto>,
    val asOf: Long,
    val partial: Boolean = false,
)

@Serializable
data class SampleLiveGroupDto(val id: Long, val title: String, val rule: String)

@Serializable
data class SampleLiveCallDto(
    val mint: String,
    val symbol: String? = null,
    val name: String? = null,
    val pool: String,
    val calledAt: Long,
    val volumeUsd: Double,
)

/** `GET /v1/sample/live`. [partial] is true when the server stopped before it finished the hour. */
data class SampleLive(
    val group: SampleLiveGroup,
    val calls: List<SampleLiveCall>,
    val asOf: Long,
    val partial: Boolean,
)

data class SampleLiveGroup(val id: Long, val title: String, val rule: String)

data class SampleLiveCall(
    val mint: String,
    val symbol: String?,
    val name: String?,
    val pool: String,
    val calledAt: Long,
    val volumeUsd: Double,
)

fun SampleLiveResponse.toDomain() = SampleLive(
    group = SampleLiveGroup(group.id, group.title, group.rule),
    calls = calls.map { it.toDomain() },
    asOf = asOf,
    partial = partial,
)

private fun SampleLiveCallDto.toDomain() = SampleLiveCall(mint, symbol, name, pool, calledAt, volumeUsd)
