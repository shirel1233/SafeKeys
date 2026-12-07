package app.safekeys.notifications

import app.safekeys.alerts.BlockReportGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationIdsTest {

    @Test fun stableForSameKey() =
        assertEquals(ConversationIds.of("com.whatsapp|דני"), ConversationIds.of("com.whatsapp|דני"))

    @Test fun differentForDifferentConversations() =
        assertNotEquals(ConversationIds.of("com.whatsapp|דני"), ConversationIds.of("com.whatsapp|רוני"))

    @Test fun samePersonInDifferentAppsIsDifferent() =
        assertNotEquals(ConversationIds.of("com.whatsapp|דני"), ConversationIds.of("org.telegram.messenger|דני"))

    @Test fun doesNotContainTheName() {
        val id = ConversationIds.of("com.whatsapp|Danny")
        assertFalse(id.contains("Danny", ignoreCase = true))
        assertTrue(id.matches(Regex("[0-9a-f]{24}")))
    }
}

class MonitoredAppsTest {

    @Test fun knownChatApps() {
        assertEquals("וואטסאפ", MonitoredApps.labelFor("com.whatsapp", null))
        assertEquals("טלגרם", MonitoredApps.labelFor("org.telegram.messenger", null))
        assertEquals("אינסטגרם", MonitoredApps.labelFor("com.instagram.android", null))
    }

    @Test fun defaultSmsAppIsMonitored() =
        assertEquals("הודעות SMS", MonitoredApps.labelFor("com.example.sms", "com.example.sms"))

    @Test fun bankingAndOtherAppsAreIgnored() {
        assertNull(MonitoredApps.labelFor("com.leumi.leumiwallet", "com.google.android.apps.messaging"))
        assertNull(MonitoredApps.labelFor("com.google.android.gm", null))
    }
}

class BlockReportGuideTest {

    @Test fun appSpecificInstructions() {
        assertTrue(BlockReportGuide.forPackage("com.whatsapp").contains("חסימה"))
        assertTrue(BlockReportGuide.forPackage("org.telegram.messenger").contains("חסימת משתמש"))
        assertTrue(BlockReportGuide.forPackage("com.instagram.android").contains("בפרופיל"))
        assertTrue(BlockReportGuide.forPackage("").contains("ספאם"))
    }
}
