// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager

/**
 * Sends a text with the phone's own SMS system, from the phone's default SMS SIM.
 * This is the only place in the app that can send an SMS, and the only SMS permission it needs is SEND_SMS.
 */
class AndroidSmsSender(private val context: Context) : SmsSender {

    override fun send(logId: String, number: String, text: String): SendStart {
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return SendStart.Failed("SMS permission missing")
        }
        return try {
            val sms = smsManager()
            val parts = sms.divideMessage(text)
            if (parts.size > Limits.MAX_SMS_PARTS) {
                return SendStart.Failed("too long (${parts.size} parts)")
            }

            // One result report per part, so a long text is only "Sent" when every part went out.
            val sentIntents = ArrayList<PendingIntent>()
            for (i in parts.indices) {
                sentIntents.add(resultIntent(logId, i, parts.size))
            }

            if (parts.size == 1) {
                sms.sendTextMessage(number, null, parts[0], sentIntents[0], null)
            } else {
                sms.sendMultipartTextMessage(number, null, parts, sentIntents, null)
            }
            SendStart.Queued(parts.size)
        } catch (e: SecurityException) {
            SendStart.Failed("SMS permission denied")
        } catch (e: IllegalArgumentException) {
            SendStart.Failed("bad number or text")
        } catch (e: Exception) {
            SendStart.Failed(e.javaClass.simpleName)
        }
    }

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }

    private fun resultIntent(logId: String, index: Int, total: Int): PendingIntent {
        val intent = Intent(context, SmsResultReceiver::class.java)
            .setAction(SmsResultReceiver.ACTION_RESULT)
            // A different address per part keeps the PendingIntents separate from each other.
            .setData(Uri.parse("smsrelay://result/$logId/$index"))
            .putExtra(SmsResultReceiver.EXTRA_LOG_ID, logId)
            .putExtra(SmsResultReceiver.EXTRA_TOTAL, total)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }
}
