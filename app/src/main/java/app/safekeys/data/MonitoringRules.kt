package app.safekeys.data

/** The three places SafeKeys reads text. */
enum class Layer { KEYBOARD, NOTIFICATIONS, SCREEN }

/** Pure rules (unit-tested) for whether a layer may analyse text right now. */
object MonitoringRules {
    /** Bump when the consent screen text changes in a meaningful way. */
    const val CONSENT_VERSION = 1

    fun hasConsent(s: AppSettings): Boolean = s.consentVersion >= CONSENT_VERSION

    fun isIncognito(s: AppSettings, now: Long): Boolean = now < s.incognitoUntil

    /**
     * @param appKey monitored app key for the notification / screen layers; null for the keyboard.
     */
    fun isActive(s: AppSettings, layer: Layer, appKey: String?, now: Long): Boolean {
        if (!hasConsent(s) || isIncognito(s, now)) return false
        val layerOn = when (layer) {
            Layer.KEYBOARD -> s.keyboardEnabled
            Layer.NOTIFICATIONS -> s.notificationLayerEnabled
            Layer.SCREEN -> s.screenLayerEnabled
        }
        if (!layerOn) return false
        return appKey == null || appKey in s.monitoredAppSet
    }

    /** End time for an Incognito period; null duration = until turned off. */
    fun incognitoEnd(now: Long, durationMs: Long?): Long =
        if (durationMs == null) Long.MAX_VALUE else now + durationMs
}
