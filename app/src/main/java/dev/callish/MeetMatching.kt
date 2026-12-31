package dev.callish

import android.net.Uri
import android.telephony.PhoneNumberUtils
import java.util.Locale

internal const val MEET_EMAIL = "vnd.android.cursor.item/com.google.android.apps.tachyon.email.meet"
private val phoneField = Regex("""[+]?[(]?\d[\d ().\p{Zs}\-‐‑–]*""")
private val labeledPhone = Regex("""[^\d+@]*([+]\d[\d ().\p{Zs}\-‐‑–]*)""")

// Only accept complete numbers. Never use a suffix, display name or email to infer a target.
internal fun meetAddress(fields: List<String?>): String? {
    val candidates = fields.mapNotNull { raw ->
        val value = raw?.trim()?.let { if (it.startsWith("tel:", true)) Uri.decode(it.drop(4)) else it }
            ?: return@mapNotNull null
        val number = if (phoneField.matches(value)) value
            else labeledPhone.matchEntire(value)?.groupValues?.get(1) ?: return@mapNotNull null
        val digits = number.filter(Char::isDigit)
        if (digits.length !in 7..15) return@mapNotNull null
        val cleaned = if (number.startsWith("+")) "+$digits" else digits
        cleaned
    }
    val first = candidates.firstOrNull() ?: return null
    // Metadata fields may repeat the destination in a different format.
    if (candidates.any { other -> other != first && other.removePrefix("+") != first.removePrefix("+") &&
            asInternational(other) != asInternational(first) }) return null
    return first
}

private fun asInternational(value: String) =
    PhoneNumberUtils.formatNumberToE164(value, Locale.getDefault().country) ?: value

internal fun Person.meetMatches(value: String) = matches(value) ||
    international == "+" + value || international == asInternational(value)

internal fun Person.meetStatus(): String {
    val audio = Service.GoogleMeet in shortcuts
    val video = Service.GoogleMeet in videoShortcuts
    return when {
        audio && video -> "Audio and video available"
        audio -> "Audio only"
        video -> "Video only"
        else -> meetIssue ?: "No Meet shortcuts on this contact"
    }
}
