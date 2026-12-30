package com.bjendaik.smartkey.autounlock

import kotlin.math.roundToInt

/**
 * Moving-average RSSI filter with spike clamping to reduce pocket/environment noise.
 */
class RssiFilter(windowSize: Int = 4) {
    private val samples = ArrayDeque<Int>()
    private var maxWindow: Int = windowSize.coerceIn(1, 10)

    fun setWindowSize(newSize: Int) {
        maxWindow = newSize.coerceIn(1, 10)
        while (samples.size > maxWindow) samples.removeFirst()
    }

    fun push(rawRssi: Int): Int {
        val clamped = rawRssi.coerceIn(-115, -20)
        val damped = if (samples.size >= 2) {
            val avg = samples.average()
            val delta = clamped - avg
            when {
                delta > 18.0 -> (avg + 12.0).roundToInt()
                delta < -18.0 -> (avg - 12.0).roundToInt()
                else -> clamped
            }
        } else {
            clamped
        }
        samples.addLast(damped)
        while (samples.size > maxWindow) samples.removeFirst()
        return average() ?: damped
    }

    fun average(): Int? = if (samples.isEmpty()) null else samples.average().roundToInt()

    fun reset() = samples.clear()
}
