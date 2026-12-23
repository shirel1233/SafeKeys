package app.safekeys.notifications

import app.safekeys.keyboard.OutgoingConversationIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ActiveConversationLookupTest {

    // The lookup is a singleton, so entries from an earlier test would leak into this one.
    // Resolving far in the future trims every entry older than the TTL, which clears them all.
    @Before fun clearSharedState() {
        ActiveConversationLookup.resolve("", now = Long.MAX_VALUE / 2)
    }

    @Test fun rememberAndResolveWithinTtl() {
        ActiveConversationLookup.remember("com.whatsapp", "abc123", now = 1_000L)
        assertEquals("abc123", ActiveConversationLookup.resolve("com.whatsapp", now = 2_000L))
    }

    @Test fun expiresAfterFifteenMinutes() {
        ActiveConversationLookup.remember("com.whatsapp", "abc123", now = 0L)
        assertNull(ActiveConversationLookup.resolve("com.whatsapp", now = 15 * 60 * 1000L + 1))
    }

    @Test fun fallbackPackageUsesPerAppKeyWhenUnknown() {
        val fallback = OutgoingConversationIds.resolve("com.whatsapp", now = 0L)
        assertNull(ActiveConversationLookup.resolve("com.whatsapp", now = 0L))
        val again = OutgoingConversationIds.resolve("com.whatsapp", now = 0L)
        assertEquals(fallback, again)
        assertEquals(ConversationIds.of(ConversationIds.key("com.whatsapp", "")), fallback)
    }
}