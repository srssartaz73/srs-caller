package com.srs.darkspace.caller.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import androidx.core.app.NotificationCompat
import com.srs.darkspace.caller.R
import com.srs.darkspace.caller.data.DeviceCallRepository
import com.srs.darkspace.caller.data.SrsPrefs
import com.srs.darkspace.caller.ui.InCallActivity

class SrsInCallService : InCallService() {

    private val notifId = 9001
    private val channelId = "srs_ongoing_call"

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            val prefs = SrsPrefs.load(this@SrsInCallService)
            CallStateHolder.syncFromService(this@SrsInCallService)
            if ((state == Call.STATE_ACTIVE || state == Call.STATE_DISCONNECTED) && prefs.vibrateOnConnect) {
                CallStateHolder.buzz(this@SrsInCallService, 55L)
            }
            if (state == Call.STATE_DISCONNECTED) {
                call.unregisterCallback(this)
                CallStateHolder.trackedCalls.remove(call)
                CallStateHolder.syncFromService(this@SrsInCallService)
                if (CallStateHolder.trackedCalls.isEmpty()) cancelCallNotification()
                else showCallNotification()
            } else {
                showCallNotification()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        CallStateHolder.serviceRef = this
        ensureNotificationChannel()
    }

    override fun onDestroy() {
        cancelCallNotification()
        CallStateHolder.serviceRef = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val prefs = SrsPrefs.load(this)
        val number = call.details?.handle?.schemeSpecificPart ?: ""
        val norm = DeviceCallRepository.normalizeNumber(number)
        if (call.state == Call.STATE_RINGING && prefs.blockedNumbers.any { DeviceCallRepository.normalizeNumber(it) == norm }) {
            call.reject(false, null)
            return
        }
        if (!CallStateHolder.trackedCalls.contains(call)) {
            CallStateHolder.trackedCalls.add(call)
        }
        call.registerCallback(callCallback)
        CallStateHolder.syncFromService(this)
        showCallNotification()
        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        CallStateHolder.trackedCalls.remove(call)
        CallStateHolder.syncFromService(this)
        if (CallStateHolder.trackedCalls.isEmpty()) cancelCallNotification()
        else showCallNotification()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(channelId, "Ongoing Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shows active and incoming SRS Caller calls"
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun showCallNotification() {
        val state = CallStateHolder.activeCall.value ?: return
        val displayName = if (state.name.isNotBlank()) state.name else state.number
        val statusText = when {
            state.secondCallIsRinging -> "Call waiting: ${state.secondCallName.ifBlank { state.secondCallNumber }}"
            state.isConference -> "Conference call"
            state.state == Call.STATE_RINGING -> "Incoming call"
            state.state == Call.STATE_DIALING || state.state == Call.STATE_CONNECTING -> "Calling..."
            state.state == Call.STATE_ACTIVE -> "Ongoing call"
            state.state == Call.STATE_HOLDING -> "On hold"
            else -> "Active call"
        }

        val openIntent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentPending = PendingIntent.getActivity(this, 100, openIntent, piFlags)

        val hangupIntent = Intent(this, CallActionReceiver::class.java).apply { action = CallActionReceiver.ACTION_HANGUP }
        val hangupPending = PendingIntent.getBroadcast(this, 101, hangupIntent, piFlags)

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(displayName)
            .setContentText(statusText)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(contentPending, state.state == Call.STATE_RINGING)

        if (state.state == Call.STATE_ACTIVE && state.connectTimeMillis > 0L) {
            builder.setWhen(state.connectTimeMillis)
            builder.setUsesChronometer(true)
            builder.setShowWhen(true)
        }

        if (state.state == Call.STATE_RINGING) {
            val answerIntent = Intent(this, CallActionReceiver::class.java).apply { action = CallActionReceiver.ACTION_ANSWER }
            val answerPending = PendingIntent.getBroadcast(this, 102, answerIntent, piFlags)
            builder.addAction(0, "Answer", answerPending)
            builder.addAction(0, "Decline", hangupPending)
        } else {
            builder.addAction(0, "Hang up", hangupPending)
        }

        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(notifId, builder.build())
        } catch (_: SecurityException) {}
    }

    private fun cancelCallNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notifId)
    }
}
