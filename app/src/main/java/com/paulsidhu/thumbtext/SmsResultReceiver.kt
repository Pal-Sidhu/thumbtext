// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager

/**
 * Gets the phone's report for each SMS part ("sent to the network" or an error)
 * and updates the send log. "Sent" here means the network accepted it, not that the person read it.
 */
class SmsResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RESULT) return
        val logId = intent.getStringExtra(EXTRA_LOG_ID) ?: return
        val total = intent.getIntExtra(EXTRA_TOTAL, 1)
        val ok = resultCode == Activity.RESULT_OK
        val detail = if (ok) null else describe(resultCode)
        Graph.sendLog(context).markPart(logId, ok, total, detail)
    }

    private fun describe(code: Int): String = when (code) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "generic failure"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "radio off (airplane mode?)"
        SmsManager.RESULT_ERROR_NULL_PDU -> "bad message"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "no signal"
        5 -> "Android send limit"
        else -> "error $code"
    }

    companion object {
        const val ACTION_RESULT = "com.paulsidhu.thumbtext.SMS_RESULT"
        const val EXTRA_LOG_ID = "log_id"
        const val EXTRA_TOTAL = "total"
    }
}
