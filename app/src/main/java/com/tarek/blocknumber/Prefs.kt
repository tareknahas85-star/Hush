package com.tarek.blocknumber

import android.content.Context

enum class ProtectionMode(val key: String) {
    STRICT("strict"),
    SMART("smart"),
    BLACKLIST_ONLY("blacklist_only"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): ProtectionMode =
            entries.firstOrNull { it.key == key } ?: STRICT
    }
}

enum class BlockAction(val key: String) {
    REJECT("reject"),
    SILENCE("silence");

    companion object {
        fun fromKey(key: String?): BlockAction =
            entries.firstOrNull { it.key == key } ?: REJECT
    }
}

enum class ThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(
        "block_number_prefs", Context.MODE_PRIVATE
    )

    var blockingEnabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_ENABLED, value).apply()

    var protectionMode: ProtectionMode
        get() = ProtectionMode.fromKey(sp.getString(KEY_PROTECTION_MODE, ProtectionMode.STRICT.key))
        set(value) = sp.edit().putString(KEY_PROTECTION_MODE, value.key).apply()

    /** Block every number that is not in contacts. */
    var blockUnknown: Boolean
        get() = sp.getBoolean(KEY_BLOCK_UNKNOWN, true)
        set(value) {
            sp.edit().putBoolean(KEY_BLOCK_UNKNOWN, value).apply()
            syncModeFromToggles()
        }

    var blockHidden: Boolean
        get() = sp.getBoolean(KEY_BLOCK_HIDDEN, true)
        set(value) {
            sp.edit().putBoolean(KEY_BLOCK_HIDDEN, value).apply()
            syncModeFromToggles()
        }

    /** Block numbers rated negative in the offline spam database. */
    var blockByRating: Boolean
        get() = sp.getBoolean(KEY_BLOCK_BY_RATING, true)
        set(value) {
            sp.edit().putBoolean(KEY_BLOCK_BY_RATING, value).apply()
            syncModeFromToggles()
        }

    fun applyProtectionMode(mode: ProtectionMode) {
        val editor = sp.edit().putString(KEY_PROTECTION_MODE, mode.key)
        when (mode) {
            ProtectionMode.STRICT -> {
                editor.putBoolean(KEY_BLOCK_UNKNOWN, true)
                editor.putBoolean(KEY_BLOCK_HIDDEN, true)
                editor.putBoolean(KEY_BLOCK_BY_RATING, true)
            }
            ProtectionMode.SMART -> {
                editor.putBoolean(KEY_BLOCK_UNKNOWN, false)
                editor.putBoolean(KEY_BLOCK_HIDDEN, true)
                editor.putBoolean(KEY_BLOCK_BY_RATING, true)
            }
            ProtectionMode.BLACKLIST_ONLY -> {
                editor.putBoolean(KEY_BLOCK_UNKNOWN, false)
                editor.putBoolean(KEY_BLOCK_HIDDEN, false)
                editor.putBoolean(KEY_BLOCK_BY_RATING, false)
            }
            ProtectionMode.CUSTOM -> Unit
        }
        editor.apply()
    }

    fun syncModeFromToggles() {
        val u = sp.getBoolean(KEY_BLOCK_UNKNOWN, true)
        val h = sp.getBoolean(KEY_BLOCK_HIDDEN, true)
        val r = sp.getBoolean(KEY_BLOCK_BY_RATING, true)
        val derived = when {
            u && h && r -> ProtectionMode.STRICT
            !u && h && r -> ProtectionMode.SMART
            !u && !h && !r -> ProtectionMode.BLACKLIST_ONLY
            else -> ProtectionMode.CUSTOM
        }
        sp.edit().putString(KEY_PROTECTION_MODE, derived.key).apply()
    }

    var blockAction: BlockAction
        get() = BlockAction.fromKey(sp.getString(KEY_BLOCK_ACTION, BlockAction.REJECT.key))
        set(value) = sp.edit().putString(KEY_BLOCK_ACTION, value.key).apply()

    var skipCallLog: Boolean
        get() = sp.getBoolean(KEY_SKIP_CALL_LOG, false)
        set(value) = sp.edit().putBoolean(KEY_SKIP_CALL_LOG, value).apply()

    var repeatCallerBypass: Boolean
        get() = sp.getBoolean(KEY_REPEAT_BYPASS, true)
        set(value) = sp.edit().putBoolean(KEY_REPEAT_BYPASS, value).apply()

    var repeatCallerWindowMinutes: Int
        get() = sp.getInt(KEY_REPEAT_WINDOW_MIN, 3)
        set(value) = sp.edit().putInt(KEY_REPEAT_WINDOW_MIN, value.coerceIn(1, 30)).apply()

    var scheduleEnabled: Boolean
        get() = sp.getBoolean(KEY_SCHEDULE_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_SCHEDULE_ENABLED, value).apply()

    /** Minutes since midnight (default 23:00). */
    var scheduleStartMinutes: Int
        get() = sp.getInt(KEY_SCHEDULE_START, 23 * 60)
        set(value) = sp.edit().putInt(KEY_SCHEDULE_START, value.coerceIn(0, 1439)).apply()

    /** Minutes since midnight (default 07:00). */
    var scheduleEndMinutes: Int
        get() = sp.getInt(KEY_SCHEDULE_END, 7 * 60)
        set(value) = sp.edit().putInt(KEY_SCHEDULE_END, value.coerceIn(0, 1439)).apply()

    /** Show caller-info notification while the phone rings. */
    var notifyCallerInfo: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_CALLER, true)
        set(value) = sp.edit().putBoolean(KEY_NOTIFY_CALLER, value).apply()

    /** Show a notification when a call is blocked. */
    var notifyBlocked: Boolean
        get() = sp.getBoolean(KEY_NOTIFY_BLOCKED, false)
        set(value) = sp.edit().putBoolean(KEY_NOTIFY_BLOCKED, value).apply()

    var autoUpdateDb: Boolean
        get() = sp.getBoolean(KEY_AUTO_UPDATE, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()

    var lastDbCheck: Long
        get() = sp.getLong(KEY_LAST_DB_CHECK, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_DB_CHECK, value).apply()

    var spamDbUrl: String
        get() = sp.getString(KEY_SPAM_DB_URL, SpamDbUpdater.DEFAULT_BASE_URL)
            ?.takeIf { it.isNotBlank() } ?: SpamDbUpdater.DEFAULT_BASE_URL
        set(value) = sp.edit().putString(
            KEY_SPAM_DB_URL, value.trim().ifEmpty { SpamDbUpdater.DEFAULT_BASE_URL }
        ).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(sp.getString(KEY_THEME_MODE, ThemeMode.DARK.key))
        set(value) = sp.edit().putString(KEY_THEME_MODE, value.key).apply()

    var onboardingDone: Boolean
        get() = sp.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = sp.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var languageChosen: Boolean
        get() = sp.getBoolean(KEY_LANGUAGE_CHOSEN, false)
        set(value) { sp.edit().putBoolean(KEY_LANGUAGE_CHOSEN, value).commit() }

    /** Per-SIM blocking: keyed by PhoneAccountHandle.id, enabled by default. */
    fun simBlockEnabled(simId: String): Boolean =
        sp.getBoolean(KEY_SIM_PREFIX + simId, true)

    fun setSimBlockEnabled(simId: String, value: Boolean) =
        sp.edit().putBoolean(KEY_SIM_PREFIX + simId, value).apply()

    fun toScreeningConfig(): ScreeningConfig = ScreeningConfig(
        blockingEnabled = blockingEnabled,
        blockUnknown = blockUnknown,
        blockHidden = blockHidden,
        blockByRating = blockByRating,
        blockAction = blockAction,
        skipCallLog = skipCallLog,
        repeatCallerBypass = repeatCallerBypass,
        scheduleEnabled = scheduleEnabled,
        scheduleStartMinutes = scheduleStartMinutes,
        scheduleEndMinutes = scheduleEndMinutes,
        notifyCallerInfo = notifyCallerInfo
    )

    companion object {
        private const val KEY_ENABLED = "blocking_enabled"
        private const val KEY_PROTECTION_MODE = "protection_mode"
        private const val KEY_BLOCK_UNKNOWN = "block_unknown"
        private const val KEY_BLOCK_HIDDEN = "block_hidden"
        private const val KEY_BLOCK_BY_RATING = "block_by_rating"
        private const val KEY_BLOCK_ACTION = "block_action"
        private const val KEY_SKIP_CALL_LOG = "skip_call_log"
        private const val KEY_REPEAT_BYPASS = "repeat_caller_bypass"
        private const val KEY_REPEAT_WINDOW_MIN = "repeat_caller_window_min"
        private const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
        private const val KEY_SCHEDULE_START = "schedule_start_min"
        private const val KEY_SCHEDULE_END = "schedule_end_min"
        private const val KEY_NOTIFY_CALLER = "notify_caller_info"
        private const val KEY_NOTIFY_BLOCKED = "notify_blocked"
        private const val KEY_AUTO_UPDATE = "auto_update_db"
        private const val KEY_LAST_DB_CHECK = "last_db_check"
        private const val KEY_SPAM_DB_URL = "spam_db_url"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_LANGUAGE_CHOSEN = "language_chosen"
        private const val KEY_SIM_PREFIX = "sim_block_"
    }
}
