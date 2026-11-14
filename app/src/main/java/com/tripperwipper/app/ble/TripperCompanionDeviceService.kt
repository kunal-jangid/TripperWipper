package com.tripperwipper.app.ble

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.tripperwipper.app.service.TripperCompanionService

class TripperCompanionDeviceService : CompanionDeviceService() {

    @Deprecated("Deprecated in API 33, kept for API 31-32 compatibility")
    override fun onDeviceAppeared(address: String) {
        super.onDeviceAppeared(address)
        startCompanionForegroundService(address)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        super.onDeviceAppeared(associationInfo)
        val mac = associationInfo.deviceMacAddress?.toString()
        startCompanionForegroundService(mac)
    }

    private fun startCompanionForegroundService(macAddress: String?) {
        val intent = Intent(this, TripperCompanionService::class.java).apply {
            action = TripperCompanionService.ACTION_START_SCAN_OR_CONNECT
            putExtra(TripperCompanionService.EXTRA_TARGET_MAC, macAddress)
        }
        ContextCompat.startForegroundService(this, intent)
    }
}
