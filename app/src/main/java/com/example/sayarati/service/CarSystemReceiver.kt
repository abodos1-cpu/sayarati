package com.example.sayarati.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.AppMode

/**
 * Automatically starts CarTrackingService on legacy Android car head units (API < 34) when the
 * unit boots or receives power, and restores PhoneGuardService on boot when armed.
 * On Android 14+ (API 34+, targetSdk 36), background BroadcastReceivers are restricted from
 * starting location/dataSync foreground services (especially on MY_PACKAGE_REPLACED after an app
 * update), which would otherwise trigger ForegroundServiceStartNotAllowedException or
 * ForegroundServiceDidNotStartInTimeException; services start safely when the app opens instead.
 */
class CarSystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // Never launch foreground services in the background right after an app update.
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14-16 forbids starting location/dataSync FGS from background broadcasts.
            return
        }
        val appCtx = context.applicationContext
        runCatching { AppPrefs.init(appCtx) }.onFailure { return }
        val mode = AppPrefs.mode.value

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_POWER_CONNECTED -> {
                if (mode == AppMode.CAR) {
                    runCatching {
                        CarTrackingService.startWithEvent(appCtx, CarTrackingService.ACTION_POWER_ON)
                    }
                } else if (mode == AppMode.PHONE && AppPrefs.guardEnabled.value && action != Intent.ACTION_POWER_CONNECTED) {
                    runCatching {
                        PhoneGuardService.start(appCtx)
                    }
                }
            }
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_SHUTDOWN -> {
                if (mode == AppMode.CAR) {
                    runCatching {
                        CarTrackingService.startWithEvent(appCtx, CarTrackingService.ACTION_POWER_OFF)
                    }
                }
            }
        }
    }
}

