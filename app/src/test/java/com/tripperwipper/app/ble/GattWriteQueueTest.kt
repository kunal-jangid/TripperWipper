package com.tripperwipper.app.ble

import com.tripperwipper.app.protocol.TripperPacketAssembler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GattWriteQueueTest {

    @Test
    fun `serializes 20-byte writes and waits for onWriteCompleted before sending next packet`() = runTest {
        val sentOrder = mutableListOf<Byte>()
        lateinit var queue: GattWriteQueue

        queue = GattWriteQueue(
            scope = backgroundScope,
            writeTimeoutMs = 1000L
        ) { packet ->
            sentOrder.add(packet[0])
            backgroundScope.launch {
                delay(50L)
                queue.onCharacteristicWriteCompleted(0)
            }
            true
        }

        queue.enqueue(TripperPacketAssembler.handshakeResume()) // 0x21
        queue.enqueue(TripperPacketAssembler.pingFw())          // 0x03

        advanceTimeBy(10L)
        // First packet sent immediately, second blocked awaiting ack
        assertEquals(listOf(0x21.toByte()), sentOrder)

        advanceTimeBy(60L)
        // After 50ms ack, second packet is written
        assertEquals(listOf(0x21.toByte(), 0x03.toByte()), sentOrder)
    }
}
