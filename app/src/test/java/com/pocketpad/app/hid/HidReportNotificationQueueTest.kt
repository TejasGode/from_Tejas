package com.pocketpad.app.hid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidReportNotificationQueueTest {
    @Test
    fun reservationHappensBeforeCompletionAndAllowsNextReport() {
        val queue = HidReportNotificationQueue()
        val first = byteArrayOf(1, 2, 3)

        assertArrayEquals(first, queue.reserve(first, "pc-a"))
        assertTrue(queue.hasInFlightReport())
        assertNull(queue.reserve(byteArrayOf(4), "pc-a"))

        assertArrayEquals(first, queue.complete("pc-a", success = true))
        assertFalse(queue.hasInFlightReport())

        val second = byteArrayOf(4, 5, 6)
        assertArrayEquals(second, queue.reserve(second, "pc-a"))
    }

    @Test
    fun alreadyDeliveredIdenticalStateIsNotSentAgain() {
        val queue = HidReportNotificationQueue()
        val report = byteArrayOf(0, 0, 8)
        assertArrayEquals(report, queue.reserve(report, "pc-a"))
        assertArrayEquals(report, queue.complete("pc-a", success = true))
        assertNull(queue.reserve(report, "pc-a"))
    }

    @Test
    fun rejectedSubmissionReleasesInFlightSlotForRetry() {
        val queue = HidReportNotificationQueue()
        val report = byteArrayOf(9, 8, 7)
        queue.reserve(report, "pc-a")
        queue.reject("pc-a", report)
        assertFalse(queue.hasInFlightReport())
        assertArrayEquals(report, queue.reserve(report, "pc-a"))
    }

    @Test
    fun failedNotificationCanBeRetried() {
        val queue = HidReportNotificationQueue()
        val report = byteArrayOf(2, 4, 6)
        queue.reserve(report, "pc-a")
        assertArrayEquals(report, queue.complete("pc-a", success = false))
        assertArrayEquals(report, queue.reserve(report, "pc-a"))
    }

    @Test
    fun callbackFromDifferentPeerCannotCompleteCurrentPeerReport() {
        val queue = HidReportNotificationQueue()
        val report = byteArrayOf(1, 1, 1)
        queue.reserve(report, "pc-a")
        assertNull(queue.complete("pc-b", success = true))
        assertTrue(queue.hasInFlightReport())
        assertArrayEquals(report, queue.complete("pc-a", success = true))
    }

    @Test
    fun resetClearsInFlightAndDuplicateSuppressionState() {
        val queue = HidReportNotificationQueue()
        val report = byteArrayOf(3, 3, 3)
        queue.reserve(report, "pc-a")
        queue.complete("pc-a", success = true)
        assertNull(queue.reserve(report, "pc-a"))
        queue.reset()
        assertFalse(queue.hasInFlightReport())
        assertArrayEquals(report, queue.reserve(report, "pc-a"))
    }

    @Test
    fun reservedReportIsCopiedFromCallerMemory() {
        val queue = HidReportNotificationQueue()
        val report = byteArrayOf(1, 2, 3)
        queue.reserve(report, "pc-a")
        report[0] = 99
        assertArrayEquals(byteArrayOf(1, 2, 3), queue.complete("pc-a", success = true))
    }
}
