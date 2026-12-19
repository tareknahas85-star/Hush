package com.tarek.blocknumber

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Screens incoming calls before the phone rings using [ScreeningEngine].
 */
class ScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val isIncoming = callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        if (!isIncoming) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val prefs = Prefs(this)
        val simId = callDetails.accountHandle?.id
        val simEnabled = simId == null || prefs.simBlockEnabled(simId)
        val number = callDetails.handle?.schemeSpecificPart?.trim().orEmpty()
        val nowMs = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val hasContactsPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val whitelistMatch = if (number.isNotBlank()) {
            try { WhitelistStore.getInstance(this).findMatch(number) } catch (_: Exception) { null }
        } else null

        val inContacts = if (number.isNotBlank() && whitelistMatch == null && hasContactsPermission) {
            isInContacts(number)
        } else false

        val blacklistMatch = if (number.isNotBlank() && whitelistMatch == null && !inContacts) {
            try { BlacklistStore.getInstance(this).findMatch(number) } catch (_: Exception) { null }
        } else null

        val spam = if (number.isNotBlank() && whitelistMatch == null && !inContacts && blacklistMatch == null) {
            try { SpamDbStore.getInstance(this).lookup(number) } catch (_: Exception) { null }
        } else null

        val isRepeat = if (number.isNotBlank() && prefs.repeatCallerBypass) {
            RecentCallTracker.isRepeatCall(number, nowMs, prefs.repeatCallerWindowMinutes)
        } else false

        val result = ScreeningEngine.evaluate(
            config = prefs.toScreeningConfig(),
            input = CallInput(
                number = number,
                isIncoming = true,
                simEnabled = simEnabled,
                hasContactsPermission = hasContactsPermission,
                isInContacts = inContacts,
                whitelistMatch = whitelistMatch,
                blacklistMatch = blacklistMatch,
                spamEntry = spam,
                isRepeatCaller = isRepeat,
                nowMinutes = nowMinutes
            )
        )

        if (result.decision == DecisionType.BLOCK) {
            val numberLabel = if (result.reason == DecisionReason.HIDDEN) {
                getString(R.string.hidden_number)
            } else {
                number
            }
            val reasonKey = when (result.reason) {
                DecisionReason.BLACKLIST -> BlockedCallStore.REASON_BLACKLIST
                DecisionReason.HIDDEN -> BlockedCallStore.REASON_HIDDEN
                DecisionReason.SPAM -> BlockedCallStore.REASON_SPAM
                else -> BlockedCallStore.REASON_NOT_IN_CONTACTS
            }

            if (result.reason == DecisionReason.NOT_IN_CONTACTS && number.isNotBlank()) {
                RecentCallTracker.recordAttempt(number, nowMs)
            }

            try {
                BlockedCallStore.getInstance(this).insert(
                    number = numberLabel,
                    timestamp = nowMs,
                    reason = reasonKey,
                    detail = result.detail,
                    action = result.action.key
                )
            } catch (_: Exception) {
                // Logging must never break call screening
            }

            if (prefs.notifyBlocked) {
                try {
                    CallerInfoNotifier.showBlocked(
                        this, numberLabel, reasonKey, result.detail, result.action
                    )
                } catch (_: Exception) {
                    // ignore
                }
            }

            val response = when (result.action) {
                BlockAction.SILENCE -> CallResponse.Builder()
                    .setSilenceCall(true)
                    .build()
                BlockAction.REJECT -> CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipNotification(true)
                    .setSkipCallLog(result.skipCallLog)
                    .build()
            }
            respondToCall(callDetails, response)
        } else {
            if (result.showCallerInfo && number.isNotBlank()) {
                try {
                    CallerInfoNotifier.showCallerInfo(this, number, spam, result.reason)
                } catch (_: Exception) {
                    // ignore
                }
            }
            respondToCall(callDetails, CallResponse.Builder().build())
        }
    }

    private fun isInContacts(number: String): Boolean {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null, null, null
            )?.use { it.count > 0 } ?: false
        } catch (_: SecurityException) {
            false
        }
    }
}
