package com.tarek.blocknumber

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Shows silent notifications with caller info while the phone is ringing
 * (for allowed calls) and after a call has been blocked.
 */
object CallerInfoNotifier {

    private const val CHANNEL_CALLER_INFO = "caller_info"
    private const val CHANNEL_BLOCKED = "blocked_calls"
    private const val ID_CALLER_INFO = 1001

    private const val COLOR_TEAL = 0xFF00B4D8.toInt()
    private const val COLOR_ORANGE = 0xFFF15A24.toInt()

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CALLER_INFO,
                context.getString(R.string.channel_caller_info),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(null, null) // never compete with the ringtone
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_BLOCKED,
                context.getString(R.string.channel_blocked),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    /** Fixed for Android 10–12 where POST_NOTIFICATIONS runtime permission does not exist. */
    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun contentIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun truecallerAction(
        context: Context,
        number: String
    ): NotificationCompat.Action? {
        if (number.none { it.isDigit() }) return null
        val pi = PendingIntent.getActivity(
            context, number.hashCode(),
            ExternalApps.truecallerIntent(context, number),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action(
            R.drawable.ic_info,
            context.getString(R.string.truecaller_search),
            pi
        )
    }

    /** Caller info while ringing: contact/spam/repeat/unknown summary. */
    fun showCallerInfo(
        context: Context,
        number: String,
        spam: SpamEntry?,
        reason: DecisionReason = DecisionReason.ALLOWED
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val title: String
        val text: String
        val icon: Int
        val color: Int
        when {
            reason == DecisionReason.REPEAT_CALLER -> {
                title = context.getString(R.string.repeat_caller_allowed)
                text = number
                icon = R.drawable.ic_repeat
                color = COLOR_TEAL
            }
            spam != null -> {
                title = spam.name.ifEmpty {
                    if (spam.isNegative) context.getString(R.string.suspected_spam)
                    else context.getString(R.string.known_number)
                }
                val cat = spam.category.ifEmpty { context.getString(R.string.uncategorized) }
                text = "$number — " + context.getString(
                    R.string.caller_info_summary, cat, spam.negative, spam.positive
                )
                icon = if (spam.isNegative) R.drawable.ic_warning else R.drawable.ic_info
                color = if (spam.isNegative) COLOR_ORANGE else COLOR_TEAL
            }
            else -> {
                title = context.getString(R.string.unknown_caller)
                text = number
                icon = R.drawable.ic_info
                color = COLOR_TEAL
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_CALLER_INFO)
            .setSmallIcon(icon)
            .setColor(color)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent(context))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
        truecallerAction(context, number)?.let { builder.addAction(it) }
        NotificationManagerCompat.from(context).notify(ID_CALLER_INFO, builder.build())
    }

    /** Silent notice that a call was blocked or silenced. */
    fun showBlocked(
        context: Context,
        number: String,
        reason: String,
        detail: String = "",
        action: BlockAction = BlockAction.REJECT
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val reasonText = when (reason) {
            BlockedCallStore.REASON_BLACKLIST -> context.getString(R.string.reason_blacklist)
            BlockedCallStore.REASON_HIDDEN -> context.getString(R.string.reason_hidden)
            BlockedCallStore.REASON_SPAM -> context.getString(R.string.reason_spam)
            else -> context.getString(R.string.reason_not_in_contacts)
        }
        val actionLabel = if (action == BlockAction.SILENCE) {
            context.getString(R.string.silenced_call_title, number)
        } else {
            context.getString(R.string.blocked_call_title, number)
        }
        val body = if (detail.isNotBlank()) "$reasonText · $detail" else reasonText

        val builder = NotificationCompat.Builder(context, CHANNEL_BLOCKED)
            .setSmallIcon(if (action == BlockAction.SILENCE) R.drawable.ic_silence else R.drawable.ic_block)
            .setColor(COLOR_ORANGE)
            .setContentTitle(actionLabel)
            .setContentText(body)
            .setContentIntent(contentIntent(context))
            .setAutoCancel(true)
        truecallerAction(context, number)?.let { builder.addAction(it) }
        NotificationManagerCompat.from(context)
            .notify((System.currentTimeMillis() % 100000).toInt() + 2000, builder.build())
    }
}
