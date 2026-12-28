package com.juanluishg.suuntohealthsync.data

import java.time.Instant

data class SuuntoStepBucket(
    val start: Instant,
    val end: Instant,
    val count: Long,
    val version: Long,
    val recordId: String = "suunto_steps_${start.toEpochMilli()}_${end.toEpochMilli()}"
)
