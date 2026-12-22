package com.srs.darkspace.caller.ui

import android.provider.CallLog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srs.darkspace.caller.data.DeviceCallRepository
import com.srs.darkspace.caller.data.PdfHistoryExporter
import com.srs.darkspace.caller.data.RecentCallItem
import com.srs.darkspace.caller.ui.theme.LocalSrsPalette
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ContactProfileScreen(
    name: String,
    number: String,
    photoUri: String?,
    allHistory: List<RecentCallItem>,
    isBlocked: Boolean,
    onBack: () -> Unit,
    onCallSim: (Int?) -> Unit,
    onWhatsApp: (Boolean) -> Unit,
    onSms: () -> Unit,
    onEditContact: () -> Unit,
    onToggleBlock: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onClearHistory: () -> Unit
) {
    var showFullHistory by remember { mutableStateOf(false) }

    if (showFullHistory) {
        FullCallHistoryScreen(
            name = name,
            number = number,
            history = allHistory,
            onBack = { showFullHistory = false },
            onClearAll = onClearHistory
        )
        return
    }

    val ctx = LocalContext.current
    val p = LocalSrsPalette.current
    val photoBitmap = remember(photoUri) { DeviceCallRepository.loadBitmapFromUri(ctx, photoUri) }
    val fmt = remember { SimpleDateFormat("dd MMM · h:mm a", Locale.getDefault()) }
    var showMenu by remember { mutableStateOf(false) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgBrush)
            .navigationBarsPadding()
    ) {
        // Top Hero Bar (Back, Actions)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = p.textPrimary)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = p.textPrimary)
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("Copy number") }, onClick = { showMenu = false; onCopy() })
                    DropdownMenuItem(text = { Text("Share contact") }, onClick = { showMenu = false; onShare() })
                    DropdownMenuItem(
                        text = { Text("Download PDF history") },
                        onClick = {
                            showMenu = false
                            PdfHistoryExporter.exportAndShare(ctx, name, number, allHistory)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Clear history", color = Color(0xFFD91E18)) },
                        onClick = { showMenu = false; showConfirmDelete = true }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Avatar + Name
            item {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .border(2.dp, p.borderAccent, CircleShape)
                            .background(p.surfaceAlt),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoBitmap != null) {
                            Image(
                                bitmap = photoBitmap.asImageBitmap(),
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Text(
                                text = name.firstOrNull()?.uppercase() ?: "#",
                                color = p.accent,
                                fontSize = 38.sp,
                                fontFamily = FontFamily.Serif
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = name,
                        color = p.textPrimary,
                        fontSize = 24.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(number, color = p.textSecondary, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // 4 Quick Action Circles (Call, WhatsApp, Edit, Block)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileCircleAction("Call", Icons.Rounded.Call, p.callGreen) { onCallSim(null) }
                    ProfileCircleAction("WhatsApp", Icons.Rounded.Chat, p.whatsappGreen) { onWhatsApp(false) }
                    ProfileCircleAction("Edit", Icons.Rounded.Edit, p.accent) { onEditContact() }
                    ProfileCircleAction(if (isBlocked) "Unblock" else "Block", Icons.Rounded.Block, p.endRed) { onToggleBlock() }
                }
            }

            // Phone card with SIM1 / SIM2 / SMS
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(number, color = p.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                            Text("Mobile · India", color = p.textSecondary, fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick = { onCallSim(0) }) {
                                Text("S1", color = p.callGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            IconButton(onClick = { onCallSim(1) }) {
                                Text("S2", color = p.callGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            IconButton(onClick = onSms) {
                                Icon(Icons.Rounded.Sms, contentDescription = "SMS", tint = p.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            // Recent Call History Card with View All + Download PDF
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Call History (${allHistory.size})", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { PdfHistoryExporter.exportAndShare(ctx, name, number, allHistory) }) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (allHistory.isEmpty()) {
                            Text("No calls yet", color = p.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                        } else {
                            allHistory.take(3).forEach { h ->
                                HistoryRowItem(h, fmt)
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showFullHistory = true }) {
                                Text("View all →", color = p.accent, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = { showConfirmDelete = true }) {
                                Text("Clear history", color = p.endRed, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // WhatsApp Business / Share / Copy card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onWhatsApp(true) }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.BusinessCenter, contentDescription = null, tint = p.whatsappGreen, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("WhatsApp Business", color = p.textPrimary, fontSize = 14.sp)
                        }
                        HorizontalDivider(color = p.border, thickness = 1.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onShare() }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Share contact", color = p.textPrimary, fontSize = 14.sp)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = p.surface,
            title = { Text("Clear call history?", color = p.textPrimary) },
            text = { Text("Delete all call logs for $name?", color = p.textSecondary) },
            confirmButton = {
                TextButton(onClick = { showConfirmDelete = false; onClearHistory() }) {
                    Text("Delete", color = p.endRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) { Text("Cancel", color = p.textPrimary) }
            }
        )
    }
}

@Composable
private fun FullCallHistoryScreen(
    name: String,
    number: String,
    history: List<RecentCallItem>,
    onBack: () -> Unit,
    onClearAll: () -> Unit
) {
    val ctx = LocalContext.current
    val p = LocalSrsPalette.current
    var simFilter by remember { mutableStateOf(0) } // 0=All, 1=SIM1, 2=SIM2
    var typeFilter by remember { mutableStateOf(0) } // 0=All, 1=In, 2=Out, 3=Missed
    var showMenu by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy · h:mm a", Locale.getDefault()) }

    val filtered = remember(history, simFilter, typeFilter) {
        history.filter { item ->
            val simOk = simFilter == 0 || item.simSlot == simFilter
            val typeOk = when (typeFilter) {
                1 -> item.callType == CallLog.Calls.INCOMING_TYPE
                2 -> item.callType == CallLog.Calls.OUTGOING_TYPE
                3 -> item.callType == CallLog.Calls.MISSED_TYPE
                else -> true
            }
            simOk && typeOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgBrush)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = p.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(name, color = p.textPrimary, fontSize = 18.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Call history · ${filtered.size}", color = p.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            IconButton(onClick = { PdfHistoryExporter.exportAndShare(ctx, name, number, filtered) }) {
                Icon(Icons.Rounded.Download, contentDescription = "Download PDF", tint = p.accent)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Filter", tint = p.textPrimary)
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("All calls") }, onClick = { typeFilter = 0; showMenu = false })
                    DropdownMenuItem(text = { Text("Incoming calls") }, onClick = { typeFilter = 1; showMenu = false })
                    DropdownMenuItem(text = { Text("Outgoing calls") }, onClick = { typeFilter = 2; showMenu = false })
                    DropdownMenuItem(text = { Text("Missed calls") }, onClick = { typeFilter = 3; showMenu = false })
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Delete all calls", color = Color(0xFFD91E18)) },
                        onClick = { showMenu = false; onClearAll() }
                    )
                }
            }
        }

        // SIM 1 | SIM 2 | All Filter Pills
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0 to "All", 1 to "SIM 1", 2 to "SIM 2").forEach { (id, lbl) ->
                Surface(
                    shape = CircleShape,
                    color = if (simFilter == id) p.activePillBg else p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.clickable { simFilter = id }
                ) {
                    Text(
                        text = lbl,
                        color = if (simFilter == id) p.activePillText else p.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { "${it.id}-${it.dateMillis}" }) { item ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        HistoryRowItem(item, fmt)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRowItem(h: RecentCallItem, fmt: SimpleDateFormat) {
    val p = LocalSrsPalette.current
    val isMissed = h.callType == CallLog.Calls.MISSED_TYPE
    val typeLbl = when (h.callType) {
        CallLog.Calls.INCOMING_TYPE -> "↙ Incoming"
        CallLog.Calls.OUTGOING_TYPE -> "↗ Outgoing"
        CallLog.Calls.MISSED_TYPE -> "✕ Missed"
        else -> "Call"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(typeLbl, color = if (isMissed) p.endRed else p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(fmt.format(Date(h.dateMillis)), color = p.textSecondary, fontSize = 11.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            h.simSlot?.let {
                Text("SIM $it", color = p.accent, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            Text(DeviceCallRepository.formatDuration(h.durationSec).ifEmpty { "0s" }, color = p.textSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ProfileCircleAction(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    val p = LocalSrsPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(p.surface)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = p.textSecondary, fontSize = 11.sp)
    }
}
