package dev.callish

import android.content.*
import android.net.Uri
import android.content.pm.PackageManager
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import org.json.JSONArray
import java.util.Locale

enum class Service(val pkg: String = "", val mime: String = "", val videoMime: String = "") {
    Signal("org.thoughtcrime.securesms", "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.call",
        "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.videocall"),
    WhatsApp("com.whatsapp", "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
        "vnd.android.cursor.item/vnd.com.whatsapp.video.call"),
    Mobile;

    val title get() = if (this == Mobile) "Phone" else name
}

data class Person(val name: String, val number: String, val international: String?,
                  val shortcuts: Map<Service, Long> = emptyMap(), val thumbnail: Uri? = null,
                  val favorite: Boolean = false, val label: String? = null,
                  val contactUri: Uri? = null,
                  val videoShortcuts: Map<Service, Long> = emptyMap()) {
    fun actions(video: Boolean) = if (video) videoShortcuts else shortcuts
}
data class Recent(val number: String, val service: Service, val time: Long, val video: Boolean = false)

fun clean(value: String) = PhoneNumberUtils.stripSeparators(value)
fun Person.matches(input: String) = number == input || international == input

private val providers = listOf(Service.Signal, Service.WhatsApp)
private data class Shortcut(val service: Service, val address: String, val id: Long, val video: Boolean)

// Preview and launch use the same lookup, including contacts saved in multiple formats.
class Directory(val people: List<Person> = emptyList(), val videoAvailable: Boolean = false) {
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

private fun Context.handles(intent: Intent): Boolean {
    val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        ?: return false
    return info.packageName == intent.`package` && info.exported && info.enabled &&
        (info.permission.isNullOrEmpty() || checkSelfPermission(info.permission) == PackageManager.PERMISSION_GRANTED)
}

fun Context.loadDirectory(): Directory {
    val phones = mutableListOf<Pair<Long, Person>>()
    val shortcuts = mutableMapOf<Long, MutableList<Shortcut>>()
    val types = listOf(Phone.CONTENT_ITEM_TYPE) + providers.flatMap { listOf(it.mime, it.videoMime) }
    contentResolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME,
        Data.MIMETYPE, Data.DATA1, Data._ID, Phone.NORMALIZED_NUMBER, Data.PHOTO_THUMBNAIL_URI, Data.STARRED,
        Phone.TYPE, Phone.LABEL, Data.LOOKUP_KEY),
        "${Data.MIMETYPE} IN (${types.joinToString { "?" }})", types.toTypedArray(), Data.DISPLAY_NAME + " COLLATE LOCALIZED")?.use {
        while (it.moveToNext()) {
            val id = it.getLong(0)
            val value = it.getString(3) ?: continue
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
                val address = if (app == Service.WhatsApp) "+" + value.substringBefore("@").removePrefix("+") else value
                shortcuts.getOrPut(id) { mutableListOf() }.add(Shortcut(app, clean(address), it.getLong(4), mime == app.videoMime))
            }
        }
    }
    // Resolve one real contact action per app and mode instead of probing every row.
    val supported = mutableMapOf<Pair<Service, Boolean>, Boolean>()
    val matches = phones.map { (id, p) ->
        val actions = shortcuts[id].orEmpty().filter { action ->
            p.matches(action.address) && supported.getOrPut(action.service to action.video) {
                handles(action.service.contactIntent(action.id, action.video))
            }
        }
        p.copy(shortcuts = actions.filterNot { it.video }.associate { it.service to it.id },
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
    return Directory(people, providers.all { supported[it to true] == true })
}

fun routes(person: Person?, signal: Boolean, whatsapp: Boolean, video: Boolean = false): List<Service> = buildList {
    val actions = person?.actions(video).orEmpty()
    if (signal && Service.Signal in actions) add(Service.Signal)
    if (whatsapp && Service.WhatsApp in actions) add(Service.WhatsApp)
    if (!video) add(Service.Mobile)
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
        Recent(row.getString(0), Service.valueOf(row.getString(1)), row.getLong(2), row.optBoolean(3, false))
    }
}

fun SharedPreferences.save(rows: List<Recent>) {
    val json = JSONArray()
    rows.take(100).forEach { json.put(JSONArray(listOf(it.number, it.service.name, it.time, it.video))) }
    edit().putString("recent", json.toString()).apply()
}
