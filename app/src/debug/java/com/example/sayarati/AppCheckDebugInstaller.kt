package com.example.sayarati

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug-only Firebase App Check provider installer.
 * Compiled exclusively in debug builds via `debugImplementation(libs.firebase.appcheck.debug)`.
 */
internal object AppCheckDebugInstaller {
    fun install(): Boolean {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        return true
    }
}
