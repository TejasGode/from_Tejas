package com.pocketpad.app.hid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GattReadResponseChunkerTest {
    @Test
    fun defaultAttMtuProducesTwentyTwoByteReadResponses() {
        val value = ByteArray(283) { it.toByte() }
        val first = GattReadResponseChunker.chunk(value, 0, 23)
        val second = GattReadResponseChunker.chunk(value, 22, 23)
        assertEquals(22, first.size)
        assertEquals(22, second.size)
        assertArrayEquals(value.copyOfRange(0, 22), first)
        assertArrayEquals(value.copyOfRange(22, 44), second)
    }

    @Test
    fun negotiatedMtuControlsReadBlobChunkSize() {
        val value = ByteArray(283) { it.toByte() }
        val chunk = GattReadResponseChunker.chunk(value, 0, 185)
        assertEquals(184, chunk.size)
        assertArrayEquals(value.copyOfRange(0, 184), chunk)
    }

    @Test
    fun finalChunkIsShortAndOffsetAtEndReturnsEmpty() {
        val value = ByteArray(25) { it.toByte() }
        assertArrayEquals(value.copyOfRange(22, 25), GattReadResponseChunker.chunk(value, 22, 23))
        assertEquals(0, GattReadResponseChunker.chunk(value, 25, 23).size)
    }

    @Test
    fun invalidOffsetIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GattReadResponseChunker.chunk(byteArrayOf(1, 2), 3, 23)
        }
    }
}
