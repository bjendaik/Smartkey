package com.bjendaik.smartkey.testing

import kotlinx.coroutines.delay

enum class SimulationScenario(val displayName: String) {
    APPROACH("Tiến lại gần xe"),
    WALK_AWAY("Rời xa xe"),
    BOUNDARY_JITTER("Dao động vùng biên"),
    DROP_AND_RECONNECT("Mất sóng & tự kết nối lại")
}

object SimulationScenarioRunner {
    suspend fun run(
        scenario: SimulationScenario,
        unlockThreshold: Int,
        lockThreshold: Int,
        onRssiStep: (Int?) -> Unit
    ) {
        when (scenario) {
            SimulationScenario.APPROACH -> {
                listOf(-94, -88, -81, -74, -67, -62, -58, -56).forEach { rssi ->
                    onRssiStep(rssi)
                    delay(650L)
                }
            }
            SimulationScenario.WALK_AWAY -> {
                listOf(-58, -64, -71, -78, -84, -89, -95).forEach { rssi ->
                    onRssiStep(rssi)
                    delay(700L)
                }
            }
            SimulationScenario.BOUNDARY_JITTER -> {
                val mid = (unlockThreshold + lockThreshold) / 2
                listOf(mid + 3, mid - 2, mid + 4, mid - 3, mid + 2, mid - 4, mid + 1, mid).forEach { rssi ->
                    onRssiStep(rssi.coerceIn(-98, -42))
                    delay(600L)
                }
            }
            SimulationScenario.DROP_AND_RECONNECT -> {
                listOf(-62, -74, null, null, null, -85, -72, -60, -58).forEach { rssi ->
                    onRssiStep(rssi)
                    delay(750L)
                }
            }
        }
    }
}
