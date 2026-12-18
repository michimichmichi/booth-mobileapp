package org.umn.booth.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class PendingOperationRetryTest {
    @Test
    fun retryWarningStartsAtConfiguredLimit() {
        assertEquals(5, SYNC_RETRY_WARNING_ATTEMPTS)
    }
}
