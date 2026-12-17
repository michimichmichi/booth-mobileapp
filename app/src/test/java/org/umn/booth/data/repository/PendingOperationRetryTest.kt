package org.umn.booth.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingOperationRetryTest {
    @Test
    fun dropsOperationOnlyAtRetryLimit() {
        assertFalse(shouldDropPendingOperation(0))
        assertFalse(shouldDropPendingOperation(MAX_PENDING_OPERATION_ATTEMPTS - 1))
        assertTrue(shouldDropPendingOperation(MAX_PENDING_OPERATION_ATTEMPTS))
        assertTrue(shouldDropPendingOperation(MAX_PENDING_OPERATION_ATTEMPTS + 1))
    }
}
