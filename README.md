# Callish

A Kotlin and Jetpack Compose audio dialer for Android 8 and up. Callish leaves
your default phone app in place. It uses Material 3 Expressive and Android's
dynamic colors on Android 12 and later. Older devices use a coral palette.

The first launch opens Keypad. Later launches remember the last main tab,
even if you left from Settings. Fresh launches start with a blank number.

## Screenshots

| Contacts | Recents | Keypad | Settings |
| --- | --- | --- | --- |
| [![Favorites and contact photos](docs/screenshots/contacts.png)](docs/screenshots/contacts.png) | [![Recent calls and the service used](docs/screenshots/recents.png)](docs/screenshots/recents.png) | [![Keypad with Signal selected automatically](docs/screenshots/keypad.png)](docs/screenshots/keypad.png) | [![Dark theme and automatic calling preferences](docs/screenshots/settings.png)](docs/screenshots/settings.png) |

Select a screenshot to view it full size. All contacts shown are fictional.

## Calling

Contacts and Recents load available profile thumbnails from Android contacts,
with initials as a fallback. Callish does not save photos in call history.

Connect contacts from the keypad or Contacts tab. Android starred contacts
appear first in Favorites. Tap a contact or recent entry to open the first
available calling app immediately, using current preferences. This keeps
your tab and any unfinished keypad number intact. For manual dialing, hold
0 for an international prefix and hold backspace to clear the number.

Callish tries enabled voice shortcuts in order, first Signal and then WhatsApp.
Android must have a matching voice action in its contacts database. Installing
a service alone does not guarantee that a contact exposes this action.
Callish requests Phone permission on first launch for Signal voice calls.
If you decline, Callish skips Signal until you grant Phone access in Android
settings under Apps → Callish → Permissions. Without contacts access, or if neither shortcut opens,
Callish opens the system phone app with the number filled in. Confirm the
cellular call there. Use your system phone app directly for emergency calls.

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
