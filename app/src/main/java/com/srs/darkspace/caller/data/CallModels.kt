package com.srs.darkspace.caller.data

data class RecentCallItem(
    val id: Long,
    val name: String,
    val number: String,
    val callType: Int,
    val dateMillis: Long,
    val durationSec: Long,
    val count: Int = 1,
    val simSlot: Int? = null,
    val photoUri: String? = null
)

data class ContactEntry(
    val id: String,
    val name: String,
    val number: String,
    val isStarred: Boolean = false,
    val photoUri: String? = null
)

data class SimInfoItem(
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String
)
