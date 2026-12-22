package com.srs.darkspace.caller.data

import android.provider.CallLog
import com.srs.darkspace.caller.ui.theme.SrsThemeId
import java.text.SimpleDateFormat
import java.util.*

data class AiActionTarget(
    val name: String,
    val number: String,
    val isBlocked: Boolean = false
)

data class AiChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val actionTarget: AiActionTarget? = null
)

object SrsAiEngine {

    fun processCommand(
        rawQuery: String,
        contacts: List<ContactEntry>,
        recents: List<RecentCallItem>,
        settings: SrsSettings,
        onThemeChange: (SrsThemeId) -> Unit,
        onAutoCall: (String, Int?) -> Unit,
        onOpenWhatsApp: (String) -> Unit,
        onExportPdf: (String, String, List<RecentCallItem>) -> Unit,
        onSaveContact: (String, String) -> Unit,
        onToggleBlock: (String) -> Unit,
        onDeleteHistory: (String) -> Unit
    ): AiChatMessage {
        val q = rawQuery.trim()
        val low = q.lowercase(Locale.getDefault())
        val isHacker = settings.themeId == SrsThemeId.PHANTOM_HACKER
        val prefix = if (isHacker) "SRS://AI> " else ""

        // 1. Theme switching commands
        if (low.contains("theme") || low.contains("hacker") || low.contains("gold") || low.contains("light") || low.contains("slate") || low.contains("mode")) {
            when {
                low.contains("hacker") || low.contains("phantom") -> {
                    onThemeChange(SrsThemeId.PHANTOM_HACKER)
                    return AiChatMessage(isUser = false, text = "${prefix}Phantom Hacker mode activated.")
                }
                low.contains("gold") || low.contains("royal") -> {
                    onThemeChange(SrsThemeId.ROYAL_GOLD)
                    return AiChatMessage(isUser = false, text = "${prefix}SRS Royal Gold theme activated.")
                }
                low.contains("stone") || low.contains("light") || low.contains("white") -> {
                    onThemeChange(SrsThemeId.STONE_LIGHT)
                    return AiChatMessage(isUser = false, text = "${prefix}Stone Light theme activated.")
                }
                low.contains("slate") || low.contains("midnight") || low.contains("blue") -> {
                    onThemeChange(SrsThemeId.MIDNIGHT_SLATE)
                    return AiChatMessage(isUser = false, text = "${prefix}Midnight Slate theme activated.")
                }
            }
        }

        val digitsMatch = Regex("\\+?\\d{6,14}").find(q)?.value

        fun findTarget(queryLower: String): Pair<String, String>? {
            if (digitsMatch != null) {
                val cName = contacts.firstOrNull {
                    DeviceCallRepository.normalizeNumber(it.number) == DeviceCallRepository.normalizeNumber(digitsMatch)
                }?.name ?: digitsMatch
                return cName to digitsMatch
            }
            val cleaned = queryLower
                .replace(Regex("(call|karo|lagao|ko|sim\\s*[12]|se|whatsapp|msg|message|pdf|banao|download|history|block|unblock|delete|clear|number|dikhao|info|ka|ki|ke|save|add)"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length < 2) return null
            val cHit = contacts.firstOrNull { it.name.lowercase().contains(cleaned) }
            if (cHit != null) return cHit.name to cHit.number
            val rHit = recents.firstOrNull { it.name.lowercase().contains(cleaned) }
            if (rHit != null) return rHit.name to rHit.number
            return null
        }

        fun targetCard(pair: Pair<String, String>): AiActionTarget {
            val blocked = settings.blockedNumbers.any {
                DeviceCallRepository.normalizeNumber(it) == DeviceCallRepository.normalizeNumber(pair.second)
            }
            return AiActionTarget(pair.first, pair.second, blocked)
        }

        // 2. Missed calls
        if (low.contains("missed")) {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            val startOfDay = cal.timeInMillis
            val missedAll = recents.filter { it.callType == CallLog.Calls.MISSED_TYPE }
            val missedList = if (low.contains("aaj") || low.contains("today")) {
                missedAll.filter { it.dateMillis >= startOfDay }
            } else missedAll
            val fmt = SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault())
            if (missedList.isEmpty()) {
                return AiChatMessage(isUser = false, text = "${prefix}No missed calls found.")
            }
            val lines = missedList.take(5).joinToString("\n") { "• ${it.name} (${fmt.format(Date(it.dateMillis))})" }
            val latest = missedList.first()
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Missed calls (${missedList.size}):\n$lines",
                actionTarget = targetCard(latest.name to latest.number)
            )
        }

        // 3. Top callers
        if (low.contains("top") || low.contains("jyada") || low.contains("zyada")) {
            val grouped = recents.groupBy { DeviceCallRepository.normalizeNumber(it.number) }
                .values.sortedByDescending { list -> list.sumOf { it.durationSec } }
                .take(5)
            if (grouped.isEmpty()) return AiChatMessage(isUser = false, text = "${prefix}Not enough call data yet.")
            val summary = grouped.mapIndexed { idx, list ->
                val f = list.first()
                val dur = DeviceCallRepository.formatDuration(list.sumOf { it.durationSec }).ifEmpty { "0s" }
                "${idx + 1}. ${f.name} — ${list.size} calls ($dur)"
            }.joinToString("\n")
            val topFirst = grouped.first().first()
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Top Callers:\n$summary",
                actionTarget = targetCard(topFirst.name to topFirst.number)
            )
        }

        // 4. Total calls / stats
        if (low.contains("total") || low.contains("stat") || low.contains("report") || low.contains("talk time")) {
            val totalMin = recents.sumOf { it.durationSec } / 60L
            val inc = recents.count { it.callType == CallLog.Calls.INCOMING_TYPE }
            val out = recents.count { it.callType == CallLog.Calls.OUTGOING_TYPE }
            val mis = recents.count { it.callType == CallLog.Calls.MISSED_TYPE }
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Call Summary:\n• Total: ${recents.size} calls\n• Talk Time: ${totalMin}m\n• In: $inc · Out: $out · Missed: $mis"
            )
        }

        // 5. Save / Add Contact
        if (low.contains("save") || low.contains("add contact") || low.contains("new contact")) {
            if (digitsMatch != null) {
                val suggestedName = q.replace(digitsMatch, "")
                    .replace(Regex("(?i)(save|add|contact|name|number|ko|karo|as)"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                onSaveContact(digitsMatch, suggestedName)
                return AiChatMessage(
                    isUser = false,
                    text = "${prefix}Opening Save Contact for $digitsMatch${if (suggestedName.isNotBlank()) " as '$suggestedName'" else ""}.",
                    actionTarget = targetCard((suggestedName.ifBlank { digitsMatch }) to digitsMatch)
                )
            }
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Type: 'save 9876543210 Rahul' to add a contact directly."
            )
        }

        // 6. PDF Export
        if (low.contains("pdf") || low.contains("download") || low.contains("export")) {
            val target = findTarget(low) ?: return AiChatMessage(
                isUser = false,
                text = "${prefix}Name ya number batayein — e.g. 'Arbaz ka pdf banao' or '7544057313 pdf'."
            )
            val norm = DeviceCallRepository.normalizeNumber(target.second)
            val hist = recents.filter { DeviceCallRepository.normalizeNumber(it.number) == norm }
            onExportPdf(target.first, target.second, hist)
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Exporting branded PDF for ${target.first} (${hist.size} calls)...",
                actionTarget = targetCard(target)
            )
        }

        // 7. Block / Unblock
        if (low.contains("block") || low.contains("unblock")) {
            val target = findTarget(low) ?: return AiChatMessage(
                isUser = false,
                text = "${prefix}Specify name or number to block/unblock (e.g. 'block 198')."
            )
            onToggleBlock(target.second)
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Updated block status for ${target.first} (${target.second}).",
                actionTarget = targetCard(target)
            )
        }

        // 8. Delete history
        if (low.contains("delete") || low.contains("clear")) {
            val target = findTarget(low) ?: return AiChatMessage(
                isUser = false,
                text = "${prefix}Specify contact or number to delete call logs (e.g. 'delete 198')."
            )
            onDeleteHistory(target.second)
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Deleted call history for ${target.first} (${target.second}).",
                actionTarget = targetCard(target)
            )
        }

        // 9. WhatsApp
        if (low.contains("whatsapp") || low.contains("wa ")) {
            val target = findTarget(low) ?: return AiChatMessage(
                isUser = false,
                text = "${prefix}Who should I message on WhatsApp? Try 'Arbaz ko whatsapp karo'."
            )
            onOpenWhatsApp(target.second)
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Opening WhatsApp for ${target.first}...",
                actionTarget = targetCard(target)
            )
        }

        // 10. History lookup
        if (low.contains("history") || low.contains("logs")) {
            val target = findTarget(low) ?: return AiChatMessage(
                isUser = false,
                text = "${prefix}Try: 'Arbaz ki history' or '7544057313 history'."
            )
            val norm = DeviceCallRepository.normalizeNumber(target.second)
            val hist = recents.filter { DeviceCallRepository.normalizeNumber(it.number) == norm }
            val fmt = SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault())
            val lines = hist.take(4).joinToString("\n") {
                val t = when (it.callType) {
                    CallLog.Calls.INCOMING_TYPE -> "In"
                    CallLog.Calls.OUTGOING_TYPE -> "Out"
                    CallLog.Calls.MISSED_TYPE -> "Missed"
                    else -> "Call"
                }
                "• $t · ${fmt.format(Date(it.dateMillis))} · ${DeviceCallRepository.formatDuration(it.durationSec).ifEmpty { "0s" }}"
            }
            return AiChatMessage(
                isUser = false,
                text = "${prefix}${target.first} (${hist.size} calls):\n${lines.ifBlank { "No logs yet." }}",
                actionTarget = targetCard(target)
            )
        }

        // 11. Call command or contact match
        val simSlot: Int? = when {
            low.contains("sim 1") || low.contains("sim1") -> 0
            low.contains("sim 2") || low.contains("sim2") -> 1
            else -> null
        }
        val target = findTarget(low)
        if (target != null) {
            if (low.contains("call") || low.contains("lagao") || low.contains("dial")) {
                onAutoCall(target.second, simSlot)
                return AiChatMessage(
                    isUser = false,
                    text = "${prefix}Calling ${target.first}${simSlot?.let { " via SIM ${it + 1}" } ?: ""}...",
                    actionTarget = targetCard(target)
                )
            }
            return AiChatMessage(
                isUser = false,
                text = "${prefix}Found: ${target.first}\n${target.second}",
                actionTarget = targetCard(target)
            )
        }

        return AiChatMessage(
            isUser = false,
            text = "${prefix}Offline commands I know:\n• call Arbaz / sim 2\n• aaj ke missed calls\n• top callers\n• Arbaz ka pdf\n• save 9876543210 Name\n• block 198 / theme hacker"
        )
    }
}
