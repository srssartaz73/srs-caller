package com.srs.darkspace.caller.service

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import com.srs.darkspace.caller.data.DeviceCallRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveCallUiState(
    val name: String = "",
    val number: String = "",
    val photoUri: String? = null,
    val stateLabel: String = "Calling...",
    val state: Int = Call.STATE_DIALING,
    val connectTimeMillis: Long = 0L,
    val simLabel: String = "SIM",
    val isMuted: Boolean = false,
    val isSpeaker: Boolean = false,
    val isOnHold: Boolean = false,
    val isConference: Boolean = false,
    val hasSecondCall: Boolean = false,
    val secondCallName: String = "",
    val secondCallNumber: String = "",
    val secondCallStateLabel: String = "",
    val secondCallIsRinging: Boolean = false
)

object CallStateHolder {
    private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

    val trackedCalls = mutableListOf<Call>()
    var serviceRef: SrsInCallService? = null

    fun syncFromService(context: Context?) {
        trackedCalls.removeAll { it.state == Call.STATE_DISCONNECTED }
        if (trackedCalls.isEmpty()) {
            _activeCall.value = null
            return
        }

        // Primary call: prefer ACTIVE, then DIALING/CONNECTING, then RINGING, else first
        val primary = trackedCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: trackedCalls.firstOrNull { it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING }
            ?: trackedCalls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: trackedCalls.first()

        val secondary = trackedCalls.firstOrNull { it !== primary }

        val isConf = primary.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true
        val num = if (isConf) "Conference Call" else (primary.details?.handle?.schemeSpecificPart ?: "Unknown number")
        val info = if (isConf) (null to null) else (context?.let { DeviceCallRepository.resolveContactInfo(it, num) } ?: (null to null))

        val label = when (primary.state) {
            Call.STATE_RINGING -> "Incoming"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
            Call.STATE_ACTIVE -> if (isConf) "Conference" else "Connected"
            Call.STATE_HOLDING -> "On Hold"
            Call.STATE_DISCONNECTED -> "Ended"
            else -> "Calling..."
        }
        val existing = _activeCall.value
        val connectTime = if (primary.state == Call.STATE_ACTIVE) {
            primary.details?.connectTimeMillis?.takeIf { it > 0 }
                ?: existing?.connectTimeMillis?.takeIf { it > 0 }
                ?: System.currentTimeMillis()
        } else 0L

        val simName = context?.let { ctx ->
            val sims = DeviceCallRepository.loadActiveSims(ctx)
            sims.firstOrNull()?.let { "${it.displayName} · ${it.carrierName}" }
        } ?: "SIM · SRS"

        val secNum = secondary?.details?.handle?.schemeSpecificPart ?: ""
        val secName = secondary?.let { context?.let { ctx -> DeviceCallRepository.resolveContactName(ctx, secNum) } } ?: ""
        val secLabel = when (secondary?.state) {
            Call.STATE_RINGING -> "Incoming Waiting"
            Call.STATE_HOLDING -> "On Hold"
            Call.STATE_ACTIVE -> "Active"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Dialing..."
            else -> ""
        }

        _activeCall.value = ActiveCallUiState(
            name = info.first ?: "",
            number = num,
            photoUri = info.second,
            stateLabel = label,
            state = primary.state,
            connectTimeMillis = connectTime,
            simLabel = simName,
            isMuted = existing?.isMuted ?: false,
            isSpeaker = existing?.isSpeaker ?: false,
            isOnHold = primary.state == Call.STATE_HOLDING,
            isConference = isConf,
            hasSecondCall = secondary != null,
            secondCallName = secName,
            secondCallNumber = secNum,
            secondCallStateLabel = secLabel,
            secondCallIsRinging = secondary?.state == Call.STATE_RINGING
        )
    }

    fun getPrimaryCall(): Call? {
        return trackedCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: trackedCalls.firstOrNull { it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING }
            ?: trackedCalls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: trackedCalls.firstOrNull()
    }

    fun getSecondaryCall(): Call? {
        val p = getPrimaryCall() ?: return null
        return trackedCalls.firstOrNull { it !== p }
    }

    fun buzz(context: Context?, ms: Long = 45L) {
        if (context == null) return
        try {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v?.vibrate(ms)
            }
        } catch (_: Exception) {}
    }

    fun sendDtmf(digit: Char) {
        getPrimaryCall()?.let {
            try {
                it.playDtmfTone(digit)
                it.stopDtmfTone()
            } catch (_: Exception) {}
        }
    }

    fun toggleMute() {
        val next = !(_activeCall.value?.isMuted ?: false)
        serviceRef?.setMuted(next)
        _activeCall.value = _activeCall.value?.copy(isMuted = next)
    }

    fun setMutedExplicit(muted: Boolean) {
        serviceRef?.setMuted(muted)
        _activeCall.value = _activeCall.value?.copy(isMuted = muted)
    }

    fun toggleSpeaker() {
        val next = !(_activeCall.value?.isSpeaker ?: false)
        val route = if (next) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE
        serviceRef?.setAudioRoute(route)
        _activeCall.value = _activeCall.value?.copy(isSpeaker = next)
    }

    fun toggleHold() {
        val call = getPrimaryCall() ?: return
        if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
    }

    fun swapCalls() {
        val p = getPrimaryCall()
        val s = getSecondaryCall()
        if (p != null && s != null) {
            if (p.state == Call.STATE_ACTIVE) p.hold()
            if (s.state == Call.STATE_HOLDING) s.unhold()
        }
    }

    fun mergeCalls() {
        val p = getPrimaryCall()
        val s = getSecondaryCall()
        if (p != null && s != null) {
            try {
                p.conference(s)
            } catch (_: Exception) {}
        }
    }

    fun answerWaitingCall() {
        val s = getSecondaryCall() ?: return
        getPrimaryCall()?.let { if (it.state == Call.STATE_ACTIVE) it.hold() }
        s.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun declineWaitingCall() {
        val s = getSecondaryCall() ?: return
        s.reject(false, null)
    }

    fun endCall() {
        getPrimaryCall()?.disconnect()
    }

    fun answerCall() {
        val ringing = trackedCalls.firstOrNull { it.state == Call.STATE_RINGING } ?: getPrimaryCall()
        ringing?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }
}
