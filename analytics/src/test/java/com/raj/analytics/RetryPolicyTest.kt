package com.raj.analytics

import com.google.common.truth.Truth.assertThat
import com.raj.analytics.internal.scheduler.RetryPolicy
import org.junit.Test

class RetryPolicyTest {

    @Test fun `delays are bounded`() {
        repeat(20) { attempt ->
            val d = RetryPolicy.nextDelayMs(attempt)
            assertThat(d).isAtLeast(1_000L)
            assertThat(d).isAtMost(60 * 60_000L)
        }
    }

    @Test fun `exhausted after MAX_ATTEMPTS`() {
        assertThat(RetryPolicy.isExhausted(RetryPolicy.MAX_ATTEMPTS - 1)).isFalse()
        assertThat(RetryPolicy.isExhausted(RetryPolicy.MAX_ATTEMPTS)).isTrue()
    }
}