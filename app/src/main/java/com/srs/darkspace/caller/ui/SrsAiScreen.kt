package com.srs.darkspace.caller.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srs.darkspace.caller.data.*
import com.srs.darkspace.caller.ui.theme.LocalSrsPalette
import com.srs.darkspace.caller.ui.theme.SrsThemeId

@Composable
fun SrsAiScreen(
    contacts: List<ContactEntry>,
    recents: List<RecentCallItem>,
    settings: SrsSettings,
    onBack: () -> Unit,
    onThemeChange: (SrsThemeId) -> Unit,
    onToggleBlock: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val ctx = LocalContext.current
    val p = LocalSrsPalette.current
    val isHacker = settings.themeId == SrsThemeId.PHANTOM_HACKER

    val welcomeText = when (settings.themeId) {
        SrsThemeId.PHANTOM_HACKER -> "SRS://AI> Offline command shell online.\nSpeak or type a command to dial, export PDF, block, or switch mode."
        SrsThemeId.ROYAL_GOLD -> "Welcome to SRS AI Concierge.\nAsk me to call, check missed calls, export branded PDFs, save contacts, or manage themes."
        else -> "Hi! I'm SRS AI (Offline).\nType or speak commands like 'call Arbaz', 'today missed', or 'top callers'."
    }

    var input by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf(AiChatMessage(isUser = false, text = welcomeText))) }

    fun sendQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        messages = messages + AiChatMessage(isUser = true, text = clean)
        val reply = SrsAiEngine.processCommand(
            rawQuery = clean,
            contacts = contacts,
            recents = recents,
            settings = settings,
            onThemeChange = onThemeChange,
            onAutoCall = { num, slot -> DeviceCallRepository.placeCall(ctx, num, slot); onRefresh() },
            onOpenWhatsApp = { num -> DeviceCallRepository.openWhatsApp(ctx, num, false) },
            onExportPdf = { name, num, hist -> PdfHistoryExporter.exportAndShare(ctx, name, num, hist) },
            onSaveContact = { num, name -> DeviceCallRepository.openAddContact(ctx, num, name) },
            onToggleBlock = { num -> onToggleBlock(num) },
            onDeleteHistory = { num -> DeviceCallRepository.deleteCallLogForNumber(ctx, num); onRefresh() }
        )
        messages = messages + reply
        input = ""
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) sendQuery(spoken)
        }
    }

    val quickChips = listOf("Today Missed", "Top Callers", "Total Calls", "Save Contact", "Royal Gold", "Hacker Mode")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgBrush)
            .navigationBarsPadding()
    ) {
        // Branded Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = p.surface,
            border = BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = p.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(p.surfaceAlt)
                        .border(1.5.dp, p.borderAccent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SRS",
                        color = p.accent,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHacker) "SRS://AI TERMINAL" else "SRS AI",
                        color = p.textPrimary,
                        fontSize = 17.sp,
                        fontFamily = if (isHacker) FontFamily.Monospace else FontFamily.Serif,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "● Offline Engine · Powered by srs.darkspace",
                        color = p.accent,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                IconButton(onClick = { messages = listOf(AiChatMessage(isUser = false, text = welcomeText)) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Clear", tint = p.textSecondary)
                }
            }
        }

        // Quick Command Chips
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(quickChips) { chip ->
                Surface(
                    shape = CircleShape,
                    color = p.surface,
                    border = BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable { sendQuery(chip) }
                ) {
                    Text(
                        text = chip,
                        color = p.accent,
                        fontSize = 12.sp,
                        fontFamily = if (isHacker) FontFamily.Monospace else FontFamily.Default,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Chat Stream
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (msg.isUser) 18.dp else 4.dp,
                            bottomEnd = if (msg.isUser) 4.dp else 18.dp
                        ),
                        color = if (msg.isUser) p.activePillBg else p.surface,
                        border = if (msg.isUser) null else BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Text(
                            text = msg.text,
                            color = if (msg.isUser) p.activePillText else p.textPrimary,
                            fontSize = 13.5.sp,
                            fontFamily = if (isHacker) FontFamily.Monospace else FontFamily.Default,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }

                    // Rich Action Card
                    msg.actionTarget?.let { target ->
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = p.surface,
                            border = BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(target.name, color = p.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(target.number, color = p.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item { AiCardBtn("SIM 1", p.callGreen) { DeviceCallRepository.placeCall(ctx, target.number, 0); onRefresh() } }
                                    item { AiCardBtn("SIM 2", p.callGreen) { DeviceCallRepository.placeCall(ctx, target.number, 1); onRefresh() } }
                                    item { AiCardBtn("WA", p.whatsappGreen) { DeviceCallRepository.openWhatsApp(ctx, target.number, false) } }
                                    item {
                                        AiCardBtn("PDF", p.accent) {
                                            val norm = DeviceCallRepository.normalizeNumber(target.number)
                                            val hist = recents.filter { DeviceCallRepository.normalizeNumber(it.number) == norm }
                                            PdfHistoryExporter.exportAndShare(ctx, target.name, target.number, hist)
                                        }
                                    }
                                    item { AiCardBtn(if (target.isBlocked) "Unblock" else "Block", p.endRed) { onToggleBlock(target.number) } }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Input bar + Voice Mic + Send
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            shape = CircleShape,
            color = p.surface,
            border = BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (input.isEmpty()) {
                        Text(
                            text = if (isHacker) "SRS://AI> enter command..." else "Ask SRS AI (e.g. call Arbaz)",
                            color = p.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = if (isHacker) FontFamily.Monospace else FontFamily.Default
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 14.sp, fontFamily = if (isHacker) FontFamily.Monospace else FontFamily.Default),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak command (e.g. Arbaz ko call karo)")
                    }
                    try {
                        voiceLauncher.launch(intent)
                    } catch (_: Exception) {
                        Toast.makeText(ctx, "Voice recognizer not available on device", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice Command", tint = p.accent)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(p.activePillBg)
                        .clickable { sendQuery(input) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Send", tint = p.activePillText, modifier = Modifier.size(18.dp))
                }
            }
        }
        Text(
            text = "srs.darkspace",
            color = p.textSecondary.copy(alpha = 0.55f),
            fontSize = 10.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun AiCardBtn(label: String, tint: Color, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
