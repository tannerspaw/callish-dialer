package dev.callish

import android.Manifest.permission.*
import android.content.*
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.*
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private var revision by mutableIntStateOf(0)
    private val overridePrefs by lazy { getSharedPreferences("call_overrides", MODE_PRIVATE) }
    private val prefs by lazy { getSharedPreferences("calls", MODE_PRIVATE) }
    private fun allowed(permission: String) = checkSelfPermission(permission) == PERMISSION_GRANTED
    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private val requestPhone = registerForActivityResult(RequestPermission()) { granted ->
        revision++
        if (!granted) message("Signal and Telegram calls need Phone access. You can allow it later in Android settings.")
    }

    override fun onResume() {
        super.onResume()
        revision++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Preserve both modes for users who disabled Meet before the switches split.
        if (!prefs.contains("GoogleMeetAudio")) {
            prefs.edit().putBoolean("GoogleMeetAudio", prefs.getBoolean(Service.GoogleMeet.name, true)).apply()
        }
        // Retire 1.0.8 preferences without touching other overrides or call history.
        val retired = overridePrefs.all.filterValues { it == "Meet" }.keys
        if (retired.isNotEmpty()) {
            val edit = overridePrefs.edit()
            retired.forEach { edit.remove(it) }
            edit.apply()
        }
        if (prefs.contains("Meet") || prefs.contains("meetAudio")) {
            prefs.edit().remove("Meet").remove("meetAudio").apply()
        }
        enableEdgeToEdge()
        setContent { App() }
        if (!prefs.getBoolean("phonePromptHandled", false)) {
            prefs.edit().putBoolean("phonePromptHandled", true).apply()
            if (!allowed(CALL_PHONE)) requestPhone.launch(CALL_PHONE)
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun App() {
        var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
        val dark = theme == 2 || theme == 0 && isSystemInDarkTheme()
        val colors = when {
            Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(this)
            Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(this)
            dark -> darkColorScheme(primary = Color(0xFFFFB4A7), onPrimary = Color(0xFF571F14),
                primaryContainer = Color(0xFF763427), onPrimaryContainer = Color(0xFFFFDAD3),
                secondaryContainer = Color(0xFF5D403A), onSecondaryContainer = Color(0xFFFFDAD3),
                surface = Color(0xFF1B1210), surfaceContainer = Color(0xFF291D1B))
            else -> lightColorScheme(primary = Color(0xFF994634), onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDAD2), onPrimaryContainer = Color(0xFF753222),
                secondaryContainer = Color(0xFFFFE1DA), onSecondaryContainer = Color(0xFF5A342B),
                surface = Color(0xFFFFF8F5), surfaceContainer = Color(0xFFF9EAE5))
        }
        SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        MaterialExpressiveTheme(colorScheme = colors) {
            Home(theme) { theme = it; prefs.edit().putInt("theme", it).apply() }
        }
    }

    @Composable
    private fun Home(theme: Int, changeTheme: (Int) -> Unit) {
        var tab by rememberSaveable {
            mutableIntStateOf(prefs.getInt("lastTab", 2).takeIf { it in 0..2 } ?: 2)
        }
        fun selectTab(index: Int) {
            tab = index
            prefs.edit().putInt("lastTab", index).apply()
        }
        var settings by rememberSaveable { mutableStateOf(false) }
        var showOverrides by rememberSaveable { mutableStateOf(false) }
        var editing by rememberSaveable { mutableStateOf<String?>(null) }
        var overrides by remember {
            mutableStateOf(overridePrefs.all.mapNotNull { (key, value) ->
                Service.values().firstOrNull { it.name == value }?.let { key to it }
            }.toMap())
        }
        fun closeSettingsPage() {
            when {
                editing != null -> editing = null
                showOverrides -> showOverrides = false
                else -> settings = false
            }
        }
        var number by rememberSaveable { mutableStateOf("") }
        var grid by remember { mutableStateOf(prefs.getBoolean("favoritesGrid", true)) }
        var signal by remember { mutableStateOf(prefs.getBoolean("Signal", true)) }
        var meetAudio by remember { mutableStateOf(prefs.getBoolean("GoogleMeetAudio", true)) }
        var meetVideo by remember { mutableStateOf(prefs.getBoolean(Service.GoogleMeet.name, true)) }
        var telegram by remember { mutableStateOf(prefs.getBoolean("Telegram", true)) }
        var whatsapp by remember { mutableStateOf(prefs.getBoolean("WhatsApp", true)) }
        val installed = remember(revision) { MeetingApp.entries.filter { it.entryPoint(this) != null } }
        var meetingPackage by remember { mutableStateOf(prefs.getString("meetingPackage", null)) }
        val meeting = installed.firstOrNull { it.pkg == meetingPackage }
        var offerMeetings by remember { mutableStateOf(prefs.getBoolean("offerMeetings", true)) }
        fun createMeeting() {
            if (meeting == null || !openMeeting(meeting)) {
                message("Meeting app unavailable. Check Settings → Meeting service.")
                revision++
            }
        }
        var recents by remember { mutableStateOf(prefs.history()) }
        var directory by remember { mutableStateOf(Directory()) }
        var wantsVideo by rememberSaveable { mutableStateOf(false) }
        var access by remember { mutableStateOf(allowed(READ_CONTACTS)) }
        var loading by remember { mutableStateOf(access) }
        LaunchedEffect(revision) {
            access = allowed(READ_CONTACTS)
            loading = access
            directory = if (access) withContext(Dispatchers.IO) {
                try { loadDirectory() } catch (_: SecurityException) { Directory() }
            } else Directory()
            if (!directory.videoAvailable && !(meetVideo && directory.meetVideoAvailable) && meeting == null) wantsVideo = false
            loading = false
        }
        val grant = rememberLauncherForActivityResult(RequestPermission()) {
            revision++
            if (!it) message("Contacts access is optional. You can enable it in Android settings.")
        }
        val signalEnabled = signal && allowed(CALL_PHONE)
        val telegramEnabled = telegram && allowed(CALL_PHONE)
        val canSwitch = meeting != null || (meetVideo && directory.meetVideoAvailable) || directory.videoAvailable && (signalEnabled || whatsapp || directory.people.any {
            telegramEnabled && Service.Telegram in it.videoShortcuts
        })
        val video = wantsVideo && canSwitch
        val showMeeting = video && meeting != null
        val offerMeeting = showMeeting && offerMeetings
        val buttonSpace = when {
            showMeeting -> 156.dp
            canSwitch -> 96.dp
            else -> 0.dp
        }
        val person = remember(directory, number) { directory.lookup(number) }
        fun preferred(dialed: String, target: Person?): Service? {
            if (overrides.isEmpty()) return null
            val key = target?.numberKey ?: android.telephony.PhoneNumberUtils.formatNumberToE164(
                dialed, java.util.Locale.getDefault().country)
            return overrides[key] ?: overrides[dialed]
        }
        fun choicesFor(dialed: String, target: Person?) =
            routes(target, signalEnabled, whatsapp, video, preferred(dialed, target), telegram = telegramEnabled, meet = if (video) meetVideo else meetAudio)
        fun routeLabel(dialed: String): String {
            val target = directory.lookup(dialed)
            return choicesFor(dialed, target).firstOrNull()?.title
                ?: when {
                    tab == 0 && offerMeeting -> CREATE_MEETING
                    video -> "No video"
                    else -> "${preferred(dialed, target)?.title} unavailable"
                }
        }
        val selected = choicesFor(number, person).firstOrNull()
        val switchMode: (() -> Unit)? = if (canSwitch) ({ wantsVideo = !video }) else null
        fun launchCall(dialed: String) {
            val target = directory.lookup(dialed)
            val choices = choicesFor(dialed, target)
            if (tab == 0 && offerMeeting && choices.isEmpty()) {
                createMeeting()
                return
            }
            for (service in choices) {
                try {
                    val intent = service.intent(dialed, target, video)
                    startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    continue
                } catch (_: SecurityException) {
                    continue
                }
                recents = (listOf(Recent(dialed, service, System.currentTimeMillis(), video)) + recents).take(100)
                prefs.save(recents)
                return
            }
            val forced = preferred(dialed, target)
            message(when {
                video -> "Video unavailable for this number. Switch to audio or change Call overrides."
                forced != null -> "${forced.title} unavailable. Check Settings → Call overrides."
                else -> "No calling app available"
            })
        }
        BackHandler(settings) { closeSettingsPage() }
        val titles = listOf("Contacts", "Recents", "Keypad")
        val icons = listOf(R.drawable.people, R.drawable.history, R.drawable.dialpad)
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (settings) IconButton({ closeSettingsPage() }) {
                        Icon(painterResource(R.drawable.arrow_back), "Back")
                    } else Image(painterResource(R.drawable.cat), null, Modifier.size(48.dp).requiredSize(76.dp))
                    Text(if (showOverrides) "Call overrides" else if (settings) "Settings" else if (tab == 2) "Callish" else titles[tab],
                        Modifier.weight(1f).padding(start = 8.dp), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    if (!settings && video) Text("Video", Modifier.padding(end = 8.dp),
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    if (!settings) FilledTonalIconButton({ settings = true }) {
                        Icon(painterResource(R.drawable.settings), "Settings")
                    }
                }
                Box(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()) {
                    when {
                        showOverrides -> CallOverrides(directory, overrides, editing, access, loading,
                            signalEnabled, whatsapp, telegramEnabled, meetAudio, meetVideo, { grant.launch(READ_CONTACTS) }, { editing = it }) { key, choice ->
                            overridePrefs.edit().putString(key, choice?.name).apply()
                            overrides = if (choice == null) overrides - key else overrides + (key to choice)
                            closeSettingsPage()
                        }
                        settings -> Settings(overrides.size, { showOverrides = true }, theme, changeTheme, grid, { enabled ->
                            grid = enabled
                            prefs.edit().putBoolean("favoritesGrid", enabled).apply()
                        }, signal, whatsapp, telegram, meetAudio, meetVideo, { enabled ->
                            meetAudio = enabled
                            prefs.edit().putBoolean("GoogleMeetAudio", enabled).apply()
                        }, { service, value ->
                            when (service) {
                                Service.Signal -> signal = value
                                Service.WhatsApp -> whatsapp = value
                                Service.Telegram -> telegram = value
                                Service.GoogleMeet -> meetVideo = value
                                Service.Mobile -> Unit
                            }
                            prefs.edit().putBoolean(service.name, value).apply()
                        }, { recents = emptyList(); prefs.save(recents) }, {
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/tannerspaw")))
                            } catch (_: ActivityNotFoundException) { message("No browser installed") }
                        }) {
                            MeetingSettings(installed, meeting, { app ->
                                meetingPackage = app?.pkg
                                prefs.edit().putString("meetingPackage", meetingPackage).apply()
                                if (app == null && !directory.videoAvailable && !(meetVideo && directory.meetVideoAvailable)) wantsVideo = false
                            }, offerMeetings) { enabled ->
                                offerMeetings = enabled
                                prefs.edit().putBoolean("offerMeetings", enabled).apply()
                            }
                        }
                        tab == 0 -> Contacts(directory.people, grid, access, loading, video, buttonSpace,
                            ::routeLabel,
                            { grant.launch(READ_CONTACTS) }, ::launchCall)
                        tab == 1 && loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        tab == 1 -> Recents(recents, directory, video, buttonSpace, ::routeLabel, ::launchCall)
                        else -> Keypad(number, person?.name, selected, loading, access, video,
                            { grant.launch(READ_CONTACTS) }, { number = it }) {
                            launchCall(number)
                        }
                    }
                    if (!settings && tab != 2 && switchMode != null) {
                        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.animation.AnimatedVisibility(visible = showMeeting) {
                                FloatingActionButton(onClick = ::createMeeting,
                                    modifier = Modifier.padding(bottom = 12.dp).size(48.dp),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                                    Icon(painterResource(R.drawable.link), "Create meeting in ${meeting?.title.orEmpty()}")
                                }
                            }
                            ModeButton(video, switchMode)
                        }
                    }
                }
                if (!settings) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    windowInsets = WindowInsets(0)) {
                    titles.forEachIndexed { i, title ->
                        NavigationBarItem(tab == i, { selectTab(i) }, { Icon(painterResource(icons[i]), null) }, label = { Text(title) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeButton(video: Boolean, toggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    FloatingActionButton(onClick = toggle, modifier = modifier.size(64.dp),
        containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Icon(painterResource(if (video) R.drawable.call else R.drawable.video),
            if (video) "Switch to audio calls" else "Switch to video calls", Modifier.size(28.dp))
    }
}
