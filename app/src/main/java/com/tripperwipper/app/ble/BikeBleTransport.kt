package com.tripperwipper.app.ble

/**
 * Common transport contract for encrypted-BLE motorcycle tripper companions.
 */
interface BikeBleTransport {
    val isIntentionalClockReset: Boolean
    fun hasBluetoothPermission(): Boolean
    fun startScanAndConnect(targetMacAddress: String? = null)
    fun disconnect(intentionalReset: Boolean = false)
    fun destroy()
}
