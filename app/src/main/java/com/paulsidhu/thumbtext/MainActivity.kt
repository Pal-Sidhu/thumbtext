// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The one screen: settings, permissions, a test button and the send log. */
class MainActivity : Activity() {

    private lateinit var settings: AppSettings
    private val handler = Handler(Looper.getMainLooper())
    private var ignoreSwitchChange = false

    private lateinit var statusText: TextView
    private lateinit var statusDot: View
    private lateinit var darkSwitch: Switch
    private lateinit var listenSwitch: Switch
    private lateinit var serverInput: EditText
    private lateinit var topicInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var permissionStatus: TextView
    private lateinit var batteryStatus: TextView
    private lateinit var testNumberInput: EditText
    private lateinit var logText: TextView

    private val refresher = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The look (light or dark) must be chosen before the screen is built.
        settings = AppSettings(this)
        setTheme(if (settings.darkMode) R.style.Theme_Thumbtext_Dark else R.style.Theme_Thumbtext_Light)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        statusDot = findViewById(R.id.statusDot)
        darkSwitch = findViewById(R.id.darkSwitch)
        listenSwitch = findViewById(R.id.listenSwitch)
        serverInput = findViewById(R.id.serverInput)
        topicInput = findViewById(R.id.topicInput)
        tokenInput = findViewById(R.id.tokenInput)
        permissionStatus = findViewById(R.id.permissionStatus)
        batteryStatus = findViewById(R.id.batteryStatus)
        testNumberInput = findViewById(R.id.testNumberInput)
        logText = findViewById(R.id.logText)

        serverInput.setText(settings.server)
        topicInput.setText(settings.topic)
        tokenInput.setText(settings.token)

        darkSwitch.isChecked = settings.darkMode
        darkSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked != settings.darkMode) {
                settings.darkMode = checked
                recreate()
            }
        }
        listenSwitch.setOnCheckedChangeListener { _, checked ->
            if (!ignoreSwitchChange) onListenToggled(checked)
        }
        findViewById<Button>(R.id.generateButton).setOnClickListener { onGenerateClicked() }
        findViewById<Button>(R.id.copyUrlButton).setOnClickListener { onCopyUrlClicked() }
        findViewById<Button>(R.id.saveButton).setOnClickListener { onSaveClicked() }
        findViewById<Button>(R.id.permissionButton).setOnClickListener { requestPermissions(wantedPermissions(), REQUEST_PERMISSIONS) }
        findViewById<Button>(R.id.batteryButton).setOnClickListener { openBatterySettings() }
        findViewById<Button>(R.id.testButton).setOnClickListener { onTestClicked() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        handler.postDelayed(refresher, REFRESH_MS)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
        if (!hasSmsPermission()) toast(R.string.toast_sms_denied_hint)
    }

    // ---- actions ---------------------------------------------------------------------------

    private fun onListenToggled(checked: Boolean) {
        if (checked) {
            if (!saveFields()) {
                setSwitch(false)
                return
            }
            if (!hasSmsPermission()) requestPermissions(wantedPermissions(), REQUEST_PERMISSIONS)
            settings.enabled = true
            ListenerService.start(this)
        } else {
            settings.enabled = false
            ListenerService.stop(this)
        }
        refresh()
    }

    private fun onSaveClicked() {
        if (!saveFields()) return
        if (settings.enabled) {
            // Restart so the listener picks up the new settings.
            ListenerService.stop(this)
            ListenerService.start(this)
        }
        toast(R.string.toast_saved)
        refresh()
    }

    private fun onGenerateClicked() {
        if (topicInput.text.toString().isBlank()) {
            topicInput.setText(TopicGenerator.generate())
            return
        }
        AlertDialog.Builder(this)
            .setMessage(R.string.confirm_new_topic)
            .setPositiveButton(android.R.string.ok) { _, _ -> topicInput.setText(TopicGenerator.generate()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun onCopyUrlClicked() {
        val server = SettingsRules.normaliseServer(serverInput.text.toString())
        val topic = topicInput.text.toString().trim()
        if (server == null || !SettingsRules.isValidTopic(topic)) {
            toast(R.string.toast_need_topic)
            return
        }
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("ntfy address", "$server/$topic"))
        toast(R.string.toast_copied)
    }

    private fun onTestClicked() {
        val number = testNumberInput.text.toString()
        val text = getString(R.string.test_sms_text)
        Thread {
            val outcome = Graph.pipeline(this).sendTest(number, text)
            runOnUiThread {
                val message = when (outcome) {
                    is Outcome.Queued -> getString(R.string.toast_test_queued)
                    is Outcome.Skipped -> getString(R.string.toast_test_skipped, outcome.reason)
                    is Outcome.Failed -> getString(R.string.toast_test_failed, outcome.reason)
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                refresh()
            }
        }.start()
    }

    private fun openBatterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    // ---- helpers ---------------------------------------------------------------------------

    /** Checks the three fields and saves them. Shows a message and returns false if something is wrong. */
    private fun saveFields(): Boolean {
        val server = SettingsRules.normaliseServer(serverInput.text.toString())
        if (server == null) {
            toast(R.string.toast_bad_server)
            return false
        }
        val topic = topicInput.text.toString().trim()
        if (!SettingsRules.isValidTopic(topic)) {
            toast(R.string.toast_bad_topic)
            return false
        }
        val token = tokenInput.text.toString().trim()
        if (!SettingsRules.isValidToken(token)) {
            toast(R.string.toast_bad_token)
            return false
        }

        // A different topic or server means the old catch-up point no longer applies.
        if (server != settings.server || topic != settings.topic) settings.lastEventTime = 0L

        settings.server = server
        settings.topic = topic
        settings.token = token
        serverInput.setText(server)
        return true
    }

    private fun refresh() {
        val line = when {
            !settings.enabled -> getString(R.string.status_off)
            settings.status.isEmpty() -> getString(R.string.status_starting)
            else -> settings.status
        }
        statusText.text = getString(R.string.status_prefix, line)
        statusDot.isSelected = settings.enabled
        setSwitch(settings.enabled)

        permissionStatus.setText(if (hasSmsPermission()) R.string.permission_ok else R.string.permission_missing)
        batteryStatus.setText(if (isBatteryUnrestricted()) R.string.battery_ok else R.string.battery_restricted)
        logText.text = renderLog()
    }

    private fun renderLog(): String {
        val entries = Graph.sendLog(this).entries()
        if (entries.isEmpty()) return getString(R.string.log_empty)
        val format = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
        return entries.joinToString("\n") { e ->
            val label = when (e.status) {
                SendStatus.SENDING -> getString(R.string.log_status_sending)
                SendStatus.SENT -> getString(R.string.log_status_sent)
                SendStatus.FAILED -> getString(R.string.log_status_failed, e.detail)
                SendStatus.SKIPPED -> getString(R.string.log_status_skipped, e.detail)
            }
            "${format.format(Date(e.timeMs))}  ${e.numberEnding}  $label"
        }
    }

    private fun setSwitch(on: Boolean) {
        if (listenSwitch.isChecked == on) return
        ignoreSwitchChange = true
        listenSwitch.isChecked = on
        ignoreSwitchChange = false
    }

    private fun wantedPermissions(): Array<String> {
        val list = mutableListOf(Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }

    private fun hasSmsPermission(): Boolean =
        checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    private fun isBatteryUnrestricted(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private fun toast(messageId: Int) {
        Toast.makeText(this, messageId, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val REQUEST_PERMISSIONS = 1
        const val REFRESH_MS = 3000L
    }
}
