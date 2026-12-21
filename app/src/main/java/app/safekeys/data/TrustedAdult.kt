package app.safekeys.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * An adult the user picked in advance, so the help screens can offer to call them right away.
 * This is the only name / phone number the app stores; it stays on the phone.
 */
@Entity(tableName = "trusted_adults")
data class TrustedAdult(
    /** Normalized, see [normalizePhone]. */
    @PrimaryKey val phone: String,
    val name: String,
    val addedAt: Long,
) {
    companion object {
        const val MAX = 3

        /** Digits with an optional leading '+', or null when it can't be a phone number. */
        fun normalizePhone(raw: String): String? {
            val trimmed = raw.trim()
            val digits = trimmed.filter { it in '0'..'9' }
            if (digits.length !in 7..15) return null
            return if (trimmed.startsWith("+")) "+$digits" else digits
        }

        /** Null when the name or the number is missing or not valid. */
        fun of(name: String, rawPhone: String, now: Long): TrustedAdult? {
            val cleanName = name.trim()
            val phone = normalizePhone(rawPhone) ?: return null
            return if (cleanName.isEmpty()) null else TrustedAdult(phone, cleanName, now)
        }
    }
}
