package com.tripperwipper.app.ble

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

class GattWriteQueue(
    scope: CoroutineScope,
    private val writeTimeoutMs: Long = 1000L,
    private val writeAction: suspend (ByteArray) -> Boolean
) {
    private val channel = Channel<ByteArray>(capacity = 32)
    private val pendingAck = AtomicReference<CompletableDeferred<Int>?>(null)

    @Volatile
    var lastWriteTimestampMs: Long = 0L
        private set

    init {
        scope.launch {
            for (packet in channel) {
                val ack = CompletableDeferred<Int>()
                pendingAck.set(ack)
                val initiated = writeAction(packet)
                if (initiated) {
                    withTimeoutOrNull(writeTimeoutMs) {
                        ack.await()
                    }
                    lastWriteTimestampMs = System.currentTimeMillis()
                }
                pendingAck.set(null)
            }
        }
    }

    fun enqueue(packet20: ByteArray) {
        if (packet20.size == 20) {
            channel.trySend(packet20)
        }
    }

    fun onCharacteristicWriteCompleted(status: Int) {
        pendingAck.getAndSet(null)?.complete(status)
    }

    fun clear() {
        while (channel.tryReceive().isSuccess) {
            // drain
        }
        pendingAck.getAndSet(null)?.cancel()
    }
}
