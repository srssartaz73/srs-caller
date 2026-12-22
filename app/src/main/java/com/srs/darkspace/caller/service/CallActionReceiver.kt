package com.srs.darkspace.caller.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
            ACTION_HANGUP -> CallStateHolder.endCall()
            ACTION_ANSWER -> CallStateHolder.answerCall()
        }
    }

    companion object {
        const val ACTION_HANGUP = "com.srs.darkspace.caller.ACTION_HANGUP"
        const val ACTION_ANSWER = "com.srs.darkspace.caller.ACTION_ANSWER"
    }
}
