package dev.callish

import android.Manifest.permission.READ_CONTACTS
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun MeetCheck() {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    var granted by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        visible = true
    }
    OutlinedButton(onClick = {
        if (context.checkSelfPermission(READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            granted = true
            visible = true
        } else permission.launch(READ_CONTACTS)
    }) { Text("Check Google Meet dialing") }
    if (!visible) return
    val report by produceState("Checking shortcuts…", granted) {
        value = if (!granted) "Allow Contacts in Android settings and try again."
        else withContext(Dispatchers.IO) {
            try { context.meetReport() }
            catch (_: RuntimeException) { "Could not check shortcuts. Check Contacts access and retry." }
        }
    }
    AlertDialog(onDismissRequest = { visible = false },
        title = { Text("Google Meet dialing") },
        text = { SelectionContainer { Text(report, Modifier.verticalScroll(rememberScrollState())) } },
        confirmButton = { TextButton({ visible = false }) { Text("Done") } })
}

internal fun Context.meetReport(): String = buildString {
    val pkg = MeetingApp.Google.pkg
    val info = try { packageManager.getPackageInfo(pkg, 0) }
        catch (_: PackageManager.NameNotFoundException) {
            append("Meet is unavailable in this Android profile.")
            return@buildString
        }
    appendLine("Meet ${info.versionName} · Android ${android.os.Build.VERSION.RELEASE}")
    fun status(intent: Intent): String {
        intent.setPackage(pkg)
        return when {
            handles(intent) -> "Accessible"
            packageManager.queryIntentActivities(intent, 0).isNotEmpty() -> "Restricted or non-default"
            else -> "No visible handler"
        }
    }
    // Inspect resolution without launching an activity. Keep all contact values out of the report.
    val types = sortedMapOf<String, Long>()
    contentResolver.query(Data.CONTENT_URI, arrayOf(Data.MIMETYPE, Data._ID), null, null, null)
        ?.use { cursor ->
            while (cursor.moveToNext()) {
                val type = cursor.getString(0) ?: continue
                types.putIfAbsent(type, cursor.getLong(1))
            }
        } ?: error("Contacts unavailable")
    appendLine("\nContact actions")
    var found = false
    for ((type, id) in types) {
        val uri = ContentUris.withAppendedId(Data.CONTENT_URI, id)
        val state = status(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type))
        if (state == "No visible handler" && !type.contains(Regex("tachyon|duo|meet", RegexOption.IGNORE_CASE))) continue
        found = true
        val label = if (type.matches(Regex("vnd.android.cursor.item/[a-zA-Z._-]{1,120}"))) type.substringAfter('/') else "Other type"
        appendLine("$label — $state")
    }
    if (!found) appendLine("No Meet shortcuts detected")
    appendLine(if (Phone.CONTENT_ITEM_TYPE in types) "Phone entries present" else "No phone entries visible")
    val people = loadDirectory().people.distinctBy { it.numberKey }
    appendLine("\nMatched numbers")
    appendLine("Audio · ${people.count { Service.GoogleMeet in it.shortcuts }}")
    appendLine("Video · ${people.count { Service.GoogleMeet in it.videoShortcuts }}")
    appendLine("\nUnmatched numbers")
    val missing = people.filter { Service.GoogleMeet !in it.shortcuts && Service.GoogleMeet !in it.videoShortcuts }
    if (missing.isEmpty()) appendLine("None")
    missing.groupingBy { it.meetStatus() }.eachCount().forEach { (reason, count) ->
        appendLine("$reason · $count")
    }
    appendLine("\nPhone number actions")
    val tel = Uri.parse("tel:+12025550100")
    appendLine("Dial — ${status(Intent(Intent.ACTION_DIAL, tel))}")
    appendLine("Call — ${status(Intent(Intent.ACTION_CALL, tel))}")
    appendLine("View — ${status(Intent(Intent.ACTION_VIEW, tel))}")
    append("\nNo calls placed. An accessible action may still open a preview or require confirmation.")
}
