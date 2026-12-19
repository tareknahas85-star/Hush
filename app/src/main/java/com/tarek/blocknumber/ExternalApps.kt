package com.tarek.blocknumber

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager

/**
 * External lookup and communication intents (Truecaller, WhatsApp, Dialer, GitHub).
 */
object ExternalApps {

    const val GITHUB_URL = "https://github.com/tareknahas85-star/Hush"

    private fun countryIso(context: Context): String = try {
        val tm = context.getSystemService(TelephonyManager::class.java)
        tm?.networkCountryIso.orEmpty().ifEmpty { tm?.simCountryIso.orEmpty() }
    } catch (_: Exception) {
        ""
    }.ifEmpty { "sy" }.lowercase()

    fun truecallerIntent(context: Context, number: String): Intent {
        val digits = NumberUtils.normalize(number)
        val uri = Uri.parse(
            "https://www.truecaller.com/search/${countryIso(context)}/${Uri.encode(digits)}"
        )
        return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openTruecaller(context: Context, number: String) {
        safeStart(context, truecallerIntent(context, number))
    }

    fun openWhatsApp(context: Context, number: String) {
        val digits = NumberUtils.digitsOnly(number)
        if (digits.isEmpty()) return
        val uri = Uri.parse("https://wa.me/$digits")
        safeStart(context, Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openDialer(context: Context, number: String) {
        val normalized = NumberUtils.normalize(number)
        if (normalized.isEmpty()) return
        safeStart(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$normalized")))
    }

    fun openUrl(context: Context, url: String) {
        safeStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun safeStart(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // No handler available on device
        }
    }
}
