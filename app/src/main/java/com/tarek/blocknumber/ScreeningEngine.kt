package com.tarek.blocknumber

data class ScreeningConfig(
    val blockingEnabled: Boolean = true,
    val blockUnknown: Boolean = true,
    val blockHidden: Boolean = true,
    val blockByRating: Boolean = true,
    val blockAction: BlockAction = BlockAction.REJECT,
    val skipCallLog: Boolean = false,
    val repeatCallerBypass: Boolean = true,
    val scheduleEnabled: Boolean = false,
    val scheduleStartMinutes: Int = 23 * 60,
    val scheduleEndMinutes: Int = 7 * 60,
    val notifyCallerInfo: Boolean = true
)

data class CallInput(
    val number: String,
    val isIncoming: Boolean = true,
    val simEnabled: Boolean = true,
    val hasContactsPermission: Boolean = true,
    val isInContacts: Boolean = false,
    val whitelistMatch: WhitelistEntry? = null,
    val blacklistMatch: BlacklistEntry? = null,
    val spamEntry: SpamEntry? = null,
    val isRepeatCaller: Boolean = false,
    val nowMinutes: Int = 12 * 60
)

enum class DecisionType {
    ALLOW,
    BLOCK
}

enum class DecisionReason {
    OUTGOING,
    DISABLED,
    SIM_EXCLUDED,
    WHITELIST,
    CONTACTS,
    BLACKLIST,
    SPAM,
    HIDDEN,
    NOT_IN_CONTACTS,
    REPEAT_CALLER,
    NO_CONTACTS_PERMISSION,
    ALLOWED
}

data class ScreeningResult(
    val decision: DecisionType,
    val reason: DecisionReason,
    val detail: String = "",
    val action: BlockAction = BlockAction.REJECT,
    val skipCallLog: Boolean = false,
    val showCallerInfo: Boolean = false,
    val quietHoursActive: Boolean = false
)

/**
 * Pure Kotlin decision engine used by both [ScreeningService] and the
 * in-app Call Simulator.
 *
 * Decision chain:
 *  1. Outgoing call                                -> ALLOW
 *  2. Blocking disabled                            -> ALLOW
 *  3. SIM excluded                                 -> ALLOW
 *  4. Quiet Hours active -> enforce strict blocking rules
 *  5. Hidden number                                -> BLOCK if effectiveBlockHidden else ALLOW
 *  6. Whitelist match                              -> ALLOW (always wins over contacts/rules)
 *  7. Contacts permission granted & in contacts    -> ALLOW
 *  8. Blacklist match                              -> BLOCK (works even without contacts permission!)
 *  9. Offline spam DB negative rating              -> BLOCK if effectiveBlockByRating
 * 10. Not in contacts (if effectiveBlockUnknown):
 *       - No contacts permission                   -> ALLOW (fail-open only for unknown check)
 *       - Repeat caller bypass                     -> ALLOW
 *       - Otherwise                                -> BLOCK
 * 11. Otherwise                                    -> ALLOW (+ optional caller-info notification)
 */
object ScreeningEngine {

    /**
     * Checks whether [nowMinutes] (0..1439) falls inside [startMinutes]..[endMinutes].
     * Supports both same-day (e.g. 09:00..17:00) and midnight-crossing (e.g. 23:00..07:00) ranges.
     */
    fun isScheduleActive(nowMinutes: Int, startMinutes: Int, endMinutes: Int): Boolean {
        val now = ((nowMinutes % 1440) + 1440) % 1440
        val start = ((startMinutes % 1440) + 1440) % 1440
        val end = ((endMinutes % 1440) + 1440) % 1440
        if (start == end) return false
        return if (start < end) {
            now in start until end
        } else {
            now >= start || now < end
        }
    }

    fun evaluate(config: ScreeningConfig, input: CallInput): ScreeningResult {
        if (!input.isIncoming) {
            return ScreeningResult(DecisionType.ALLOW, DecisionReason.OUTGOING)
        }
        if (!config.blockingEnabled) {
            return ScreeningResult(DecisionType.ALLOW, DecisionReason.DISABLED)
        }
        if (!input.simEnabled) {
            return ScreeningResult(DecisionType.ALLOW, DecisionReason.SIM_EXCLUDED)
        }

        val quietActive = config.scheduleEnabled && isScheduleActive(
            input.nowMinutes, config.scheduleStartMinutes, config.scheduleEndMinutes
        )
        val effectiveBlockUnknown = config.blockUnknown || quietActive
        val effectiveBlockHidden = config.blockHidden || quietActive
        val effectiveBlockByRating = config.blockByRating || quietActive

        // 5. Hidden / private number
        if (input.number.isBlank()) {
            return if (effectiveBlockHidden) {
                ScreeningResult(
                    decision = DecisionType.BLOCK,
                    reason = DecisionReason.HIDDEN,
                    action = config.blockAction,
                    skipCallLog = config.skipCallLog,
                    quietHoursActive = quietActive
                )
            } else {
                ScreeningResult(
                    decision = DecisionType.ALLOW,
                    reason = DecisionReason.ALLOWED,
                    quietHoursActive = quietActive
                )
            }
        }

        // 6. Whitelist always wins
        input.whitelistMatch?.let { entry ->
            return ScreeningResult(
                decision = DecisionType.ALLOW,
                reason = DecisionReason.WHITELIST,
                detail = entry.label.ifBlank { entry.pattern },
                quietHoursActive = quietActive
            )
        }

        // 7. Known contacts are never blocked (only if permission is granted)
        if (input.hasContactsPermission && input.isInContacts) {
            return ScreeningResult(
                decision = DecisionType.ALLOW,
                reason = DecisionReason.CONTACTS,
                quietHoursActive = quietActive
            )
        }

        // 8. Local blacklist (runs even when contacts permission is denied)
        input.blacklistMatch?.let { entry ->
            return ScreeningResult(
                decision = DecisionType.BLOCK,
                reason = DecisionReason.BLACKLIST,
                detail = entry.label.ifBlank { entry.pattern },
                action = config.blockAction,
                skipCallLog = config.skipCallLog,
                quietHoursActive = quietActive
            )
        }

        // 9. Offline spam database
        val spam = input.spamEntry
        if (effectiveBlockByRating && spam != null && spam.isNegative) {
            return ScreeningResult(
                decision = DecisionType.BLOCK,
                reason = DecisionReason.SPAM,
                detail = spam.name.ifBlank { spam.category },
                action = config.blockAction,
                skipCallLog = config.skipCallLog,
                quietHoursActive = quietActive
            )
        }

        // 10. Unknown caller rule
        if (effectiveBlockUnknown) {
            if (!input.hasContactsPermission) {
                return ScreeningResult(
                    decision = DecisionType.ALLOW,
                    reason = DecisionReason.NO_CONTACTS_PERMISSION,
                    showCallerInfo = config.notifyCallerInfo,
                    quietHoursActive = quietActive
                )
            }
            if (config.repeatCallerBypass && input.isRepeatCaller) {
                return ScreeningResult(
                    decision = DecisionType.ALLOW,
                    reason = DecisionReason.REPEAT_CALLER,
                    showCallerInfo = config.notifyCallerInfo,
                    quietHoursActive = quietActive
                )
            }
            return ScreeningResult(
                decision = DecisionType.BLOCK,
                reason = DecisionReason.NOT_IN_CONTACTS,
                action = config.blockAction,
                skipCallLog = config.skipCallLog,
                quietHoursActive = quietActive
            )
        }

        // 11. Allowed with optional caller info
        return ScreeningResult(
            decision = DecisionType.ALLOW,
            reason = DecisionReason.ALLOWED,
            showCallerInfo = config.notifyCallerInfo,
            quietHoursActive = quietActive
        )
    }
}
