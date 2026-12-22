package com.srs.darkspace.caller.ui

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.srs.darkspace.caller.MainActivity
import com.srs.darkspace.caller.data.DeviceCallRepository
import com.srs.darkspace.caller.data.SrsPrefs
import com.srs.darkspace.caller.service.CallStateHolder
import com.srs.darkspace.caller.ui.theme.LocalSrsPalette
import com.srs.darkspace.caller.ui.theme.SrsCallerTheme
import com.srs.darkspace.caller.ui.theme.paletteFor
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var proximitySensor: Sensor? = null
    private var accelSensor: Sensor? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var flipMuteEnabled = false
    private var raiseToEarEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = SrsPrefs.load(this)
        flipMuteEnabled = settings.flipToMute
        raiseToEarEnabled = settings.raiseToEar

        val palette = paletteFor(settings.themeId)
        window.statusBarColor = palette.backgroundGlow.toArgb()
        window.navigationBarColor = palette.background.toArgb()
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !palette.isDark
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !palette.isDark

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "srscaller:prox")

        setContent {
            SrsCallerTheme(settings.themeId) {
                val ctx = LocalContext.current
                val callState by CallStateHolder.activeCall.collectAsState()
                var showDtmf by remember { mutableStateOf(false) }
                var dtmfBuffer by remember { mutableStateOf("") }
                var elapsedSec by remember { mutableStateOf(0L) }
                var isRecordingUi by remember { mutableStateOf(false) }

                LaunchedEffect(callState) {
                    if (callState == null) finish()
                }

                LaunchedEffect(callState?.state, callState?.connectTimeMillis) {
                    val ct = callState?.connectTimeMillis ?: 0L
                    if (callState?.state == Call.STATE_ACTIVE && ct > 0L) {
                        while (true) {
                            elapsedSec = ((System.currentTimeMillis() - ct) / 1000L).coerceAtLeast(0L)
                            delay(1000L)
                        }
                    } else {
                        elapsedSec = 0L
                    }
                }

                val p = LocalSrsPalette.current
                val current = callState ?: return@SrsCallerTheme
                val contactBitmap = remember(current.photoUri) {
                    DeviceCallRepository.loadBitmapFromUri(ctx, current.photoUri)
                }
                val timerText = if (current.state == Call.STATE_ACTIVE) {
                    val m = elapsedSec / 60
                    val s = elapsedSec % 60
                    String.format("%02d:%02d", m, s)
                } else current.stateLabel

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(p.bgBrush)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top spacing / Call waiting banner
                    if (current.hasSecondCall) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = p.surface,
                            border = BorderStroke(1.dp, p.borderAccent)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = current.secondCallName.ifBlank { current.secondCallNumber },
                                        color = p.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = current.secondCallStateLabel,
                                        color = p.accent,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (current.secondCallIsRinging) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { CallStateHolder.declineWaitingCall() }) {
                                            Text("Decline", color = p.endRed, fontSize = 12.sp)
                                        }
                                        Button(
                                            onClick = { CallStateHolder.answerWaitingCall() },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = p.callGreen),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Hold & Answer", color = Color.White, fontSize = 11.sp)
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { CallStateHolder.swapCalls() },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text("Swap", fontSize = 11.sp, color = p.textPrimary) }
                                        Button(
                                            onClick = { CallStateHolder.mergeCalls() },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = p.accent),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text("Merge", fontSize = 11.sp, color = p.activePillText) }
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.height(16.dp))
                    }

                    // Compact Sleek Hero Call Card (not overly tall!)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.borderAccent.copy(alpha = if (p.isDark) 0.55f else 0.2f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (current.state == Call.STATE_ACTIVE) p.callGreen else p.accent)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = timerText,
                                        color = p.accent,
                                        fontSize = 14.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = if (current.isConference) "CONFERENCE" else current.simLabel,
                                    color = p.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Spacer(Modifier.height(22.dp))

                            // Real Contact Photo or First Letter Monogram!
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, p.borderAccent.copy(alpha = 0.7f), CircleShape)
                                    .background(p.surfaceAlt),
                                contentAlignment = Alignment.Center
                            ) {
                                if (contactBitmap != null) {
                                    Image(
                                        bitmap = contactBitmap.asImageBitmap(),
                                        contentDescription = "Caller photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                } else if (current.isConference) {
                                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = p.accent, modifier = Modifier.size(54.dp))
                                } else if (current.name.isNotBlank()) {
                                    Text(
                                        text = current.name.first().uppercase(),
                                        color = p.accent,
                                        fontSize = 46.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonOutline,
                                        contentDescription = null,
                                        tint = p.textPrimary,
                                        modifier = Modifier.size(54.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(20.dp))

                            Text(
                                text = if (current.name.isNotBlank()) current.name else current.number,
                                color = p.textPrimary,
                                fontSize = 26.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (current.name.isNotBlank()) current.number else "Unknown number",
                                    color = p.textSecondary,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = current.stateLabel.uppercase(),
                                    color = p.accent,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }

                    // Bottom control tray (Add Call +, Mute, Hold, Record | Keypad, END CALL, Speaker)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (showDtmf) {
                                Text(
                                    text = if (dtmfBuffer.isEmpty()) "IVR KEYPAD" else dtmfBuffer,
                                    color = p.accent,
                                    fontSize = 18.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp)
                                )
                                val dtmfRows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'), listOf('*', '0', '#'))
                                dtmfRows.forEach { r ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        r.forEach { ch ->
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(46.dp)
                                                    .clickable {
                                                        dtmfBuffer += ch
                                                        CallStateHolder.sendDtmf(ch)
                                                    },
                                                shape = RoundedCornerShape(14.dp),
                                                color = p.surfaceAlt,
                                                border = BorderStroke(1.dp, p.border)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(ch.toString(), color = p.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            } else {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CallControlTile(
                                        icon = Icons.Rounded.Add,
                                        label = "Add Call",
                                        active = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val intent = Intent(ctx, MainActivity::class.java).apply {
                                                putExtra("open_dialpad", true)
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                            }
                                            ctx.startActivity(intent)
                                        }
                                    )
                                    CallControlTile(
                                        icon = if (current.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        label = "Mute",
                                        active = current.isMuted,
                                        modifier = Modifier.weight(1f),
                                        onClick = { CallStateHolder.toggleMute() }
                                    )
                                    CallControlTile(
                                        icon = Icons.Rounded.Pause,
                                        label = "Hold",
                                        active = current.isOnHold,
                                        modifier = Modifier.weight(1f),
                                        onClick = { CallStateHolder.toggleHold() }
                                    )
                                    CallControlTile(
                                        icon = Icons.Rounded.FiberManualRecord,
                                        label = "Record",
                                        active = isRecordingUi,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            isRecordingUi = !isRecordingUi
                                            Toast.makeText(
                                                ctx,
                                                "Android 10+ restricts raw call audio recording for non-system apps",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(if (showDtmf) p.activePillBg else p.surfaceAlt)
                                        .border(1.dp, p.border, CircleShape)
                                        .clickable { showDtmf = !showDtmf },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Dialpad, contentDescription = "Keypad", tint = if (showDtmf) p.activePillText else p.textPrimary)
                                }

                                if (current.state == Call.STATE_RINGING) {
                                    Button(
                                        onClick = { CallStateHolder.answerCall() },
                                        modifier = Modifier.weight(1f).height(56.dp),
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = p.callGreen)
                                    ) {
                                        Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White)
                                        Spacer(Modifier.width(8.dp))
                                        Text("ANSWER", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                } else {
                                    Button(
                                        onClick = { CallStateHolder.endCall() },
                                        modifier = Modifier.weight(1f).height(56.dp),
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = p.endRed)
                                    ) {
                                        Icon(Icons.Rounded.CallEnd, contentDescription = null, tint = Color.White)
                                        Spacer(Modifier.width(8.dp))
                                        Text("END CALL", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White)
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(if (current.isSpeaker) p.activePillBg else p.surfaceAlt)
                                        .border(1.dp, p.border, CircleShape)
                                        .clickable { CallStateHolder.toggleSpeaker() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Speaker", tint = if (current.isSpeaker) p.activePillText else p.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (raiseToEarEnabled) proximitySensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        if (flipMuteEnabled) accelSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        if (wakeLock?.isHeld == true) wakeLock?.release()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        if (event.sensor.type == Sensor.TYPE_PROXIMITY && raiseToEarEnabled) {
            val near = event.values[0] < (proximitySensor?.maximumRange ?: 5f)
            if (near) { if (wakeLock?.isHeld != true) wakeLock?.acquire(60 * 60 * 1000L) }
            else { if (wakeLock?.isHeld == true) wakeLock?.release() }
        } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER && flipMuteEnabled) {
            if (event.values[2] < -8.0f) CallStateHolder.setMutedExplicit(true)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@Composable
private fun CallControlTile(icon: ImageVector, label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalSrsPalette.current
    Column(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) p.activePillBg else p.surfaceAlt)
            .border(1.dp, if (active) p.activePillBg else p.border, RoundedCornerShape(18.dp))
            .clickable { onClick() },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (active) p.activePillText else p.textPrimary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(5.dp))
        Text(label, color = if (active) p.activePillText else p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
