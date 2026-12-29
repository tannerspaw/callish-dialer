package dev.callish

import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

private val palette @Composable get() = MaterialTheme.colorScheme

@Composable
private fun Empty(title: String, detail: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(32.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.cat), null, Modifier.size(172.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(detail, Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center, color = palette.onSurfaceVariant)
        action?.invoke()
    }
}

@Composable
private fun thumbnail(uri: Uri?): ImageBitmap? {
    if (uri == null) return null
    val resolver = LocalContext.current.contentResolver
    // Reset immediately when a lazy list row is reused for a different person.
    return key(uri) {
        produceState<ImageBitmap?>(null) {
            value = withContext(Dispatchers.IO) {
                try {
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
        }.value
    }
}

@Composable
private fun Entry(person: Person?, number: String, detail: String, call: (String) -> Unit) {
    val name = person?.name
    val photo = thumbnail(person?.thumbnail)
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Call") { call(number) }.padding(16.dp, 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val colors = listOf(palette.primaryContainer to palette.onPrimaryContainer,
            palette.secondaryContainer to palette.onSecondaryContainer, palette.tertiaryContainer to palette.onTertiaryContainer)
        val (bg, fg) = colors[(name?.firstOrNull()?.code ?: 0) % 3]
        Box(Modifier.size(52.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
            if (photo != null) Image(photo, null, Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop)
            else if (name != null) Text(name.take(1).uppercase(), fontSize = 22.sp, color = fg)
            else Icon(painterResource(R.drawable.call), null, tint = fg)
        }
        Column(Modifier.weight(1f)) {
            Text(name ?: formatted(number), fontWeight = FontWeight.Medium, fontSize = 18.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = palette.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.call), null, tint = palette.primary)
    }
}

@Composable
fun Contacts(people: List<Person>, access: Boolean, loading: Boolean, grant: () -> Unit, call: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    when {
        !access -> Empty("Connect contacts", "Find people and their Signal or WhatsApp calling shortcuts. Your contacts stay on this device.") {
            Button(grant) { Text("Allow access") }
        }
        loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        people.isEmpty() -> Empty("No contacts yet", "Saved phone numbers will appear here.")
        else -> Column {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text("Search names or numbers") }, singleLine = true, shape = CircleShape,
                leadingIcon = { Icon(painterResource(R.drawable.search), null) })
            val (favorites, others) = remember(query, people) {
                people.filter { it.name.contains(query.trim(), true) || it.number.contains(query.trim()) }
                    .partition { it.favorite }
            }
            LazyColumn {
                if (favorites.isNotEmpty()) {
                    item { Label("Favorites") }
                    items(favorites) { Entry(it, it.number, formatted(it.number), call) }
                    if (others.isNotEmpty()) item { Label("Other contacts") }
                } else if (others.isEmpty()) {
                    item { Label("No matches") }
                }
                items(others) { Entry(it, it.number, formatted(it.number), call) }
            }
        }
    }
}

@Composable
fun Recents(history: List<Recent>, people: List<Person>, call: (String) -> Unit) {
    if (history.isEmpty()) Empty("No recent calls", "Calls you start with Callish will appear here.")
    else LazyColumn {
        item { Label("Started with Callish") }
        items(history) { recent ->
            val person = people.firstOrNull { it.matches(recent.number) }
            val time = DateUtils.getRelativeTimeSpanString(recent.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            Entry(person, recent.number, "${recent.service}  ·  $time", call)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp),
        color = palette.primary, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(26.dp), color = palette.surfaceContainer) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun Settings(theme: Int, changeTheme: (Int) -> Unit, signal: Boolean, whatsapp: Boolean,
             toggle: (Service, Boolean) -> Unit, clear: () -> Unit, github: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Label("Appearance")
        Group {
            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("System", "Light", "Dark").forEachIndexed { i, title ->
                    Surface({ changeTheme(i) }, Modifier.weight(1f), shape = CircleShape,
                        color = if (theme == i) palette.primary else palette.surface) {
                        Text(title, Modifier.padding(vertical = 14.dp), textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Label("Automatic calling")
        Group {
            listOf(Service.Signal to signal, Service.WhatsApp to whatsapp).forEach { (service, on) ->
                Row(Modifier.fillMaxWidth().clickable { toggle(service, !on) }.padding(18.dp, 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(service.name, Modifier.weight(1f), fontSize = 18.sp)
                    Switch(on, { toggle(service, it) })
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Text("Callish tries Signal first, then WhatsApp, using voice shortcuts in your contacts. Otherwise it opens your phone dialer.",
                Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium, color = palette.onSurfaceVariant)
        }
        Label("Privacy")
        Group { Action("Clear recents", R.drawable.delete_outline) { confirm = true } }
        Label("About Callish")
        Group { Action("GitHub  ·  @tannerspaw", R.drawable.open_in_new, github) }
        Spacer(Modifier.height(24.dp))
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Clear recents?") }, text = { Text("This removes all call history saved by Callish.") },
        confirmButton = { TextButton({ clear(); confirm = false }) { Text("Clear") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable
private fun Action(title: String, icon: Int, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(20.dp)) {
        Text(title, Modifier.weight(1f))
        Icon(painterResource(icon), null, tint = palette.primary)
    }
}
