# Callish

A Kotlin and Jetpack Compose audio and video dialer for Android 8 and up. Callish leaves
your default phone app in place. It uses Material 3 Expressive and Android's
dynamic colors on Android 12 and later. Older devices use a coral palette.

The first launch opens Keypad. Later launches remember the last main tab,
even if you left from Settings. Fresh launches start with a blank number.

## Screenshots

Select a screenshot to view it full size. These screens use fictional contacts and simulated calling apps.

| Favorites | Recents | Keypad |
| --- | --- | --- |
| [![Favorite contacts in a two-column grid with number labels and calling apps](docs/screenshots/grid.png)](docs/screenshots/grid.png) | [![Audio and video call history in dark mode](docs/screenshots/recents.png)](docs/screenshots/recents.png) | [![Keypad with Signal selected for an audio call](docs/screenshots/keypad.png)](docs/screenshots/keypad.png) |

| List view | Alphabet scroll | Settings |
| --- | --- | --- |
| [![Favorites displayed as a list](docs/screenshots/contacts.png)](docs/screenshots/contacts.png) | [![Letter preview while jumping to contacts starting with M](docs/screenshots/alphabet.png)](docs/screenshots/alphabet.png) | [![Theme, favorites layout, and calling preferences](docs/screenshots/settings.png)](docs/screenshots/settings.png) |

| Video mode | Video keypad | Dark mode |
| --- | --- | --- |
| [![Contacts showing which app can make each video call](docs/screenshots/video.png)](docs/screenshots/video.png) | [![Keypad with a Signal video call button](docs/screenshots/video-keypad.png)](docs/screenshots/video-keypad.png) | [![Dark keypad showing WhatsApp as the selected service](docs/screenshots/dark.png)](docs/screenshots/dark.png) |

## Calling

Contacts and Recents load available profile thumbnails from Android contacts,
with initials as a fallback. Number labels such as Mobile, Work, Home and
custom labels come from Android. Long-press a saved contact in either list
to edit its number labels in the system contact editor. Callish does not save photos in call history.

Connect contacts from the keypad or Contacts tab. Android starred contacts
appear first in a two-column grid. Turn off **Show favorites as a grid** in
**Settings → Appearance** for a [list view](docs/screenshots/contacts.png).
Callish remembers your selection.

Scroll the list to reveal a slim handle at the
right edge. Drag it to jump by letter or return to Favorites with ★.
The handle disappears after two seconds of inactivity. [See a letter jump](docs/screenshots/alphabet.png).

Tap a contact or recent entry to open the first
available calling app immediately, using current preferences. This keeps
your tab and any unfinished keypad number intact. For manual dialing, hold
0 for an international prefix and hold backspace to clear the number.

Contacts and Favorites show the next calling app beside each number label.
Callish checks for matching contact shortcuts and an accessible Android
activity. It tries Signal first and WhatsApp second, respecting Settings.

Audio is the default. The [floating camera button](docs/screenshots/video.png) appears only when both
apps expose usable video shortcuts for saved numbers and at least one service
is enabled. In Contacts or Recents, tap the camera to switch to video and the
handset to return to audio. Keypad follows that choice. A number marked **No video** cannot start a
video call. Callish never substitutes audio for video. The receiving app
handles its own camera and microphone permissions.

### Audio calls

Android must have a matching voice action in its contacts database. Installing
a service alone does not guarantee that a contact exposes this action.
Callish requests Phone permission on first launch for Signal calls.
If you decline, Callish skips Signal until you grant Phone access in Android
settings under Apps → Callish → Permissions. Without contacts access, or if neither shortcut opens,
Callish opens the system phone app with the number filled in. Confirm the
cellular call there. Use your system phone app directly for emergency calls.

### Call history

Once a service opens, it controls any confirmation and connection. Callish
cannot detect a busy line, a cancellation or a failed connection inside it.
Recents stores up to 100 handoffs locally, including handoffs to the phone app.
It cannot show incoming or missed calls from the device log. Clear entries
from the settings gear. No account, internet access or call log access is
required by Callish.

## Development

Use JDK 17 or 21, Android SDK 36 and Build Tools 35.0.0. Set ANDROID_HOME or
open this folder in Android Studio.

    ./gradlew :app:assembleDebug :app:testDebugUnitTest
    ./gradlew :app:assembleRelease

The debug APK is in app/build/outputs/apk/debug. The optimized release build
needs signing with your own key for distribution. The screen test uses
Robolectric and fictional contacts. PNGs are written to app/build/screens.
Check the handoff on a phone with both apps and synced contacts before
distributing, since the providers can change their contact integrations.

The launcher vector is adapted from the supplied cat artwork. Toolbar and
action glyphs are converted from Google's Material Icons Round under the
Apache 2.0 license in MATERIAL-ICONS-LICENSE.
