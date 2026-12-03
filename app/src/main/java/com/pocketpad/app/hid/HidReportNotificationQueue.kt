package com.pocketpad.app.hid

/**
 * Single-peer notification queue state machine. BLE transport calls may complete
 * quickly or fail; the queue reserves before submission and only completes the
 * matching peer's in-flight report.
 *
 * Methods are synchronized so callbacks and the main-thread sender cannot corrupt
 * the same report state even if a platform callback arrives on another thread.
 */
class HidReportNotificationQueue {
    private var inFlight: ByteArray? = null
    private var inFlightPeer: String? = null
    private var lastDelivered: ByteArray? = null
    private var lastDeliveredPeer: String? = null

    @Synchronized
    fun reserve(report: ByteArray, peer: String): ByteArray? {
        require(peer.isNotBlank()) { "Peer address must not be blank" }
        if (inFlight != null) return null
        if (lastDeliveredPeer == peer && lastDelivered?.contentEquals(report) == true) {
            return null
        }
        val snapshot = report.copyOf()
        inFlight = snapshot
        inFlightPeer = peer
        return snapshot.copyOf()
    }

    /** Returns the sent report only when the callback matches the current peer. */
    @Synchronized
    fun complete(peer: String, success: Boolean): ByteArray? {
        if (inFlight == null || inFlightPeer != peer) return null
        val completed = inFlight?.copyOf()
        inFlight = null
        inFlightPeer = null
        if (success && completed != null) {
            lastDelivered = completed.copyOf()
            lastDeliveredPeer = peer
        }
        return completed
    }

    /** Release a rejected submission, which will not receive onNotificationSent. */
    @Synchronized
    fun reject(peer: String, report: ByteArray) {
        if (inFlightPeer == peer && inFlight?.contentEquals(report) == true) {
            inFlight = null
            inFlightPeer = null
        }
    }

    @Synchronized
    fun reset() {
        inFlight = null
        inFlightPeer = null
        lastDelivered = null
        lastDeliveredPeer = null
    }

    @Synchronized
    fun hasInFlightReport(): Boolean = inFlight != null
}
