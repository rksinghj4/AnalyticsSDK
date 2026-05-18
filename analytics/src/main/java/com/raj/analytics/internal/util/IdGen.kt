package com.raj.analytics.internal.util

import java.util.UUID

internal object IdGen {
    fun newEventId(): String = UUID.randomUUID().toString()
    fun newSessionId(): String = UUID.randomUUID().toString()
    fun newAnonymousId(): String = UUID.randomUUID().toString()
}