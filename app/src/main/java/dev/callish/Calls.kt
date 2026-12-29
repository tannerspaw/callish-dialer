package dev.callish

import android.content.*
import android.net.Uri
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import org.json.JSONArray
import java.util.Locale

enum class Service(val pkg: String = "", val mime: String = "") {
    Signal("org.thoughtcrime.securesms", "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.call"),
    WhatsApp("com.whatsapp", "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"),
    Mobile
}

data class Person(val name: String, val number: String, val international: String?,
                  val shortcuts: Map<Service, Long> = emptyMap(), val thumbnail: Uri? = null,
                  val favorite: Boolean = false)
data class Recent(val number: String, val service: Service, val time: Long)

fun clean(value: String) = PhoneNumberUtils.stripSeparators(value)
fun Person.matches(input: String) = number == input || international == input

// National and international forms of the same number can appear on separate
// contact rows. Never infer a voice shortcut from the display name alone.
fun List<Person>.lookup(input: String): Person? {
    if (input.isEmpty()) return null
    val canonical = if (input.startsWith("+")) input else
        PhoneNumberUtils.formatNumberToE164(input, Locale.getDefault().country)
    val matches = filter { it.matches(input) || (canonical != null && it.matches(canonical)) }
    val first = matches.firstOrNull() ?: return null
    return first.copy(shortcuts = matches.flatMap { it.shortcuts.toList() }.toMap())
}

fun Context.people(): List<Person> {
    val phones = mutableListOf<Pair<Long, Person>>()
    val shortcuts = mutableMapOf<Long, MutableList<Triple<Service, String, Long>>>()
    val types = listOf(Phone.CONTENT_ITEM_TYPE, Service.Signal.mime, Service.WhatsApp.mime)
    contentResolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME,
        Data.MIMETYPE, Data.DATA1, Data._ID, Phone.NORMALIZED_NUMBER, Data.PHOTO_THUMBNAIL_URI, Data.STARRED),
        "${Data.MIMETYPE} IN (?,?,?)", types.toTypedArray(), Data.DISPLAY_NAME + " COLLATE LOCALIZED")?.use {
        while (it.moveToNext()) {
            val id = it.getLong(0)
            val value = it.getString(3) ?: continue
            if (it.getString(2) == Phone.CONTENT_ITEM_TYPE) {
                val number = clean(value)
                if (number.isNotBlank()) phones += id to Person(it.getString(1) ?: number, number,
                    it.getString(5) ?: PhoneNumberUtils.formatNumberToE164(number, Locale.getDefault().country),
                    thumbnail = it.getString(6)?.let(Uri::parse), favorite = it.getInt(7) != 0)
            } else {
                val app = Service.values().first { s -> s.mime == it.getString(2) }
                val address = if (app == Service.WhatsApp) "+" + value.substringBefore("@").removePrefix("+") else value
                shortcuts.getOrPut(id) { mutableListOf() }.add(Triple(app, clean(address), it.getLong(4)))
            }
        }
    }
    return phones.map { (id, p) ->
        p.copy(shortcuts = shortcuts[id].orEmpty().filter { p.matches(it.second) }
            .associate { it.first to it.third })
    }.groupBy { it.name to it.number }.values.map { rows ->
        rows.first().copy(favorite = rows.any { it.favorite }, shortcuts = rows.flatMap { it.shortcuts.toList() }.toMap())
    }
}

fun routes(person: Person?, signal: Boolean, whatsapp: Boolean): List<Service> = buildList {
    if (signal && person?.shortcuts?.containsKey(Service.Signal) == true) add(Service.Signal)
    if (whatsapp && person?.shortcuts?.containsKey(Service.WhatsApp) == true) add(Service.WhatsApp)
    add(Service.Mobile)
}

fun Service.intent(number: String, person: Person?): Intent {
    if (this == Service.Mobile) return Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
    val id = requireNotNull(person?.shortcuts?.get(this))
    return Intent(Intent.ACTION_VIEW).setPackage(pkg)
        .setDataAndType(ContentUris.withAppendedId(Data.CONTENT_URI, id), mime)
}

fun SharedPreferences.history(): List<Recent> {
    val rows = JSONArray(getString("recent", "[]"))
    return List(rows.length()) {
        val row = rows.getJSONArray(it)
        Recent(row.getString(0), Service.valueOf(row.getString(1)), row.getLong(2))
    }
}

fun SharedPreferences.save(rows: List<Recent>) {
    val json = JSONArray()
    rows.take(100).forEach { json.put(JSONArray(listOf(it.number, it.service.name, it.time))) }
    edit().putString("recent", json.toString()).apply()
}
