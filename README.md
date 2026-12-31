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
The handle disappears after two seconds of inactivity. On supported phones,
dragging to a new letter gives a light tick and holding a contact to edit
gives a long-press pulse. Both follow Android’s touch feedback settings. [See a letter jump](docs/screenshots/alphabet.png).

Tap a contact or recent entry to open the first
available calling app immediately, using current preferences. This keeps
your tab and any unfinished keypad number intact. For manual dialing, hold
0 for an international prefix and hold backspace to clear the number.

Contacts and Favorites show the next calling app beside each number label.
Callish checks for matching contact shortcuts and an accessible Android
activity. Automatic calling skips disabled and unavailable apps in this order.

| Mode | First | Second | Third | Fourth | Last |
| --- | --- | --- | --- | --- | --- |
| Audio | Signal | WhatsApp | Telegram | Google Meet | Phone |
| Video | Signal | WhatsApp | Telegram | Google Meet | — |

Telegram requires a synced Telegram contact with a matching phone number.
A shortcut can be stale. Only the receiving app
can confirm that the other person is still reachable.

Audio is the default. The [floating camera button](docs/screenshots/video.png) appears when both
Signal and WhatsApp expose usable video shortcuts for saved numbers and at least one service
is enabled, when Google Meet video is enabled with a matching shortcut, or when you select a meeting service. In Contacts or Recents, tap the camera to switch to video and the
handset to return to audio. Keypad follows that choice. A number marked **No video** cannot start a
video call. Callish never substitutes audio for video. The receiving app
handles its own camera and microphone permissions.

### Direct Google Meet calls

Under **Settings → Automatic calling**, switch **Google Meet audio calls** and
**Google Meet video calls** on or off independently. A call can ring immediately.
Direct calls work without choosing a meeting service.

Callish matches phone shortcuts to saved numbers. Email-only shortcuts do not
qualify. To check a specific number, open **Settings → Call overrides** and
look under **Google Meet**. For totals, tap **Check Google Meet dialing** in
Settings. The check runs locally and places no calls.

### Video meetings

| Disabled by default | Meeting settings | Contacts in video mode |
| --- | --- | --- |
| ![Meeting service disabled](docs/screenshots/meeting-picker.png) | ![Meeting preferences](docs/screenshots/meeting-settings.png) | ![Create meeting beside numbers without direct video](docs/screenshots/meetings.png) |

Open **Settings → Video meetings → Meeting service**. The default is **Disabled**.
Choose Google Meet, Zoom or Jitsi Meet to enable video mode even without direct
video shortcuts. Tap the camera on Contacts or Recents, then the link button
above the handset. Both buttons stay off the keypad.

Direct calls keep their usual priority. When a number has no direct video route,
tapping **Create meeting** on Contacts opens your chosen provider. Turn off
**Offer meetings when direct video is unavailable** to keep just the link button.

Callish asks Google Meet to open its new-meeting page when supported. Otherwise
it opens the selected app’s main screen, including for Zoom and Jitsi Meet.
Finish creating the meeting and choose recipients using the provider’s sharing
options. Callish sends no contact details, stores no meeting links or credentials,
and adds no meeting entries to Recents.

### Call overrides

[View saved choices](docs/screenshots/overrides.png) · [Choose a service](docs/screenshots/override-choice.png)

A synced shortcut can remain after someone stops using an app. Open
**Settings → Call overrides**, search by name or number, select the
specific number and choose **Signal**, **WhatsApp**, **Telegram**, **Google Meet** or **Phone**.
Tap **Save**. The rule applies to Contacts, Keypad and redials from Recents.

For the modes it covers, an override uses only the selected service. If it becomes unavailable,
Callish will not try another app. Phone supports audio only. Global service
switches and permissions still apply. Select **Automatic** and tap
**Remove override** to restore normal routing. Saved choices stay on this
device and do not modify Android contacts.

### Audio calls

Android must have a matching voice action in its contacts database. Installing
a service alone does not guarantee that a contact exposes this action.
Callish requests Phone permission on first launch for Signal and Telegram calls.
If you decline, Callish skips Signal and Telegram until you grant Phone access in Android
settings under Apps → Callish → Permissions. Without contacts access, or if no automatic audio shortcut opens,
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
