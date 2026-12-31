package dev.callish

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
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
internal fun thumbnail(uri: Uri?): ImageBitmap? {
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
internal fun Avatar(name: String?, photo: ImageBitmap?) {
    val colors = listOf(palette.primaryContainer to palette.onPrimaryContainer,
        palette.secondaryContainer to palette.onSecondaryContainer, palette.tertiaryContainer to palette.onTertiaryContainer)
    val (bg, fg) = colors[(name?.firstOrNull()?.code ?: 0) % 3]
    Box(Modifier.size(52.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize().clip(CircleShape),
            contentScale = ContentScale.Crop)
        else if (name != null) Text(name.take(1).uppercase(), fontSize = 22.sp, color = fg)
        else Icon(painterResource(R.drawable.call), null, tint = fg)
    }
}

@Composable
private fun Entry(person: Person?, number: String, detail: String, call: (String) -> Unit,
                  modifier: Modifier = Modifier, tile: Boolean = false,
                  route: String? = null, video: Boolean = false) {
    val name = person?.name
    val photo = thumbnail(person?.thumbnail)
    val context = LocalContext.current
    val view = LocalView.current
    val edit: (() -> Unit)? = person?.contactUri?.let { uri ->
        {
            try {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                context.startActivity(Intent(Intent.ACTION_EDIT, uri))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "No contact editor installed", Toast.LENGTH_SHORT).show()
            } catch (_: SecurityException) {
                Toast.makeText(context, "Edit this contact in your Contacts app", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val caption = listOfNotNull(person?.label, route).joinToString("  ·  ")
    val action = Modifier.combinedClickable(onClickLabel = if (route == CREATE_MEETING) CREATE_MEETING else if (video) "Video call" else "Call", onClick = { call(number) },
        onLongClickLabel = "Edit contact and number labels", onLongClick = edit,
        // Feedback runs before the handoff, so Compose should not repeat it afterward.
        hapticFeedbackEnabled = false)
    if (tile) {
        Column(modifier.clip(RoundedCornerShape(24.dp)).background(palette.surfaceContainer)
            .then(action).padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Avatar(name, photo)
            Spacer(Modifier.height(6.dp))
            Text(name ?: detail, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (caption.isNotBlank()) {
                Text(caption, style = MaterialTheme.typography.labelMedium, color = palette.primary,
                    textAlign = TextAlign.Center)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = palette.onSurfaceVariant,
                textAlign = TextAlign.Center)
        }
        return
    }
    Row(Modifier.fillMaxWidth().then(action).padding(16.dp, 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Avatar(name, photo)
        Column(Modifier.weight(1f)) {
            Text(name ?: formatted(number), fontWeight = FontWeight.Medium, fontSize = 18.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (route != null) Text(caption, style = MaterialTheme.typography.labelMedium, color = palette.primary)
            Text(if (route == null) listOfNotNull(person?.label, detail).joinToString("  ·  ") else detail,
                style = MaterialTheme.typography.bodyMedium, color = palette.onSurfaceVariant)
        }
        Icon(painterResource(if (route == CREATE_MEETING) R.drawable.link else if (video) R.drawable.video else R.drawable.call), null,
            tint = if (route == "No video") palette.outline else palette.primary)
    }
}

@Composable
fun Contacts(people: List<Person>, grid: Boolean, access: Boolean, loading: Boolean,
             video: Boolean, buttonSpace: Dp, routeFor: (String) -> String,
             grant: () -> Unit, call: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    when {
        !access -> Empty("Connect contacts", "Find people and their Signal, WhatsApp, Telegram or Google Meet calling shortcuts. Your contacts stay on this device.") {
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
            val favoriteRows = if (grid) (favorites.size + 1) / 2 else favorites.size
            val stops = remember(favoriteRows, others) { alphabetStops(favoriteRows, others) }
            val state = rememberLazyListState()
            LaunchedEffect(query) { state.scrollToItem(0) }
            Box(Modifier.fillMaxSize()) {
                LazyColumn(state = state, contentPadding = PaddingValues(end = 12.dp, bottom = buttonSpace)) {
                    if (favorites.isNotEmpty()) {
                        item { Label("Favorites") }
                        if (grid) {
                            items(favoriteRows) { row ->
                                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 10.dp)
                                    .height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    repeat(2) { column ->
                                        val contact = favorites.getOrNull(row * 2 + column)
                                        if (contact == null) Spacer(Modifier.weight(1f))
                                        else Entry(contact, contact.number, formatted(contact.number), call,
                                            Modifier.weight(1f).fillMaxHeight(), tile = true,
                                            route = routeFor(contact.number), video = video)
                                    }
                                }
                            }
                        } else {
                            items(favorites) { Entry(it, it.number, formatted(it.number), call, route = routeFor(it.number), video = video) }
                        }
                        if (others.isNotEmpty()) item { Label("Other contacts") }
                    } else if (others.isEmpty()) {
                        item { Label("No matches") }
                    }
                    items(others) { Entry(it, it.number, formatted(it.number), call, route = routeFor(it.number), video = video) }
                }
                Box(Modifier.fillMaxSize().padding(bottom = buttonSpace)) {
                    AlphabetScroll(state, stops)
                }
            }
        }
    }
}

@Composable
fun Recents(history: List<Recent>, directory: Directory, video: Boolean, buttonSpace: Dp, routeFor: (String) -> String, call: (String) -> Unit) {
    if (history.isEmpty()) Empty("No recent calls", "Calls you start with Callish will appear here.")
    else LazyColumn(contentPadding = PaddingValues(bottom = buttonSpace)) {
        item { Label("Started with Callish") }
        items(history) { recent ->
            val person = directory.lookup(recent.number)
            val time = DateUtils.getRelativeTimeSpanString(recent.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            val route = recent.title + if (recent.video) " video" else ""
            Entry(person, recent.number, "$route  ·  $time", call, route = "Next: " + routeFor(recent.number), video = video)
        }
    }
}

@Composable
internal fun Label(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp),
        color = palette.primary, fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(26.dp), color = palette.surfaceContainer) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun MeetSwitch(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change)
        .padding(18.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 8.dp), fontSize = 18.sp)
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
fun Settings(overrideCount: Int, openOverrides: () -> Unit,
             theme: Int, changeTheme: (Int) -> Unit, grid: Boolean, changeGrid: (Boolean) -> Unit,
             signal: Boolean, whatsapp: Boolean, telegram: Boolean, meetAudio: Boolean, meetVideo: Boolean,
             changeMeetAudio: (Boolean) -> Unit,
             toggle: (Service, Boolean) -> Unit, clear: () -> Unit, github: () -> Unit, meetings: @Composable () -> Unit) {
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
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Row(Modifier.fillMaxWidth().toggleable(grid, role = Role.Switch, onValueChange = changeGrid)
                .padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Show favorites as a grid", Modifier.weight(1f).padding(end = 8.dp))
                Switch(grid, onCheckedChange = null)
            }
        }
        Label("Automatic calling")
        Group {
            listOf(Service.Signal to signal, Service.WhatsApp to whatsapp, Service.Telegram to telegram).forEach { (service, on) ->
                Row(Modifier.fillMaxWidth().clickable { toggle(service, !on) }.padding(18.dp, 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(service.title, Modifier.weight(1f), fontSize = 18.sp)
                    Switch(on, { toggle(service, it) })
                }
            }
            MeetSwitch("Google Meet audio calls", meetAudio, changeMeetAudio)
            MeetSwitch("Google Meet video calls", meetVideo) { toggle(Service.GoogleMeet, it) }
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Row(Modifier.fillMaxWidth().clickable(onClick = openOverrides).padding(18.dp, 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Call overrides", fontSize = 18.sp)
                    Text(if (overrideCount == 0) "Choose an app for a number" else "$overrideCount saved",
                        style = MaterialTheme.typography.bodyMedium, color = palette.onSurfaceVariant)
                }
                Icon(painterResource(R.drawable.chevron), null, tint = palette.primary)
            }
        }
        meetings()
        MeetCheck()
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
