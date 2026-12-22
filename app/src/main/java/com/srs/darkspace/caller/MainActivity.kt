package com.srs.darkspace.caller

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.srs.darkspace.caller.data.*
import com.srs.darkspace.caller.ui.ContactProfileScreen
import com.srs.darkspace.caller.ui.SrsAiScreen
import com.srs.darkspace.caller.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

private enum class MainTab { RECENT, CONTACTS, SETTINGS }
private enum class RecentFilter { ALL, MISSED }
private data class SelectedProfile(val name: String, val number: String, val photoUri: String?)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialSettings = SrsPrefs.load(this)
        val openDialpadOnLaunch = intent?.getBooleanExtra("open_dialpad", false) == true

        setContent {
            var settings by remember { mutableStateOf(initialSettings) }
            var showSplash by remember { mutableStateOf(!openDialpadOnLaunch) }

            val palette = paletteFor(settings.themeId)
            LaunchedEffect(settings.themeId) {
                window.statusBarColor = palette.backgroundGlow.toArgb()
                window.navigationBarColor = palette.background.toArgb()
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !palette.isDark
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !palette.isDark
            }

            LaunchedEffect(Unit) {
                if (showSplash) {
                    delay(1000)
                    showSplash = false
                }
            }

            SrsCallerTheme(settings.themeId) {
                if (showSplash) {
                    SplashScreen()
                } else {
                    MainCallerShell(
                        settings = settings,
                        initialOpenDialpad = openDialpadOnLaunch,
                        onUpdateSettings = { next ->
                            settings = next
                            SrsPrefs.save(this, next)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    val p = LocalSrsPalette.current
    Box(modifier = Modifier.fillMaxSize().background(p.bgBrush).padding(32.dp)) {
        Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .border(2.dp, p.borderAccent, CircleShape)
                    .background(p.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null, tint = p.accent, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("SRS Caller", color = p.textPrimary, fontSize = 30.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(p.badgeTag, color = p.accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.6.sp)
        }
        Text(
            text = "Powered by srs.darkspace",
            color = p.textSecondary.copy(alpha = 0.75f),
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainCallerShell(
    settings: SrsSettings,
    initialOpenDialpad: Boolean,
    onUpdateSettings: (SrsSettings) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val p = LocalSrsPalette.current

    var activeTab by remember { mutableStateOf(MainTab.RECENT) }
    var recentFilter by remember { mutableStateOf(RecentFilter.ALL) }
    var showKeypad by remember { mutableStateOf(initialOpenDialpad) }
    var dialedNumber by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf<SelectedProfile?>(null) }
    var showSrsAi by remember { mutableStateOf(false) }
    var showMyCard by remember { mutableStateOf(false) }
    var showOnlyStarred by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }

    var rawRecents by remember { mutableStateOf<List<RecentCallItem>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    var sims by remember { mutableStateOf<List<SimInfoItem>>(emptyList()) }
    var hasPermissions by remember { mutableStateOf(false) }

    fun refreshData() {
        rawRecents = DeviceCallRepository.loadRecentCalls(context)
        contacts = DeviceCallRepository.loadContacts(context)
        sims = DeviceCallRepository.loadActiveSims(context)
    }

    // Instant refresh every time user returns to the app after a call!
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshData()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermissions = result.values.any { it }
        refreshData()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshData() }

    LaunchedEffect(Unit) {
        val perms = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE
        ) + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
        permLauncher.launch(perms)
    }

    // Full-screen SRS AI Assistant
    if (showSrsAi) {
        SrsAiScreen(
            contacts = contacts,
            recents = rawRecents,
            settings = settings,
            onBack = { showSrsAi = false; refreshData() },
            onThemeChange = { next -> onUpdateSettings(settings.copy(themeId = next)) },
            onToggleBlock = { num ->
                val norm = DeviceCallRepository.normalizeNumber(num)
                val isBlocked = settings.blockedNumbers.any { DeviceCallRepository.normalizeNumber(it) == norm }
                val updated = if (isBlocked) settings.blockedNumbers.filterNot { DeviceCallRepository.normalizeNumber(it) == norm }.toSet()
                else settings.blockedNumbers + num
                onUpdateSettings(settings.copy(blockedNumbers = updated))
            },
            onRefresh = { refreshData() }
        )
        return
    }

    // If full-screen Contact Profile is open, show it!
    selectedProfile?.let { prof ->
        val historyForPerson = remember(rawRecents, prof.number) {
            val target = DeviceCallRepository.normalizeNumber(prof.number)
            rawRecents.filter { DeviceCallRepository.normalizeNumber(it.number) == target }
        }
        val isBlocked = settings.blockedNumbers.any {
            DeviceCallRepository.normalizeNumber(it) == DeviceCallRepository.normalizeNumber(prof.number)
        }
        ContactProfileScreen(
            name = prof.name,
            number = prof.number,
            photoUri = prof.photoUri,
            allHistory = historyForPerson,
            isBlocked = isBlocked,
            onBack = { selectedProfile = null; refreshData() },
            onCallSim = { slot ->
                DeviceCallRepository.placeCall(context, prof.number, slot)
                refreshData()
            },
            onWhatsApp = { biz -> DeviceCallRepository.openWhatsApp(context, prof.number, biz) },
            onSms = { DeviceCallRepository.openSms(context, prof.number) },
            onEditContact = { DeviceCallRepository.openEditOrAddContact(context, prof.number, prof.name) },
            onToggleBlock = {
                val updated = if (isBlocked) {
                    settings.blockedNumbers.filterNot {
                        DeviceCallRepository.normalizeNumber(it) == DeviceCallRepository.normalizeNumber(prof.number)
                    }.toSet()
                } else settings.blockedNumbers + prof.number
                onUpdateSettings(settings.copy(blockedNumbers = updated))
            },
            onShare = { DeviceCallRepository.shareContact(context, prof.name, prof.number) },
            onCopy = { DeviceCallRepository.copyToClipboard(context, prof.name, prof.number) },
            onClearHistory = {
                DeviceCallRepository.deleteCallLogForNumber(context, prof.number)
                refreshData()
                selectedProfile = null
            }
        )
        return
    }

    val groupedRecents = remember(rawRecents, recentFilter, searchQuery) {
        val byType = if (recentFilter == RecentFilter.MISSED) rawRecents.filter { it.callType == CallLog.Calls.MISSED_TYPE } else rawRecents
        DeviceCallRepository.groupRecentCalls(byType).filter {
            searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) || it.number.contains(searchQuery)
        }
    }

    val filteredContacts = remember(contacts, searchQuery, showOnlyStarred) {
        contacts.filter {
            (!showOnlyStarred || it.isStarred) &&
                (searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) || it.number.contains(searchQuery))
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(p.bgBrush)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: [SRS AI Branded Orb] — [Search Contacts] — [Existing Settings Tune Icon]
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Branded Theme-Reactive SRS AI Glowing Orb
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(p.surface)
                        .border(1.5.dp, p.borderAccent, CircleShape)
                        .clickable { showSrsAi = true },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(35.dp)
                            .clip(CircleShape)
                            .border(0.8.dp, p.accent.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = "SRS AI",
                                tint = p.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "SRS",
                                color = p.accent,
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 8.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                // Center: Search Bar
                Surface(modifier = Modifier.weight(1f), shape = CircleShape, color = p.surface, border = BorderStroke(1.dp, p.border)) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) Text("Search contacts & numbers", color = p.textSecondary, fontSize = 13.5.sp, maxLines = 1)
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = p.textPrimary, fontSize = 13.5.sp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = p.textSecondary, modifier = Modifier.size(18.dp).clickable { searchQuery = "" })
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                // Right: Existing Settings Icon (Tune sliders)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (activeTab == MainTab.SETTINGS) p.activePillBg else p.surface)
                        .border(1.dp, p.borderAccent.copy(alpha = 0.55f), CircleShape)
                        .clickable { activeTab = if (activeTab == MainTab.SETTINGS) MainTab.RECENT else MainTab.SETTINGS },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = "Settings",
                        tint = if (activeTab == MainTab.SETTINGS) p.activePillText else p.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    MainTab.RECENT -> RecentCallsTab(
                        items = groupedRecents,
                        filter = recentFilter,
                        onFilterChange = { recentFilter = it },
                        hasPermissions = hasPermissions,
                        onGrantClick = {
                            permLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE))
                        },
                        onCall = { DeviceCallRepository.placeCall(context, it); refreshData() },
                        onOpenProfile = { c -> selectedProfile = SelectedProfile(c.name, c.number, c.photoUri) }
                    )

                    MainTab.CONTACTS -> ContactsTab(
                        contacts = filteredContacts,
                        totalCount = contacts.size,
                        showOnlyStarred = showOnlyStarred,
                        onMyCardClick = { showMyCard = true },
                        onGroupsClick = { showOnlyStarred = !showOnlyStarred },
                        onCall = { DeviceCallRepository.placeCall(context, it); refreshData() },
                        onOpenProfile = { c -> selectedProfile = SelectedProfile(c.name, c.number, c.photoUri) }
                    )

                    MainTab.SETTINGS -> SettingsTab(
                        settings = settings,
                        rawRecents = rawRecents,
                        onUpdateSettings = onUpdateSettings,
                        onOpenBlocked = { showBlockedSheet = true },
                        onSetDefaultDialer = { requestDefaultDialer(context, roleLauncher::launch) }
                    )
                }
            }
        }

        // Bottom Floating Capsule Nav: ONLY 3 ITEMS (Dialpad, Recent, Contacts)!
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            shape = CircleShape,
            color = p.surface,
            border = BorderStroke(1.dp, p.borderAccent.copy(alpha = if (p.isDark) 0.45f else 0.15f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = { showKeypad = true }) {
                    Icon(Icons.Rounded.Dialpad, contentDescription = "Keypad", tint = p.accent)
                }
                CapsuleNavItem("Recent", Icons.Rounded.History, activeTab == MainTab.RECENT) { activeTab = MainTab.RECENT }
                CapsuleNavItem("Contacts", Icons.Rounded.PeopleOutline, activeTab == MainTab.CONTACTS) { activeTab = MainTab.CONTACTS }
            }
        }

        // Centered Fixed-Height Dialpad with Paste & Live Matching Strip
        if (showKeypad) {
            ModalBottomSheet(
                onDismissRequest = { showKeypad = false },
                containerColor = p.surface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                val matched = remember(dialedNumber, contacts, rawRecents) {
                    if (dialedNumber.length < 2) emptyList()
                    else {
                        val digits = dialedNumber.filter { it.isDigit() }
                        val fromContacts = contacts.filter {
                            it.number.filter { c -> c.isDigit() }.contains(digits) || it.name.contains(dialedNumber, ignoreCase = true)
                        }.map { it.name to it.number }
                        val fromRecents = rawRecents.filter {
                            it.number.filter { c -> c.isDigit() }.contains(digits)
                        }.map { it.name to it.number }
                        (fromContacts + fromRecents).distinctBy { DeviceCallRepository.normalizeNumber(it.second) }.take(8)
                    }
                }
                DialpadSheet(
                    number = dialedNumber,
                    matches = matched,
                    sims = sims,
                    showWhatsApp = settings.whatsappOnDialpad,
                    onDigit = { dialedNumber += it },
                    onBackspace = { if (dialedNumber.isNotEmpty()) dialedNumber = dialedNumber.dropLast(1) },
                    onPaste = {
                        val pasted = DeviceCallRepository.pastePhoneFromClipboard(context)
                        if (pasted != null) dialedNumber = pasted
                        else Toast.makeText(context, "Clipboard has no phone number", Toast.LENGTH_SHORT).show()
                    },
                    onSelectMatch = { num -> dialedNumber = num },
                    onCallSim = { slot ->
                        if (dialedNumber.isNotBlank()) {
                            DeviceCallRepository.placeCall(context, dialedNumber, slot)
                            showKeypad = false
                            refreshData()
                        }
                    },
                    onWhatsApp = { if (dialedNumber.isNotBlank()) DeviceCallRepository.openWhatsApp(context, dialedNumber) },
                    onAddContact = { DeviceCallRepository.openAddContact(context, dialedNumber) }
                )
            }
        }

        if (showMyCard) {
            AlertDialog(
                onDismissRequest = { showMyCard = false },
                containerColor = p.surface,
                title = { Text("My Contact Card", color = p.textPrimary, fontFamily = FontFamily.Serif) },
                text = {
                    Column {
                        Text("SRS Caller User", color = p.accent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("SIMs detected: ${sims.size.coerceAtLeast(1)}", color = p.textSecondary, fontSize = 13.sp)
                        Text("Brand: srs.darkspace", color = p.textSecondary, fontSize = 12.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showMyCard = false }) { Text("Close", color = p.accent) } }
            )
        }

        if (showBlockedSheet) {
            ModalBottomSheet(onDismissRequest = { showBlockedSheet = false }, containerColor = p.surface, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                BlockedNumbersSheet(
                    blocked = settings.blockedNumbers.toList(),
                    onAdd = { num -> if (num.isNotBlank()) onUpdateSettings(settings.copy(blockedNumbers = settings.blockedNumbers + num.trim())) },
                    onRemove = { num -> onUpdateSettings(settings.copy(blockedNumbers = settings.blockedNumbers - num)) }
                )
            }
        }
    }
}

@Composable
private fun AvatarCircle(name: String, photoUri: String?, isMissed: Boolean, sizeDp: Int = 44) {
    val ctx = LocalContext.current
    val p = LocalSrsPalette.current
    val bitmap = remember(photoUri) { DeviceCallRepository.loadBitmapFromUri(ctx, photoUri) }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(p.surfaceAlt)
            .border(1.dp, if (isMissed) p.endRed.copy(alpha = 0.5f) else p.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap.asImageBitmap(), contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
        } else {
            Text(name.firstOrNull()?.uppercase() ?: "#", color = if (isMissed) p.endRed else p.accent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun CapsuleNavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val p = LocalSrsPalette.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) p.activePillBg else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) p.activePillText else p.textSecondary, modifier = Modifier.size(18.dp))
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Text(label, color = p.activePillText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RecentCallsTab(
    items: List<RecentCallItem>,
    filter: RecentFilter,
    onFilterChange: (RecentFilter) -> Unit,
    hasPermissions: Boolean,
    onGrantClick: () -> Unit,
    onCall: (String) -> Unit,
    onOpenProfile: (RecentCallItem) -> Unit
) {
    val p = LocalSrsPalette.current
    val fmt = remember { SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Recents", color = p.textPrimary, fontSize = 26.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium)
            Row(modifier = Modifier.clip(CircleShape).background(p.surface).border(1.dp, p.border, CircleShape).padding(3.dp)) {
                FilterPill("All", filter == RecentFilter.ALL) { onFilterChange(RecentFilter.ALL) }
                FilterPill("Missed", filter == RecentFilter.MISSED) { onFilterChange(RecentFilter.MISSED) }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border)) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = p.textSecondary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (!hasPermissions) "Allow Call & Contact Access" else if (filter == RecentFilter.MISSED) "No missed calls" else "No recent calls",
                            color = p.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp
                        )
                        if (!hasPermissions) {
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = onGrantClick, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = p.activePillBg)) {
                                Text("Grant Permissions", color = p.activePillText)
                            }
                        }
                    }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 105.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items, key = { "${it.id}-${it.dateMillis}" }) { call ->
                val isMissed = call.callType == CallLog.Calls.MISSED_TYPE
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, if (isMissed) p.endRed.copy(alpha = 0.35f) else p.border),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenProfile(call) }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(call.name, call.photoUri, isMissed, 44)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (call.count > 1) "${call.name} (${call.count})" else call.name,
                                color = if (isMissed) p.endRed else p.textPrimary,
                                fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            val typeLabel = when (call.callType) {
                                CallLog.Calls.INCOMING_TYPE -> "↙ In"
                                CallLog.Calls.OUTGOING_TYPE -> "↗ Out"
                                CallLog.Calls.MISSED_TYPE -> "Missed"
                                else -> "Call"
                            }
                            val simBadge = call.simSlot?.let { " · S$it" } ?: ""
                            val dur = DeviceCallRepository.formatDuration(call.durationSec)
                            Text(
                                text = "$typeLabel$simBadge · ${fmt.format(Date(call.dateMillis))}" + if (dur.isNotEmpty()) " · $dur" else "",
                                color = p.textSecondary, fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = { onCall(call.number) }) {
                            Icon(Icons.Rounded.Call, contentDescription = "Call", tint = p.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalSrsPalette.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) p.activePillBg else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (selected) p.activePillText else p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ContactsTab(
    contacts: List<ContactEntry>,
    totalCount: Int,
    showOnlyStarred: Boolean,
    onMyCardClick: () -> Unit,
    onGroupsClick: () -> Unit,
    onCall: (String) -> Unit,
    onOpenProfile: (ContactEntry) -> Unit
) {
    val p = LocalSrsPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 105.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth().clickable { onMyCardClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = p.accent)
                        Spacer(Modifier.width(12.dp))
                        Text("My contact card", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textSecondary)
                    }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    Row(modifier = Modifier.fillMaxWidth().clickable { onGroupsClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = p.accent)
                        Spacer(Modifier.width(12.dp))
                        Text(if (showOnlyStarred) "Showing Favourites (tap for All)" else "Favourites & Groups", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("All Contacts (${contacts.size} / $totalCount)", color = p.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
        }
        items(contacts, key = { "${it.id}-${it.number}" }) { contact ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth().clickable { onOpenProfile(contact) }
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    AvatarCircle(contact.name, contact.photoUri, false, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.name, color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(contact.number, color = p.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    if (contact.isStarred) Icon(Icons.Rounded.Star, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                    IconButton(onClick = { onCall(contact.number) }) {
                        Icon(Icons.Rounded.Call, contentDescription = "Call", tint = p.accent, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DialpadSheet(
    number: String,
    matches: List<Pair<String, String>>,
    sims: List<SimInfoItem>,
    showWhatsApp: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onPaste: () -> Unit,
    onSelectMatch: (String) -> Unit,
    onCallSim: (Int?) -> Unit,
    onWhatsApp: () -> Unit,
    onAddContact: () -> Unit
) {
    val p = LocalSrsPalette.current
    val keys = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fixed-height live matching strip (prevents keypad jumping up/down!)
        Box(modifier = Modifier.fillMaxWidth().height(54.dp), contentAlignment = Alignment.Center) {
            if (matches.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    items(matches) { (mName, mNum) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = p.surfaceAlt,
                            border = BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { onSelectMatch(mNum) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(mName, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(mNum, color = p.accent, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // Fixed-height centered number display + Paste + Backspace
        Box(modifier = Modifier.fillMaxWidth().height(54.dp), contentAlignment = Alignment.Center) {
            IconButton(onClick = onPaste, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = p.accent, modifier = Modifier.size(20.dp))
            }
            Text(
                text = if (number.isEmpty()) "Enter number" else number,
                color = if (number.isEmpty()) p.textSecondary else p.textPrimary,
                fontSize = 26.sp,
                fontFamily = FontFamily.Serif,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp)
            )
            if (number.isNotEmpty()) {
                IconButton(onClick = onBackspace, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Icon(Icons.Rounded.Backspace, contentDescription = "Delete", tint = p.textPrimary)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        keys.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (digit, sub) ->
                    Surface(
                        modifier = Modifier.weight(1f).height(56.dp).clickable { onDigit(digit) },
                        shape = RoundedCornerShape(18.dp),
                        color = p.surfaceAlt,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(digit, color = p.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                            if (sub.isNotEmpty()) Text(sub, color = p.textSecondary, fontSize = 10.sp, letterSpacing = 1.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(p.surfaceAlt)
                    .border(1.dp, p.border, CircleShape)
                    .clickable { onAddContact() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = "Add Contact", tint = p.textPrimary, modifier = Modifier.size(20.dp))
            }
            if (sims.size >= 2) {
                Button(onClick = { onCallSim(0) }, modifier = Modifier.weight(1f).height(50.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = p.callGreen)) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SIM 1", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(onClick = { onCallSim(1) }, modifier = Modifier.weight(1f).height(50.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = p.callGreen)) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SIM 2", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            } else {
                Button(onClick = { onCallSim(null) }, modifier = Modifier.weight(1f).height(50.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = p.callGreen)) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CALL", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
            if (showWhatsApp) {
                Box(modifier = Modifier.size(50.dp).clip(CircleShape).background(p.whatsappGreen).clickable { onWhatsApp() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Chat, contentDescription = "WhatsApp", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun BlockedNumbersSheet(blocked: List<String>, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    val p = LocalSrsPalette.current
    var input by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Blocked Numbers", color = p.textPrimary, fontSize = 20.sp, fontFamily = FontFamily.Serif)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = p.surfaceAlt, border = BorderStroke(1.dp, p.border)) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (input.isEmpty()) Text("Enter number to block", color = p.textSecondary, fontSize = 13.sp)
                    BasicTextField(value = input, onValueChange = { input = it }, textStyle = TextStyle(color = p.textPrimary, fontSize = 14.sp), modifier = Modifier.fillMaxWidth())
                }
            }
            Button(onClick = { onAdd(input); input = "" }, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = p.endRed)) {
                Text("Block", color = Color.White)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (blocked.isEmpty()) {
            Text("No blocked numbers yet.", color = p.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 24.dp))
        } else {
            blocked.forEach { num ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(num, color = p.textPrimary, fontFamily = FontFamily.Monospace)
                    TextButton(onClick = { onRemove(num) }) { Text("Unblock", color = p.accent) }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SettingsTab(
    settings: SrsSettings,
    rawRecents: List<RecentCallItem>,
    onUpdateSettings: (SrsSettings) -> Unit,
    onOpenBlocked: () -> Unit,
    onSetDefaultDialer: () -> Unit
) {
    val p = LocalSrsPalette.current
    val totalMin = remember(rawRecents) { rawRecents.sumOf { it.durationSec } / 60L }
    val missedCount = remember(rawRecents) { rawRecents.count { it.callType == CallLog.Calls.MISSED_TYPE } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 115.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", color = p.textPrimary, fontSize = 30.sp, fontFamily = FontFamily.Serif)
            Text(p.badgeTag, color = p.accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.2.sp)
        }
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.borderAccent.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatCell("${rawRecents.size}", "Total Calls")
                    StatCell("${totalMin}m", "Talk Time")
                    StatCell("$missedCount", "Missed")
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth().clickable { onSetDefaultDialer() }) {
                Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = p.accent)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Set as Default Phone App", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Enable SRS Caller full in-call screen & call blocking", color = p.textSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textSecondary)
                }
            }
        }
        item {
            Text("Appearance Themes", color = p.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column {
                    SrsThemeId.entries.forEachIndexed { idx, theme ->
                        Row(modifier = Modifier.fillMaxWidth().clickable { onUpdateSettings(settings.copy(themeId = theme)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = theme == settings.themeId, onClick = { onUpdateSettings(settings.copy(themeId = theme)) }, colors = RadioButtonDefaults.colors(selectedColor = p.accent))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(theme.label, color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(theme.subtitle, color = p.textSecondary, fontSize = 12.sp)
                            }
                        }
                        if (idx < SrsThemeId.entries.lastIndex) HorizontalDivider(color = p.border, thickness = 1.dp)
                    }
                }
            }
        }
        item {
            Text("Advanced Calling & Gestures", color = p.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column {
                    ToggleRow("Raise to Ear", "Proximity sensor screen auto-off during calls", settings.raiseToEar) { onUpdateSettings(settings.copy(raiseToEar = it)) }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    ToggleRow("Flip to Mute", "Place phone face-down to mute call", settings.flipToMute) { onUpdateSettings(settings.copy(flipToMute = it)) }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    ToggleRow("Vibrate on Answer / End", "Haptic feedback when call connects or ends", settings.vibrateOnConnect) { onUpdateSettings(settings.copy(vibrateOnConnect = it)) }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    ToggleRow("WhatsApp Enhancement", "Show quick WhatsApp button on dialpad", settings.whatsappOnDialpad) { onUpdateSettings(settings.copy(whatsappOnDialpad = it)) }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    ToggleRow("Flash for Calls", "Flash LED alert on incoming call", settings.flashForCalls) { onUpdateSettings(settings.copy(flashForCalls = it)) }
                    HorizontalDivider(color = p.border, thickness = 1.dp)
                    Row(modifier = Modifier.fillMaxWidth().clickable { onOpenBlocked() }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Block, contentDescription = null, tint = p.endRed)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Blocked Numbers", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("${settings.blockedNumbers.size} numbers blocked", color = p.textSecondary, fontSize = 12.sp)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textSecondary)
                    }
                }
            }
        }
        item {
            Box(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                Text("© SRS Caller v5.0 | Powered by srs.darkspace", color = p.textSecondary.copy(alpha = 0.75f), fontSize = 11.sp, letterSpacing = 0.5.sp)
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    val p = LocalSrsPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.accent, fontSize = 22.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text(label, color = p.textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalSrsPalette.current
    Row(modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = p.textSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = p.activePillText, checkedTrackColor = p.activePillBg))
    }
}

private fun requestDefaultDialer(context: Context, launch: (Intent) -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            if (!roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
            }
        }
    } else {
        val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
            putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
        }
        launch(intent)
    }
}
