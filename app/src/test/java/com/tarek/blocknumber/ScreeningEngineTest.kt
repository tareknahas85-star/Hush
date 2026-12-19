package com.tarek.blocknumber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreeningEngineTest {

    private val spamNeg = SpamEntry("+963911000111", "Telemarketer", "Ads", negative = 10, positive = 1, neutral = 0)
    private val spamPos = SpamEntry("+963911000222", "Bank", "Finance", negative = 1, positive = 10, neutral = 2)
    private val blEntry = BlacklistEntry(1, "+963999*", "Spam Prefix", 0L)
    private val wlEntry = WhitelistEntry(1, "+963944123456", "Courier", 0L)

    @Test
    fun outgoingDisabledAndSimExcluded_alwaysAllow() {
        val base = ScreeningConfig(blockingEnabled = true, blockUnknown = true)
        assertEquals(
            DecisionReason.OUTGOING,
            ScreeningEngine.evaluate(base, CallInput("0944123456", isIncoming = false)).reason
        )
        assertEquals(
            DecisionReason.DISABLED,
            ScreeningEngine.evaluate(base.copy(blockingEnabled = false), CallInput("0944123456")).reason
        )
        assertEquals(
            DecisionReason.SIM_EXCLUDED,
            ScreeningEngine.evaluate(base, CallInput("0944123456", simEnabled = false)).reason
        )
    }

    @Test
    fun whitelistBeatsBlacklistSpamAndStrictMode() {
        val cfg = ScreeningConfig(blockUnknown = true, blockHidden = true, blockByRating = true)
        val res = ScreeningEngine.evaluate(
            cfg,
            CallInput(
                number = "+963944123456",
                whitelistMatch = wlEntry,
                blacklistMatch = blEntry,
                spamEntry = spamNeg
            )
        )
        assertEquals(DecisionType.ALLOW, res.decision)
        assertEquals(DecisionReason.WHITELIST, res.reason)
        assertEquals("Courier", res.detail)
    }

    @Test
    fun blacklistAndSpamBlockEvenWithoutContactsPermission() {
        val cfg = ScreeningConfig(blockUnknown = true, blockByRating = true)
        val blRes = ScreeningEngine.evaluate(
            cfg,
            CallInput(number = "+963999111222", hasContactsPermission = false, blacklistMatch = blEntry)
        )
        assertEquals(DecisionType.BLOCK, blRes.decision)
        assertEquals(DecisionReason.BLACKLIST, blRes.reason)

        val spamRes = ScreeningEngine.evaluate(
            cfg,
            CallInput(number = spamNeg.number, hasContactsPermission = false, spamEntry = spamNeg)
        )
        assertEquals(DecisionType.BLOCK, spamRes.decision)
        assertEquals(DecisionReason.SPAM, spamRes.reason)

        val unknownNoPerm = ScreeningEngine.evaluate(
            cfg,
            CallInput(number = "+963955111222", hasContactsPermission = false)
        )
        assertEquals(DecisionType.ALLOW, unknownNoPerm.decision)
        assertEquals(DecisionReason.NO_CONTACTS_PERMISSION, unknownNoPerm.reason)
    }

    @Test
    fun repeatCallerBypassAllowsSecondUnknownCallInStrictMode() {
        val cfg = ScreeningConfig(blockUnknown = true, repeatCallerBypass = true)
        val first = ScreeningEngine.evaluate(cfg, CallInput("+963955111222", isRepeatCaller = false))
        assertEquals(DecisionType.BLOCK, first.decision)
        assertEquals(DecisionReason.NOT_IN_CONTACTS, first.reason)

        val second = ScreeningEngine.evaluate(cfg, CallInput("+963955111222", isRepeatCaller = true))
        assertEquals(DecisionType.ALLOW, second.decision)
        assertEquals(DecisionReason.REPEAT_CALLER, second.reason)
    }

    @Test
    fun scheduleMidnightCrossingAndQuietHoursOverride() {
        assertTrue(ScreeningEngine.isScheduleActive(23 * 60 + 30, 23 * 60, 7 * 60))
        assertTrue(ScreeningEngine.isScheduleActive(6 * 60 + 59, 23 * 60, 7 * 60))
        assertFalse(ScreeningEngine.isScheduleActive(12 * 60, 23 * 60, 7 * 60))
        assertTrue(ScreeningEngine.isScheduleActive(10 * 60, 9 * 60, 17 * 60))

        // Smart mode normally allows unknown, but Quiet Hours activates Hush Mode
        val cfg = ScreeningConfig(
            blockUnknown = false,
            blockHidden = false,
            blockByRating = false,
            scheduleEnabled = true,
            scheduleStartMinutes = 23 * 60,
            scheduleEndMinutes = 7 * 60,
            blockAction = BlockAction.SILENCE
        )
        val res = ScreeningEngine.evaluate(cfg, CallInput("+963955111222", nowMinutes = 2 * 60))
        assertEquals(DecisionType.BLOCK, res.decision)
        assertEquals(DecisionReason.NOT_IN_CONTACTS, res.reason)
        assertEquals(BlockAction.SILENCE, res.action)
        assertTrue(res.quietHoursActive)

        val positiveSpam = ScreeningEngine.evaluate(
            cfg.copy(scheduleEnabled = false, blockByRating = true),
            CallInput(spamPos.number, spamEntry = spamPos)
        )
        assertEquals(DecisionType.ALLOW, positiveSpam.decision)
        assertEquals(DecisionReason.ALLOWED, positiveSpam.reason)
    }

    @Test
    fun recentCallTracker_detectsRepeatWithinWindow() {
        RecentCallTracker.clear()
        val t0 = 1_000_000L
        assertFalse(RecentCallTracker.isRepeatCall("+963944111222", t0, windowMinutes = 3))
        RecentCallTracker.recordAttempt("+963944111222", t0)
        // Local format matches international suffix!
        assertTrue(RecentCallTracker.isRepeatCall("0944111222", t0 + 90_000L, windowMinutes = 3))
        assertFalse(RecentCallTracker.isRepeatCall("0944111222", t0 + 240_000L, windowMinutes = 3))
    }
}
