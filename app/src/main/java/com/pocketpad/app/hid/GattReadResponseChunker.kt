package com.pocketpad.app.hid

/** Splits a GATT attribute read into a single ATT Read/Read Blob response. */
object GattReadResponseChunker {
    fun chunk(value: ByteArray, offset: Int, mtu: Int): ByteArray {
        require(offset in 0..value.size) { "Read offset is outside the attribute value" }
        val maximumPayload = (mtu.coerceAtLeast(23) - 1).coerceAtLeast(1)
        val end = minOf(value.size, offset + maximumPayload)
        return value.copyOfRange(offset, end)
    }
}
