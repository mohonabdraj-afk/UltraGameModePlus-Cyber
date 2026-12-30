/*
 * Ultra Game Mode+ Ultimate — Application Entry & Global Mount Root Configuration
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus

import android.app.Application
import com.topjohnwu.superuser.Shell
import com.ultragamemode.plus.security.IntegrityGuard
import com.ultragamemode.plus.security.NativeShield

/**
 * Application entry configuring libsu global mount namespace root shell & native shield.
 * Strictly passive on launch & boot: never mutates hardware sysfs nodes automatically.
 */
class UltraApp : Application() {
    companion object {
        init {
            Shell.enableVerboseLogging = false
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setFlags(Shell.FLAG_MOUNT_MASTER)
                    .setTimeout(6)
            )
            NativeShield.isNativeLoaded()
        }
    }

    override fun onCreate() {
        super.onCreate()
        IntegrityGuard.verify(this)
    }
}
