package com.srs.darkspace.caller.data

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.widget.Toast

object DeviceCallRepository {

    fun normalizeNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    @SuppressLint("MissingPermission")
    fun loadActiveSims(context: Context): List<SimInfoItem> {
        return try {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val active = subMgr?.activeSubscriptionInfoList.orEmpty()
            active.sortedBy { it.simSlotIndex }.map {
                SimInfoItem(
                    slotIndex = it.simSlotIndex,
                    displayName = "SIM ${it.simSlotIndex + 1}",
                    carrierName = it.carrierName?.toString()?.takeIf { c -> c.isNotBlank() } ?: "Mobile"
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun resolveContactInfo(context: Context, number: String): Pair<String?, String?> {
        if (number.isBlank()) return null to null
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_URI
                ),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) to c.getString(1) else null to null
            } ?: (null to null)
        } catch (_: Exception) {
            null to null
        }
    }

    fun resolveContactName(context: Context, number: String): String? =
        resolveContactInfo(context, number).first

    fun loadBitmapFromUri(context: Context, uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildSimAccountMap(context: Context): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            val accounts = telecom?.callCapablePhoneAccounts.orEmpty()
            accounts.forEachIndexed { idx, handle ->
                map[handle.id] = idx + 1
            }
        } catch (_: Exception) {}
        return map
    }

    @SuppressLint("MissingPermission")
    fun loadRecentCalls(context: Context, limit: Int = 300): List<RecentCallItem> {
        val list = mutableListOf<RecentCallItem>()
        val simMap = buildSimAccountMap(context)
        try {
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.PHONE_ACCOUNT_ID,
                CallLog.Calls.CACHED_PHOTO_URI
            )
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val accIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
                val photoIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_PHOTO_URI)

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val number = cursor.getString(numIdx) ?: "Unknown"
                    val cachedName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: number
                    val accId = if (accIdx >= 0) cursor.getString(accIdx) else null
                    val simSlot = accId?.let { simMap[it] }
                    val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    list.add(
                        RecentCallItem(
                            id = cursor.getLong(idIdx),
                            name = cachedName,
                            number = number,
                            callType = cursor.getInt(typeIdx),
                            dateMillis = cursor.getLong(dateIdx),
                            durationSec = cursor.getLong(durIdx),
                            simSlot = simSlot,
                            photoUri = photoUri
                        )
                    )
                    count++
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return list
    }

    fun groupRecentCalls(raw: List<RecentCallItem>): List<RecentCallItem> {
        if (raw.isEmpty()) return emptyList()
        val grouped = mutableListOf<RecentCallItem>()
        for (item in raw) {
            val prev = grouped.lastOrNull()
            if (prev != null &&
                normalizeNumber(prev.number) == normalizeNumber(item.number) &&
                prev.callType == item.callType
            ) {
                grouped[grouped.lastIndex] = prev.copy(count = prev.count + 1)
            } else {
                grouped.add(item)
            }
        }
        return grouped
    }

    @SuppressLint("MissingPermission")
    fun loadContacts(context: Context): List<ContactEntry> {
        val seen = LinkedHashMap<String, ContactEntry>()
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.STARRED,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.STARRED} DESC, ${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val starIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val number = cursor.getString(numIdx) ?: continue
                    val starred = cursor.getInt(starIdx) == 1
                    val photo = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    val key = "$id-${normalizeNumber(number)}"
                    if (!seen.containsKey(key)) {
                        seen[key] = ContactEntry(id, name, number, starred, photo)
                    }
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return seen.values.toList()
    }

    @SuppressLint("MissingPermission")
    fun placeCall(context: Context, number: String, simSlotIndex: Int? = null) {
        val clean = number.trim()
        if (clean.isEmpty()) return
        val uri = Uri.fromParts("tel", clean, null)
        try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            val extras = android.os.Bundle()
            if (simSlotIndex != null && telecom != null) {
                val accounts = telecom.callCapablePhoneAccounts
                if (simSlotIndex in accounts.indices) {
                    extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accounts[simSlotIndex])
                }
            }
            telecom?.placeCall(uri, extras)
        } catch (_: SecurityException) {
            val intent = Intent(Intent.ACTION_CALL, uri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                context.startActivity(Intent(Intent.ACTION_DIAL, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            }
        }
    }

    fun openWhatsApp(context: Context, number: String, business: Boolean = false) {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) return
        val withCountry = if (digits.length == 10) "91$digits" else digits
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$withCountry")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            setPackage(if (business) "com.whatsapp.w4b" else "com.whatsapp")
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$withCountry")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            } catch (_: Exception) {}
        }
    }

    fun openSms(context: Context, number: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
        } catch (_: Exception) {}
    }

    fun openAddContact(context: Context, number: String, suggestedName: String = "") {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, number)
            if (suggestedName.isNotBlank() && suggestedName != number) {
                putExtra(ContactsContract.Intents.Insert.NAME, suggestedName)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open Contacts app", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("MissingPermission")
    fun openEditOrAddContact(context: Context, number: String, name: String) {
        try {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            val contactId: Long? = context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null,
                null,
                null
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }

            if (contactId != null) {
                val editUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
                context.startActivity(Intent(Intent.ACTION_EDIT, editUri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            } else {
                openAddContact(context, number, name)
            }
        } catch (_: Exception) {
            openAddContact(context, number, name)
        }
    }

    fun shareContact(context: Context, name: String, number: String) {
        val text = if (name.isNotBlank() && name != number) "$name\n$number" else number
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share contact").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
        } catch (_: Exception) {}
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, text))
            Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {}
    }

    fun pastePhoneFromClipboard(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val raw = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: return null
            val cleaned = raw.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
            cleaned.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun deleteCallLogForNumber(context: Context, number: String): Int {
        return try {
            val norm = normalizeNumber(number)
            if (norm.length >= 6) {
                context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    "${CallLog.Calls.NUMBER} LIKE ?",
                    arrayOf("%$norm")
                )
            } else {
                context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    "${CallLog.Calls.NUMBER} = ?",
                    arrayOf(number)
                )
            }
        } catch (_: Exception) {
            0
        }
    }

    fun formatDuration(sec: Long): String {
        if (sec <= 0) return ""
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}
