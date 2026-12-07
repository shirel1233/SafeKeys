package app.safekeys.notifications

import android.content.Context
import android.provider.Telephony
import app.safekeys.data.MonitoredAppKeys

/**
 * Only these apps can ever be read; the user picks which of them in settings.
 * Everything else (banking, payments, email...) is ignored.
 * Labels are kept here so the app does not need to query other installed packages.
 */
object MonitoredApps {

    private val KNOWN = mapOf(
        "com.whatsapp" to "וואטסאפ",
        "com.whatsapp.w4b" to "וואטסאפ עסקי",
        "org.telegram.messenger" to "טלגרם",
        "org.telegram.messenger.web" to "טלגרם",
        "com.instagram.android" to "אינסטגרם",
        "com.google.android.apps.messaging" to "הודעות",
        "com.samsung.android.messaging" to "הודעות",
    )

    private val KEYS = mapOf(
        "com.whatsapp" to MonitoredAppKeys.WHATSAPP,
        "com.whatsapp.w4b" to MonitoredAppKeys.WHATSAPP_BUSINESS,
        "org.telegram.messenger" to MonitoredAppKeys.TELEGRAM,
        "org.telegram.messenger.web" to MonitoredAppKeys.TELEGRAM,
        "com.instagram.android" to MonitoredAppKeys.INSTAGRAM,
        "com.google.android.apps.messaging" to MonitoredAppKeys.SMS,
        "com.samsung.android.messaging" to MonitoredAppKeys.SMS,
    )

    val KNOWN_PACKAGES: Set<String> get() = KNOWN.keys

    /** Pure lookup, testable without Android. */
    fun labelFor(packageName: String, defaultSmsPackage: String?): String? =
        KNOWN[packageName] ?: if (packageName == defaultSmsPackage) "הודעות SMS" else null

    fun labelFor(context: Context, packageName: String): String? =
        labelFor(packageName, Telephony.Sms.getDefaultSmsPackage(context))

    /** Settings key for a package (several packages can share one key). */
    fun appKey(packageName: String, defaultSmsPackage: String?): String? =
        KEYS[packageName] ?: if (packageName == defaultSmsPackage) MonitoredAppKeys.SMS else null

    fun appKey(context: Context, packageName: String): String? =
        appKey(packageName, Telephony.Sms.getDefaultSmsPackage(context))

    /** All packages for the selected keys, e.g. for the accessibility package filter. */
    fun packagesFor(keys: Set<String>, defaultSmsPackage: String?): Set<String> {
        val result = KEYS.filterValues { it in keys }.keys.toMutableSet()
        if (MonitoredAppKeys.SMS in keys && defaultSmsPackage != null) result.add(defaultSmsPackage)
        return result
    }
}
