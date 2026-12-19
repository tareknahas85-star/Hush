package com.tarek.blocknumber

/**
 * Tracks recent blocked unknown calls in memory to support the
 * Repeat Caller Bypass (e.g., 2nd call within 3 minutes rings through).
 */
object RecentCallTracker {
    private const val MAX_AGE_MS = 60L * 60 * 1000
    private val attempts = mutableMapOf<String, Long>()

    private fun keyFor(number: String): String =
        NumberUtils.suffixKey(number).ifEmpty { NumberUtils.normalize(number) }

    @Synchronized
    fun isRepeatCall(
        number: String,
        nowMs: Long = System.currentTimeMillis(),
        windowMinutes: Int = 3
    ): Boolean {
        prune(nowMs)
        val key = keyFor(number)
        if (key.isEmpty()) return false
        val last = attempts[key] ?: return false
        val windowMs = windowMinutes.coerceAtLeast(1) * 60L * 1000L
        return (nowMs - last) in 0..windowMs
    }

    @Synchronized
    fun recordAttempt(number: String, nowMs: Long = System.currentTimeMillis()) {
        prune(nowMs)
        val key = keyFor(number)
        if (key.isNotEmpty()) {
            attempts[key] = nowMs
        }
    }

    @Synchronized
    fun clear() {
        attempts.clear()
    }

    private fun prune(nowMs: Long) {
        val it = attempts.entries.iterator()
        while (it.hasNext()) {
            if (nowMs - it.next().value > MAX_AGE_MS) {
                it.remove()
            }
        }
    }
}
