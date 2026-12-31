package dev.callish

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
fun CallOverrides(directory: Directory, saved: Map<String, Service>, editing: String?,
                  access: Boolean, loading: Boolean, signal: Boolean, whatsapp: Boolean, telegram: Boolean, meetAudio: Boolean, meetVideo: Boolean,
                  grant: () -> Unit, edit: (String) -> Unit, save: (String, Service?) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    if (loading) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    if (editing != null) {
        val contact = directory.lookup(editing)
        val current = saved[editing]
        var selection by rememberSaveable(editing) { mutableStateOf(current) }
        val available = routes(contact, signal, whatsapp, telegram = telegram, meet = meetAudio) +
            routes(contact, signal, whatsapp, video = true, telegram = telegram, meet = meetVideo)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(contact?.name, thumbnail(contact?.thumbnail))
            Text(contact?.name ?: formatted(editing), Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.headlineSmall)
            if (contact != null) Text(listOfNotNull(contact.label, formatted(contact.number)).joinToString("  ·  "),
                color = colors.onSurfaceVariant)
            Spacer(Modifier.height(22.dp))
            Group {
                Column(Modifier.selectableGroup()) {
                    for (choice in listOf(null, Service.Signal, Service.WhatsApp, Service.Telegram, Service.GoogleMeet, Service.Mobile)) {
                        val enabled = choice == null || choice in available
                        val explanation = when {
                            choice == null -> "Follow the order in Automatic calling"
                            choice == Service.Mobile -> "System dialer for audio only"
                            choice == Service.Signal && !signal -> "Check Signal and Phone access in settings"
                            choice == Service.WhatsApp && !whatsapp -> "WhatsApp is turned off in settings"
                            choice == Service.Telegram && !telegram -> "Check Telegram and Phone access in settings"
                            choice == Service.GoogleMeet && !meetAudio && !meetVideo -> "Google Meet calls are turned off in settings"
                            choice == Service.GoogleMeet && contact != null -> when {
                                !meetAudio && Service.GoogleMeet in contact.shortcuts ->
                                    if (enabled) "Video only · Audio is off" else "Meet audio is off in settings"
                                !meetVideo && Service.GoogleMeet in contact.videoShortcuts ->
                                    if (enabled) "Audio only · Video is off" else "Meet video is off in settings"
                                else -> contact.meetStatus()
                            }
                            !enabled -> "No calling shortcut for this number"
                            else -> "Use only ${choice.title} for this number"
                        }
                        Row(Modifier.fillMaxWidth().selectable(selected = selection == choice,
                            enabled = enabled, role = Role.RadioButton, onClick = { selection = choice })
                            .padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selection == choice, null, enabled = enabled)
                            Column(Modifier.padding(start = 14.dp)) {
                                Text(choice?.title ?: "Automatic", fontWeight = FontWeight.Medium,
                                    color = if (enabled) colors.onSurface else colors.outline)
                                Text(explanation, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Text("Choose Automatic to remove an override.",
                Modifier.padding(12.dp, 16.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Button({ save(editing, selection) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = selection != current && (selection == null || selection in available)) {
                Text(if (selection == null && current != null) "Remove override" else "Save")
            }
        }
        return
    }
    val (pinned, contacts) = remember(query, directory, saved) {
        val term = query.trim()
        val digits = term.filter { it.isDigit() }
        fun matches(p: Person?, key: String) = term.isEmpty() || p?.name?.contains(term, true) == true ||
            (digits.isNotEmpty() && (key.contains(digits) || p?.number?.contains(digits) == true))
        saved.keys.filter { matches(directory.lookup(it), it) } to directory.people.filter {
            it.numberKey !in saved && matches(it, it.numberKey)
        }.distinctBy { it.numberKey }
    }
    Column(Modifier.fillMaxSize()) {
        Text("Choose a calling app for a specific number. All other numbers keep automatic routing.",
            Modifier.padding(horizontal = 20.dp), color = colors.onSurfaceVariant)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp, 12.dp),
            placeholder = { Text("Search names or numbers") }, singleLine = true, shape = CircleShape,
            leadingIcon = { Icon(painterResource(R.drawable.search), null) })
        val listState = rememberLazyListState()
        LaunchedEffect(query) { listState.scrollToItem(0) }
        LazyColumn(state = listState) {
            if (pinned.isNotEmpty()) {
                item { Label("Saved overrides") }
                items(pinned) { key -> OverrideRow(key, directory.lookup(key), saved[key], edit) }
            }
            if (!access) {
                item { Button(grant, Modifier.padding(16.dp)) { Text("Connect contacts") } }
            } else if (contacts.isNotEmpty()) {
                item { Label("Choose a contact") }
                items(contacts) { OverrideRow(it.numberKey, it, null, edit) }
            } else if (pinned.isEmpty()) item { Label("No matching contacts") }
        }
    }
}

@Composable
private fun OverrideRow(key: String, person: Person?, service: Service?, edit: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { edit(key) }.padding(16.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(person?.name, thumbnail(person?.thumbnail))
        Column(Modifier.weight(1f)) {
            Text(person?.name ?: formatted(key), maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium, fontSize = 17.sp)
            if (person != null) Text(listOfNotNull(person.label, formatted(person.number)).joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (service != null) Text(service.title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Icon(painterResource(R.drawable.chevron), null, tint = MaterialTheme.colorScheme.outline)
    }
}
