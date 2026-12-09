package com.tripperwipper.app.protocol.ktm

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-CBC/NoPadding + SHA-512 key-derivation for KTM Gen-3 BCCU BLE protocol.
 */
object KtmBccuCrypto {

    private val random = SecureRandom()

    fun aes(input: ByteArray, key: ByteArray, iv: ByteArray, encrypt: Boolean): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(
            if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            IvParameterSpec(iv)
        )
        return cipher.doFinal(input)
    }

    fun frame(data: ByteArray): ByteArray {
        val padLen = 16 - (data.size % 16)
        val total = data.size + 16 + padLen
        val out = ByteArray(total)
        val prefix = ByteArray(16)
        random.nextBytes(prefix)
        System.arraycopy(prefix, 0, out, 0, 16)
        System.arraycopy(data, 0, out, 16, data.size)
        val fillStart = 16 + data.size
        val fillLen = total - 1 - fillStart
        if (fillLen > 0) {
            val fill = ByteArray(fillLen)
            random.nextBytes(fill)
            System.arraycopy(fill, 0, out, fillStart, fillLen)
        }
        out[total - 1] = padLen.toByte()
        return out
    }

    fun unframe(data: ByteArray): ByteArray {
        if (data.isEmpty()) return data
        val padLen = data[data.size - 1].toInt() and 0xFF
        if (data.size <= 16) return ByteArray(0)
        val body = data.copyOfRange(16, data.size)
        val end = (body.size - padLen).coerceAtLeast(0)
        return body.copyOfRange(0, end)
    }

    fun encryptData(payload: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        aes(frame(payload), key, iv, true)

    fun decryptData(message: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        unframe(aes(message, key, iv, false))

    fun encryptControl(payload16: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        aes(payload16, key, iv, true)

    fun decryptControl(message: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        aes(message, key, iv, false)

    fun buildControlMessage(command: Int): ByteArray {
        val msg = ByteArray(16)
        random.nextBytes(msg)
        msg[2] = 0xFF.toByte()
        msg[4] = command.toByte()
        msg[6] = 0x01
        return msg
    }

    fun computeTempIvAndSecret(m1: ByteArray, m2: ByteArray): Pair<ByteArray, ByteArray> {
        val tempIv = ByteArray(16)
        val tempSecret = ByteArray(16)
        for (i in 0 until 8) {
            tempIv[i] = m1[8 + i]
            tempIv[8 + i] = m2[i]
            tempSecret[i] = m2[8 + i]
            tempSecret[8 + i] = m1[i]
        }
        return tempIv to tempSecret
    }

    fun buildMirrored(decryptedChallenge: ByteArray): ByteArray {
        val tail = decryptedChallenge.copyOfRange(8, 16)
        val out = ByteArray(16)
        for (i in 0 until 8) {
            out[i] = tail[i]
            out[15 - i] = tail[i]
        }
        return out
    }

    fun deriveSessionKeys(
        decryptedChallenge: ByteArray,
        mirrored: ByteArray,
        tempIv: ByteArray,
        tempSecret: ByteArray
    ): List<ByteArray> {
        val base = listOf(decryptedChallenge, mirrored, tempIv, tempSecret)
        val keys = mutableListOf<ByteArray>()
        val sha512 = MessageDigest.getInstance("SHA-512")
        for (rot in 0 until 4) {
            sha512.reset()
            for (i in 0 until 4) {
                sha512.update(base[(rot + i) % 4])
            }
            val digest = sha512.digest()
            for (chunk in 0 until 4) {
                keys.add(digest.copyOfRange(chunk * 16, (chunk + 1) * 16))
            }
        }
        return keys
    }
}
