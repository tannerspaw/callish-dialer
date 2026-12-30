package dev.callish

import android.content.*
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*

internal const val CREATE_MEETING = "Create meeting"

internal enum class MeetingApp(val title: String, val pkg: String) {
    Google("Google Meet", "com.google.android.apps.tachyon"),
    Zoom("Zoom", "us.zoom.videomeetings"),
    Jitsi("Jitsi Meet", "org.jitsi.meet");

    fun launcher() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    // Launcher activities need not declare CATEGORY_DEFAULT. Resolve one explicitly.
    fun entryPoint(context: Context): Intent? {
        val intent = launcher()
        val target = context.packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { it.activityInfo }
            .firstOrNull { it.packageName == pkg && it.exported && it.enabled &&
                (it.permission.isNullOrEmpty() ||
                    context.checkSelfPermission(it.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
            ?: return null
        return intent.setClassName(pkg, target.name)
    }
}

// Keep meeting creation independent of contacts, direct calls and history.
internal fun Context.openMeeting(app: MeetingApp): Boolean {
    fun launch(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
    if (app == MeetingApp.Google) {
        val create = Intent(Intent.ACTION_VIEW, Uri.parse("https://meet.google.com/new")).setPackage(app.pkg)
        if (handles(create) && launch(create)) return true
    }
    return app.entryPoint(this)?.let { launch(it) } ?: false
}

@Composable
internal fun MeetingSettings(installed: List<MeetingApp>, selected: MeetingApp?,
                             select: (MeetingApp?) -> Unit, offer: Boolean, toggle: (Boolean) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Label("Video meetings")
    Group {
        Row(Modifier.fillMaxWidth().clickable { choosing = true }.padding(18.dp, 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Meeting service", fontSize = 18.sp)
                Text(selected?.title ?: "Disabled", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Icon(painterResource(R.drawable.chevron), null, tint = colors.primary)
        }
        if (selected != null) {
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Row(Modifier.fillMaxWidth().toggleable(offer, role = Role.Switch, onValueChange = toggle)
                .padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Offer meetings when direct video is unavailable", Modifier.weight(1f).padding(end = 12.dp))
                Switch(offer, null)
            }
            Text("Create and share invitations in ${selected.title}. Callish won’t send contact details.",
                Modifier.padding(18.dp, 0.dp, 18.dp, 16.dp), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (choosing) AlertDialog(onDismissRequest = { choosing = false },
        title = { Text("Meeting service") },
        text = {
            Column(Modifier.selectableGroup()) {
                for (app in listOf(null) + installed) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(app == selected,
                        role = Role.RadioButton, onClick = { select(app); choosing = false }),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(app == selected, null)
                        Text(app?.title ?: "Disabled", Modifier.padding(start = 14.dp))
                    }
                }
                if (installed.isEmpty()) Text("Install Google Meet, Zoom or Jitsi Meet to create meetings.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }, confirmButton = { TextButton({ choosing = false }) { Text("Cancel") } })
}
