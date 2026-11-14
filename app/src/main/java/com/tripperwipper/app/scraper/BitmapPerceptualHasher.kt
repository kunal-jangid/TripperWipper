package com.tripperwipper.app.scraper

import android.graphics.Bitmap

object BitmapPerceptualHasher {

    fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val luminance = IntArray(9 * 8)
        for (y in 0 until 8) {
            for (x in 0 until 9) {
                val pixel = scaled.getPixel(x, y)
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha < 32) {
                    luminance[y * 9 + x] = 0
                } else {
                    val r = (pixel ushr 16) and 0xFF
                    val g = (pixel ushr 8) and 0xFF
                    val b = pixel and 0xFF
                    luminance[y * 9 + x] = (r * 299 + g * 587 + b * 114) / 1000
                }
            }
        }
        return computeDHashFromLuminance9x8(luminance)
    }

    fun computeDHashFromLuminance9x8(luminanceGrid9x8: IntArray): Long {
        require(luminanceGrid9x8.size == 72) { "Expected 9x8 = 72 luminance values" }
        var hash = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminanceGrid9x8[y * 9 + x]
                val right = luminanceGrid9x8[y * 9 + x + 1]
                if (left > right) {
                    hash = hash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        return hash
    }

    fun hammingDistance(hashA: Long, hashB: Long): Int =
        java.lang.Long.bitCount(hashA xor hashB)
}
