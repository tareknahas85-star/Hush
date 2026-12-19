package com.tarek.blocknumber

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class BackupSummary(
    val blacklistCount: Int,
    val whitelistCount: Int
)

/**
 * Exports and imports Hush blacklist, whitelist, and preferences as JSON.
 */
object BackupManager {

    fun exportJson(context: Context): String {
        val prefs = Prefs(context)
        val blacklist = BlacklistStore.getInstance(context).getAll()
        val whitelist = WhitelistStore.getInstance(context).getAll()

        val root = JSONObject().apply {
            put("app", "Hush")
            put("version", 3)
            put("exported_at", System.currentTimeMillis())

            put("settings", JSONObject().apply {
                put("blocking_enabled", prefs.blockingEnabled)
                put("protection_mode", prefs.protectionMode.key)
                put("block_unknown", prefs.blockUnknown)
                put("block_hidden", prefs.blockHidden)
                put("block_by_rating", prefs.blockByRating)
                put("block_action", prefs.blockAction.key)
                put("skip_call_log", prefs.skipCallLog)
                put("repeat_caller_bypass", prefs.repeatCallerBypass)
                put("schedule_enabled", prefs.scheduleEnabled)
                put("schedule_start_min", prefs.scheduleStartMinutes)
                put("schedule_end_min", prefs.scheduleEndMinutes)
                put("notify_caller_info", prefs.notifyCallerInfo)
                put("notify_blocked", prefs.notifyBlocked)
                put("auto_update_db", prefs.autoUpdateDb)
                put("spam_db_url", prefs.spamDbUrl)
                put("theme_mode", prefs.themeMode.key)
            })

            put("blacklist", JSONArray().apply {
                blacklist.forEach {
                    put(JSONObject().put("pattern", it.pattern).put("label", it.label))
                }
            })

            put("whitelist", JSONArray().apply {
                whitelist.forEach {
                    put(JSONObject().put("pattern", it.pattern).put("label", it.label))
                }
            })
        }
        return root.toString(2)
    }

    fun importJson(context: Context, json: String): BackupSummary {
        val root = JSONObject(json)
        val prefs = Prefs(context)

        val blacklistEntries = mutableListOf<Pair<String, String>>()
        root.optJSONArray("blacklist")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pattern = obj.optString("pattern").trim()
                if (pattern.isNotEmpty()) {
                    blacklistEntries.add(pattern to obj.optString("label"))
                }
            }
            BlacklistStore.getInstance(context).replaceAll(blacklistEntries)
        }

        val whitelistEntries = mutableListOf<Pair<String, String>>()
        root.optJSONArray("whitelist")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pattern = obj.optString("pattern").trim()
                if (pattern.isNotEmpty()) {
                    whitelistEntries.add(pattern to obj.optString("label"))
                }
            }
            WhitelistStore.getInstance(context).replaceAll(whitelistEntries)
        }

        root.optJSONObject("settings")?.let { s ->
            if (s.has("blocking_enabled")) prefs.blockingEnabled = s.optBoolean("blocking_enabled", true)
            if (s.has("block_unknown")) prefs.blockUnknown = s.optBoolean("block_unknown", true)
            if (s.has("block_hidden")) prefs.blockHidden = s.optBoolean("block_hidden", true)
            if (s.has("block_by_rating")) prefs.blockByRating = s.optBoolean("block_by_rating", true)
            if (s.has("block_action")) prefs.blockAction = BlockAction.fromKey(s.optString("block_action"))
            if (s.has("skip_call_log")) prefs.skipCallLog = s.optBoolean("skip_call_log", false)
            if (s.has("repeat_caller_bypass")) prefs.repeatCallerBypass = s.optBoolean("repeat_caller_bypass", true)
            if (s.has("schedule_enabled")) prefs.scheduleEnabled = s.optBoolean("schedule_enabled", false)
            if (s.has("schedule_start_min")) prefs.scheduleStartMinutes = s.optInt("schedule_start_min", 23 * 60)
            if (s.has("schedule_end_min")) prefs.scheduleEndMinutes = s.optInt("schedule_end_min", 7 * 60)
            if (s.has("notify_caller_info")) prefs.notifyCallerInfo = s.optBoolean("notify_caller_info", true)
            if (s.has("notify_blocked")) prefs.notifyBlocked = s.optBoolean("notify_blocked", false)
            if (s.has("auto_update_db")) prefs.autoUpdateDb = s.optBoolean("auto_update_db", true)
            if (s.has("spam_db_url")) prefs.spamDbUrl = s.optString("spam_db_url")
            if (s.has("theme_mode")) prefs.themeMode = ThemeMode.fromKey(s.optString("theme_mode"))
            prefs.syncModeFromToggles()
        }

        return BackupSummary(
            blacklistCount = blacklistEntries.size,
            whitelistCount = whitelistEntries.size
        )
    }
}
