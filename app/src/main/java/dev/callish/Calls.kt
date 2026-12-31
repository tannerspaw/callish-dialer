package dev.callish

import android.content.*
import android.net.Uri
import android.content.pm.PackageManager
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import org.json.JSONArray
import java.util.Locale

enum class Service(val pkg: String = "", val mime: String = "", val videoMime: String = "") {
    Signal("org.thoughtcrime.securesms", "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.call",
        "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.videocall"),
    WhatsApp("com.whatsapp", "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
        "vnd.android.cursor.item/vnd.com.whatsapp.video.call"),
    Mobile,
    Telegram("org.telegram.messenger", "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call",
        "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call.video"),
    GoogleMeet("com.google.android.apps.tachyon",
        "vnd.android.cursor.item/com.google.android.apps.tachyon.phone.meet.audio",
        "vnd.android.cursor.item/com.google.android.apps.tachyon.phone.meet");

    val title get() = when (this) { Mobile -> "Phone"; GoogleMeet -> "Google Meet"; else -> name }
}

data class Person(val name: String, val number: String, val international: String?,
                  val shortcuts: Map<Service, Long> = emptyMap(), val thumbnail: Uri? = null,
                  val favorite: Boolean = false, val label: String? = null,
                  val contactUri: Uri? = null,
                  val videoShortcuts: Map<Service, Long> = emptyMap(), val meetIssue: String? = null) {
    val numberKey get() = international ?: number
    fun actions(video: Boolean) = if (video) videoShortcuts else shortcuts
}
// Keep historical labels readable even when a calling app is removed.
data class Recent(val number: String, val serviceName: String, val time: Long, val video: Boolean = false) {
    constructor(number: String, service: Service, time: Long, video: Boolean = false) :
        this(number, service.name, time, video)
    val title get() = Service.values().firstOrNull { it.name == serviceName }?.title ?: serviceName
}

fun clean(value: String) = PhoneNumberUtils.stripSeparators(value)
fun Person.matches(input: String) = number == input || international == input

private val providers = listOf(Service.Signal, Service.WhatsApp, Service.Telegram, Service.GoogleMeet)
private data class Shortcut(val service: Service, val address: String, val id: Long, val video: Boolean)

// Preview and launch use the same lookup, including contacts saved in multiple formats.
class Directory(val people: List<Person> = emptyList(), val videoAvailable: Boolean = false) {
    val meetVideoAvailable = people.any { Service.GoogleMeet in it.videoShortcuts }
    private val numbers = buildMap<String, Person> {
        for (p in people) {
            putIfAbsent(p.number, p)
            p.international?.let { putIfAbsent(it, p) }
        }
    }

    fun lookup(number: String): Person? {
        if (number.isEmpty()) return null
        return numbers[number] ?: PhoneNumberUtils.formatNumberToE164(number, Locale.getDefault().country)
            ?.let(numbers::get)
    }
}

internal fun Context.handles(intent: Intent): Boolean {
    val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        ?: return false
    return info.packageName == intent.`package` && info.exported && info.enabled &&
        (info.permission.isNullOrEmpty() || checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED)
}

// Telegram stores the user ID in DATA1. SYNC1 on the same raw contact holds
// the international phone number when shared. Never guess by display name.
private fun Context.telegramNumbers() = buildMap<Long, String> {
    contentResolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.SYNC1),
        "${RawContacts.ACCOUNT_TYPE} = ? AND ${RawContacts.DELETED} = 0",
        arrayOf(Service.Telegram.pkg), null)?.use { cursor ->
        while (cursor.moveToNext()) {
            val digits = cursor.getString(1)?.removePrefix("+") ?: continue
            if (digits.isNotEmpty() && digits.all(Char::isDigit)) put(cursor.getLong(0), "+$digits")
        }
    }
}

fun Context.loadDirectory(): Directory {
    val telegram by lazy { telegramNumbers() }
    val phones = mutableListOf<Pair<Long, Person>>()
    val shortcuts = mutableMapOf<Long, MutableList<Shortcut>>()
    val email = mutableSetOf<Long>()
    val unparsed = mutableSetOf<Long>()
    val types = listOf(Phone.CONTENT_ITEM_TYPE, MEET_EMAIL, "$MEET_EMAIL.audio") + providers.flatMap { listOf(it.mime, it.videoMime) }.filter(String::isNotEmpty)
    contentResolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME,
        Data.MIMETYPE, Data.DATA1, Data._ID, Phone.NORMALIZED_NUMBER, Data.PHOTO_THUMBNAIL_URI, Data.STARRED,
        Phone.TYPE, Phone.LABEL, Data.LOOKUP_KEY, Data.RAW_CONTACT_ID),
        "${Data.MIMETYPE} IN (${types.joinToString { "?" }})", types.toTypedArray(), Data.DISPLAY_NAME + " COLLATE LOCALIZED")?.use {
        while (it.moveToNext()) {
            val id = it.getLong(0)
            val type = it.getString(2)
            if (type == MEET_EMAIL || type == "$MEET_EMAIL.audio") {
                email.add(id)
                continue
            }
            // The phone projection already includes DATA2, DATA3 and DATA4 at 8, 9 and 5.
            val value = if (type == Service.GoogleMeet.mime || type == Service.GoogleMeet.videoMime) {
                val address = meetAddress(listOf(it.getString(3), it.getString(8), it.getString(9), it.getString(5)))
                if (address == null) {
                    unparsed.add(id)
                    continue
                }
                address
            } else it.getString(3) ?: continue
            if (it.getString(2) == Phone.CONTENT_ITEM_TYPE) {
                val number = clean(value)
                if (number.isNotBlank()) phones += id to Person(it.getString(1) ?: number, number,
                    it.getString(5) ?: PhoneNumberUtils.formatNumberToE164(number, Locale.getDefault().country),
                    thumbnail = it.getString(6)?.let(Uri::parse), favorite = it.getInt(7) != 0,
                    label = if (it.isNull(8)) null else Phone.getTypeLabel(resources, it.getInt(8), it.getString(9)).toString(),
                    contactUri = it.getString(10)?.let { key ->
                        android.provider.ContactsContract.Contacts.getLookupUri(id, key)
                    })
            } else {
                val mime = it.getString(2)
                val app = providers.firstOrNull { s -> s.mime == mime || s.videoMime == mime } ?: continue
                val address = when (app) {
                    Service.WhatsApp -> "+" + value.substringBefore("@").removePrefix("+")
                    Service.Telegram -> telegram[it.getLong(11)] ?: continue
                    else -> value
                }
                shortcuts.getOrPut(id) { mutableListOf() }.add(Shortcut(app, clean(address), it.getLong(4), mime == app.videoMime))
            }
        }
    }
    // Resolve one real contact action per app and mode instead of probing every row.
    val supported = mutableMapOf<Pair<Service, Boolean>, Boolean>()
    val matches = phones.map { (id, p) ->
        val candidates = shortcuts[id].orEmpty().filter { action ->
            if (action.service == Service.GoogleMeet) p.meetMatches(action.address) else p.matches(action.address)
        }
        val actions = candidates.filter { action ->
            supported.getOrPut(action.service to action.video) {
                handles(action.service.contactIntent(action.id, action.video))
            }
        }
        val issue = when {
            actions.any { it.service == Service.GoogleMeet } -> null
            candidates.any { it.service == Service.GoogleMeet } -> "Meet cannot open this shortcut"
            shortcuts[id].orEmpty().any { it.service == Service.GoogleMeet } -> "Meet number differs from this number"
            id in unparsed -> "Meet shortcut has no clear phone number"
            id in email -> "Only email shortcuts available"
            else -> null
        }
        p.copy(meetIssue = issue, shortcuts = actions.filterNot { it.video }.associate { it.service to it.id },
            videoShortcuts = actions.filter { it.video }.associate { it.service to it.id })
    }
    val byNumber = matches.groupBy { it.international ?: it.number }
    val people = matches.distinctBy { it.name to it.number }.map { p ->
        val rows = byNumber.getValue(p.international ?: p.number)
        if (rows.size == 1) p else p.copy(
            favorite = rows.any { it.favorite && it.name == p.name },
            shortcuts = rows.flatMap { it.shortcuts.toList() }.toMap(),
            videoShortcuts = rows.flatMap { it.videoShortcuts.toList() }.toMap())
    }
    return Directory(people, supported[Service.Signal to true] == true && supported[Service.WhatsApp to true] == true)
}

// An explicit choice is strict. Never send a call to an excluded service.
fun routes(person: Person?, signal: Boolean, whatsapp: Boolean, video: Boolean = false,
           preferred: Service? = null, telegram: Boolean = true, meet: Boolean = true): List<Service> = buildList {
    val actions = person?.actions(video).orEmpty()
    if ((preferred == null || preferred == Service.Signal) && signal && Service.Signal in actions) add(Service.Signal)
    if ((preferred == null || preferred == Service.WhatsApp) && whatsapp && Service.WhatsApp in actions) add(Service.WhatsApp)
    if (telegram && (preferred == null || preferred == Service.Telegram) && Service.Telegram in actions) add(Service.Telegram)
    if (meet && (preferred == null || preferred == Service.GoogleMeet) && Service.GoogleMeet in actions) add(Service.GoogleMeet)
    if (!video && (preferred == null || preferred == Service.Mobile)) add(Service.Mobile)
}

private fun Service.contactIntent(id: Long, video: Boolean) = Intent(Intent.ACTION_VIEW).setPackage(pkg)
    .setDataAndType(ContentUris.withAppendedId(Data.CONTENT_URI, id), if (video) videoMime else mime)

fun Service.intent(number: String, person: Person?, video: Boolean = false): Intent {
    if (this == Service.Mobile) {
        require(!video)
        return Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
    }
    return contactIntent(requireNotNull(person?.actions(video)?.get(this)), video)
}

fun SharedPreferences.history(): List<Recent> {
    val rows = JSONArray(getString("recent", "[]"))
    return List(rows.length()) {
        val row = rows.getJSONArray(it)
        Recent(row.getString(0), row.getString(1), row.getLong(2), row.optBoolean(3, false))
    }
}

fun SharedPreferences.save(rows: List<Recent>) {
    val json = JSONArray()
    rows.take(100).forEach { json.put(JSONArray(listOf(it.number, it.serviceName, it.time, it.video))) }
    edit().putString("recent", json.toString()).apply()
}
