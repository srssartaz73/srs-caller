package com.srs.darkspace.caller.data

import android.content.Context
import com.srs.darkspace.caller.ui.theme.SrsThemeId

data class SrsSettings(
    val themeId: SrsThemeId = SrsThemeId.ROYAL_GOLD,
    val flashForCalls: Boolean = false,
    val whatsappOnDialpad: Boolean = true,
    val raiseToEar: Boolean = true,
    val flipToMute: Boolean = false,
    val vibrateOnConnect: Boolean = true,
    val callTimeReminder: Boolean = false,
    val fullScreenCallerId: Boolean = true,
    val blockedNumbers: Set<String> = emptySet()
)

object SrsPrefs {
    private const val PREF_NAME = "srs_caller_prefs"

    fun load(context: Context): SrsSettings {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val theme = runCatching {
            SrsThemeId.valueOf(sp.getString("theme_id", SrsThemeId.ROYAL_GOLD.name)!!)
        }.getOrDefault(SrsThemeId.ROYAL_GOLD)
        return SrsSettings(
            themeId = theme,
            flashForCalls = sp.getBoolean("flash_for_calls", false),
            whatsappOnDialpad = sp.getBoolean("whatsapp_dialpad", true),
            raiseToEar = sp.getBoolean("raise_to_ear", true),
            flipToMute = sp.getBoolean("flip_to_mute", false),
            vibrateOnConnect = sp.getBoolean("vibrate_connect", true),
            callTimeReminder = sp.getBoolean("call_time_reminder", false),
            fullScreenCallerId = sp.getBoolean("fullscreen_caller_id", true),
            blockedNumbers = sp.getStringSet("blocked_numbers", emptySet())?.toSet() ?: emptySet()
        )
    }

    fun save(context: Context, settings: SrsSettings) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString("theme_id", settings.themeId.name)
            .putBoolean("flash_for_calls", settings.flashForCalls)
            .putBoolean("whatsapp_dialpad", settings.whatsappOnDialpad)
            .putBoolean("raise_to_ear", settings.raiseToEar)
            .putBoolean("flip_to_mute", settings.flipToMute)
            .putBoolean("vibrate_connect", settings.vibrateOnConnect)
            .putBoolean("call_time_reminder", settings.callTimeReminder)
            .putBoolean("fullscreen_caller_id", settings.fullScreenCallerId)
            .putStringSet("blocked_numbers", settings.blockedNumbers)
            .apply()
    }
}
