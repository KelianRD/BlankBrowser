package org.mozilla.fenix

import android.content.Context
import mozilla.components.concept.engine.webextension.WebExtensionInstallException
import mozilla.components.feature.addons.AddonManager

internal const val UBO_ID = "uBlock0@raymondhill.net"
internal const val UBO_SOURCE = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

/** Install through Fenix, including its permission UI and Gecko's normal signature checks. */
internal fun offerDefaultProtection(context: Context, manager: AddonManager, installed: Boolean) {
    val prefs = context.getSharedPreferences("blank-protection", Context.MODE_PRIVATE)
    if (prefs.getBoolean("handled", false)) return
    fun finish() { prefs.edit().putBoolean("handled", true).apply() }
    if (installed) {
        finish()
        return
    }
    val now = System.currentTimeMillis()
    if (prefs.getLong("retryAfter", 0) > now) return
    prefs.edit().putLong("retryAfter", now + 900000L).apply()
    manager.installAddon(
        url = UBO_SOURCE,
        onSuccess = { if (it.id == UBO_ID) finish() },
        onError = { error ->
            if (error is WebExtensionInstallException.UserCancelled) finish()
        },
    )
}
