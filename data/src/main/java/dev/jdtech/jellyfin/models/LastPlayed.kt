package dev.jdtech.jellyfin.models

import java.time.LocalDateTime
import java.time.ZoneOffset

fun LocalDateTime?.toEpochMs(): Long = this?.toInstant(ZoneOffset.UTC)?.toEpochMilli() ?: 0L
