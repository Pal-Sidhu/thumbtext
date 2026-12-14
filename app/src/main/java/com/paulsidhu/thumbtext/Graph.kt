// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.content.Context

/** Builds the one shared pipeline, so the service and the test button use the same limits. */
object Graph {
    @Volatile
    private var pipeline: SendPipeline? = null

    fun pipeline(context: Context): SendPipeline {
        val app = context.applicationContext
        return pipeline ?: synchronized(this) {
            pipeline ?: build(app).also { pipeline = it }
        }
    }

    fun sendLog(context: Context): PrefsSendLog = PrefsSendLog(context)

    private fun build(app: Context): SendPipeline {
        val clock: () -> Long = { System.currentTimeMillis() }
        return SendPipeline(
            limiter = RateLimiter(PrefsStore(app, "rate"), clock),
            sender = AndroidSmsSender(app),
            log = PrefsSendLog(app),
            clock = clock,
        )
    }
}
