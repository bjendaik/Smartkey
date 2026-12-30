package com.bjendaik.smartkey.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartkeyBleProfileTest {

    @Test
    fun `matches discovery hint by service uuid or SA-BLE prefix`() {
        assertTrue(SmartkeyBleProfile.matchesServiceUuid(listOf("66400001-b5a3-f393-e0a9-e50e24dcca9e")))
        assertFalse(SmartkeyBleProfile.matchesServiceUuid(listOf("0000180f-0000-1000-8000-00805f9b34fb")))

        assertTrue(SmartkeyBleProfile.matchesNamePrefix("SA-BLE-00001"))
        assertTrue(SmartkeyBleProfile.matchesNamePrefix("sa-ble-demo"))
        assertFalse(SmartkeyBleProfile.matchesNamePrefix("OtherDevice"))
        assertFalse(SmartkeyBleProfile.matchesNamePrefix(null))

        assertTrue(SmartkeyBleProfile.matchesDiscoveryHint("Unknown", listOf(SmartkeyBleProfile.SERVICE_UUID_STRING)))
        assertTrue(SmartkeyBleProfile.matchesDiscoveryHint("SA-BLE-TEST", emptyList()))
    }

    @Test
    fun `validates complete Smartkey GATT profile`() {
        val services = listOf(
            GattServiceSnapshot(
                uuid = SmartkeyBleProfile.SERVICE_UUID_STRING,
                characteristics = listOf(
                    GattCharacteristicSnapshot(
                        uuid = SmartkeyBleProfile.RX_CHAR_UUID_STRING,
                        properties = SmartkeyBleProfile.PROP_WRITE
                    ),
                    GattCharacteristicSnapshot(
                        uuid = SmartkeyBleProfile.TX_CHAR_UUID_STRING,
                        properties = SmartkeyBleProfile.PROP_NOTIFY,
                        descriptorUuids = listOf(SmartkeyBleProfile.CCCD_UUID_STRING)
                    )
                )
            )
        )
        val result = SmartkeyBleProfile.validate(services)
        assertTrue(result.isCompleteMatch)
        assertTrue(result.hasService)
        assertTrue(result.rxWritable)
        assertTrue(result.txNotifiable)
        assertTrue(result.hasTxCccd)
    }

    @Test
    fun `detects missing CCCD descriptor or wrong RX properties`() {
        val missingCccd = listOf(
            GattServiceSnapshot(
                uuid = SmartkeyBleProfile.SERVICE_UUID_STRING,
                characteristics = listOf(
                    GattCharacteristicSnapshot(
                        uuid = SmartkeyBleProfile.RX_CHAR_UUID_STRING,
                        properties = SmartkeyBleProfile.PROP_WRITE_NO_RESPONSE
                    ),
                    GattCharacteristicSnapshot(
                        uuid = SmartkeyBleProfile.TX_CHAR_UUID_STRING,
                        properties = SmartkeyBleProfile.PROP_NOTIFY,
                        descriptorUuids = emptyList()
                    )
                )
            )
        )
        val r1 = SmartkeyBleProfile.validate(missingCccd)
        assertFalse(r1.isCompleteMatch)
        assertTrue(r1.rxWritable)
        assertTrue(r1.txNotifiable)
        assertFalse(r1.hasTxCccd)

        val nonWritableRx = listOf(
            GattServiceSnapshot(
                uuid = SmartkeyBleProfile.SERVICE_UUID_STRING,
                characteristics = listOf(
                    GattCharacteristicSnapshot(
                        uuid = SmartkeyBleProfile.RX_CHAR_UUID_STRING,
                        properties = SmartkeyBleProfile.PROP_NOTIFY
                    ),
                    GattCharacteristicSnapshot(
                        uuid = SmartkeyBleProfile.TX_CHAR_UUID_STRING,
                        properties = SmartkeyBleProfile.PROP_NOTIFY,
                        descriptorUuids = listOf(SmartkeyBleProfile.CCCD_UUID_STRING)
                    )
                )
            )
        )
        val r2 = SmartkeyBleProfile.validate(nonWritableRx)
        assertFalse(r2.isCompleteMatch)
        assertFalse(r2.rxWritable)
    }

    @Test
    fun `returns false when service uuid is absent`() {
        val result = SmartkeyBleProfile.validate(
            listOf(GattServiceSnapshot(uuid = "00001800-0000-1000-8000-00805f9b34fb"))
        )
        assertFalse(result.hasService)
        assertFalse(result.isCompleteMatch)
    }
}
