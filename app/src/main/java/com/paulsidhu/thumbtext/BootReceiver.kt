// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts the listener again after a reboot or after the app is updated, if listening was switched on. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (AppSettings(context).canListen()) {
            ListenerService.start(context)
        }
    }
}
