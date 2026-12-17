// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.content.Context

/**
 * The user's settings, in app-private storage (other apps cannot read it).
 * The topic and token are secrets, so backups are switched off in the manifest.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var server: String
        get() = prefs.getString(KEY_SERVER, SettingsRules.DEFAULT_SERVER) ?: SettingsRules.DEFAULT_SERVER
        set(value) {
            prefs.edit().putString(KEY_SERVER, value).apply()
        }

    var topic: String
        get() = prefs.getString(KEY_TOPIC, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_TOPIC, value).apply()
        }

    var token: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_TOKEN, value).apply()
        }

    /** True when the user has switched listening on. Used to decide whether to restart after a reboot. */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    /** True when the person picked the dark look. The default is the light look. */
    var darkMode: Boolean
        get() = prefs.getBoolean(KEY_DARK, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DARK, value).apply()
        }

    /** Time (seconds) of the last event seen from ntfy, used to catch up after a dropped connection. */
    var lastEventTime: Long
        get() = prefs.getLong(KEY_LAST_EVENT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_EVENT, value).apply()
        }

    /** Short human-readable status shown on the main screen and in the notification. */
    var status: String
        get() = prefs.getString(KEY_STATUS, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_STATUS, value).apply()
        }

    /** True when listening is switched on and the saved settings are usable. */
    fun canListen(): Boolean =
        enabled &&
            SettingsRules.isValidTopic(topic) &&
            SettingsRules.normaliseServer(server) != null &&
            SettingsRules.isValidToken(token)

    fun advanceCheckpoint(timeSeconds: Long) {
        if (timeSeconds > lastEventTime) lastEventTime = timeSeconds
    }

    private companion object {
        const val KEY_SERVER = "server"
        const val KEY_TOPIC = "topic"
        const val KEY_TOKEN = "token"
        const val KEY_ENABLED = "enabled"
        const val KEY_LAST_EVENT = "last_event_time"
        const val KEY_STATUS = "status"
        const val KEY_DARK = "dark_mode"
    }
}
