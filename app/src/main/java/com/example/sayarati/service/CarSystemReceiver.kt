package com.example.sayarati.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.AppMode

/**
 * Automatically starts CarTrackingService when the Android car head unit boots or receives power,
 * immediately flushes final parked location on shutdown/power-off, and restores PhoneGuardService
 * on phone reboot when Car Guard is armed.
 */
class CarSystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        runCatching { AppPrefs.init(context.applicationContext) }
        val mode = AppPrefs.mode.value

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_POWER_CONNECTED -> {
                if (mode == AppMode.CAR) {
                    CarTrackingService.startWithEvent(context.applicationContext, CarTrackingService.ACTION_POWER_ON)
                } else if (mode == AppMode.PHONE && AppPrefs.guardEnabled.value && action != Intent.ACTION_POWER_CONNECTED) {
                    PhoneGuardService.start(context.applicationContext)
                }
            }
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_SHUTDOWN -> {
                if (mode == AppMode.CAR) {
                    CarTrackingService.startWithEvent(context.applicationContext, CarTrackingService.ACTION_POWER_OFF)
                }
            }
        }
    }
}
