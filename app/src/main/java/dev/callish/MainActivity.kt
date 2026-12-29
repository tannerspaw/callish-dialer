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
    private val prefs by lazy { getSharedPreferences("calls", MODE_PRIVATE) }
    private fun allowed(permission: String) = checkSelfPermission(permission) == PERMISSION_GRANTED
    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private val requestPhone = registerForActivityResult(RequestPermission()) { granted ->
        revision++
        if (!granted) message("Signal calls need Phone access. You can allow it later in Android settings.")
    }

    override fun onResume() {
        super.onResume()
        revision++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        var number by rememberSaveable { mutableStateOf("") }
        var grid by remember { mutableStateOf(prefs.getBoolean("favoritesGrid", true)) }
        var signal by remember { mutableStateOf(prefs.getBoolean("Signal", true)) }
        var whatsapp by remember { mutableStateOf(prefs.getBoolean("WhatsApp", true)) }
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
            if (!directory.videoAvailable) wantsVideo = false
            loading = false
        }
        val grant = rememberLauncherForActivityResult(RequestPermission()) {
            revision++
            if (!it) message("Contacts access is optional. You can enable it in Android settings.")
        }
        val signalEnabled = signal && allowed(CALL_PHONE)
        val canSwitch = directory.videoAvailable && (signalEnabled || whatsapp)
        val video = wantsVideo && canSwitch
        val person = remember(directory, number) { directory.lookup(number) }
        fun choicesFor(target: Person?) = routes(target, signalEnabled, whatsapp, video)
        val selected = choicesFor(person).firstOrNull()
        val switchMode: (() -> Unit)? = if (canSwitch) ({ wantsVideo = !video }) else null
        fun launchCall(dialed: String) {
            val target = directory.lookup(dialed)
            for (service in choicesFor(target)) {
                try {
                    startActivity(service.intent(dialed, target, video))
                } catch (_: ActivityNotFoundException) {
                    continue
                } catch (_: SecurityException) {
                    continue
                }
                recents = (listOf(Recent(dialed, service, System.currentTimeMillis(), video)) + recents).take(100)
                prefs.save(recents)
                return
            }
            message(if (video) "Video unavailable for this number. Switch to audio to call." else "No calling app available")
        }
        BackHandler(settings) { settings = false }
        val titles = listOf("Contacts", "Recents", "Keypad")
        val icons = listOf(R.drawable.people, R.drawable.history, R.drawable.dialpad)
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (settings) IconButton({ settings = false }) {
                        Icon(painterResource(R.drawable.arrow_back), "Back")
                    } else Image(painterResource(R.drawable.cat), null, Modifier.size(48.dp).requiredSize(76.dp))
                    Text(if (settings) "Settings" else if (tab == 2) "Callish" else titles[tab],
                        Modifier.weight(1f).padding(start = 8.dp), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    if (!settings && video) Text("Video", Modifier.padding(end = 8.dp),
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    if (!settings) FilledTonalIconButton({ settings = true }) {
                        Icon(painterResource(R.drawable.settings), "Settings")
                    }
                }
                Box(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()) {
                    when {
                        settings -> Settings(theme, changeTheme, grid, { enabled ->
                            grid = enabled
                            prefs.edit().putBoolean("favoritesGrid", enabled).apply()
                        }, signal, whatsapp, { service, value ->
                            if (service == Service.Signal) signal = value else whatsapp = value
                            prefs.edit().putBoolean(service.name, value).apply()
                        }, { recents = emptyList(); prefs.save(recents) }, {
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/tannerspaw")))
                            } catch (_: ActivityNotFoundException) { message("No browser installed") }
                        })
                        tab == 0 -> Contacts(directory.people, grid, access, loading, video, canSwitch,
                            { choicesFor(directory.lookup(it)).firstOrNull()?.title ?: "No video" },
                            { grant.launch(READ_CONTACTS) }, ::launchCall)
                        tab == 1 && loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        tab == 1 -> Recents(recents, directory, video, canSwitch, ::launchCall)
                        else -> Keypad(number, person?.name, selected, loading, access, video,
                            { grant.launch(READ_CONTACTS) }, { number = it }) {
                            launchCall(number)
                        }
                    }
                    if (!settings && tab != 2 && switchMode != null) {
                        ModeButton(video, switchMode, Modifier.align(Alignment.BottomEnd).padding(16.dp))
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
