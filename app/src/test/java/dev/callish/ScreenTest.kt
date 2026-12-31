package dev.callish

import android.Manifest
import android.view.HapticFeedbackConstants
import androidx.core.view.allViews
import android.content.*
import android.database.MatrixCursor
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w412dp-h892dp-normal-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val ui = createEmptyComposeRule()

    private class Directory : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                           args: Array<out String>?, order: String?) = MatrixCursor(projection!!).apply {
            if (projection.size == 2 && projection[0] == ContactsContract.Data.MIMETYPE) {
                addRow(arrayOf<Any?>(Phone.CONTENT_ITEM_TYPE, 1L))
                addRow(arrayOf<Any?>("vnd.android.cursor.item/meet.video", 2L))
                return@apply
            }
            if (uri == ContactsContract.RawContacts.CONTENT_URI) {
                addRow(arrayOf<Any?>(804L, "14155550104"))
                addRow(arrayOf<Any?>(805L, "14155550999"))
                return@apply
            }
            listOf("Alex Morgan", "Ari Chen", "Bella Park", "Cameron Lee", "Eli Rivera",
                "Jamie Brooks", "Maya Patel", "Noah Bell", "Sam Jones", "Tara Moss", "Uma Hill",
                "Vera Fox", "Will Hill", "Xander West", "Yuri Lin", "Zoe Lake").forEachIndexed { i, name ->
                val n = (4155550100L + i).toString()
                addRow(arrayOf<Any?>(i+1, name, Phone.CONTENT_ITEM_TYPE, n, i+1, "+1$n",
                    if (i == 0) "content://com.android.contacts/contacts/1/photo" else null,
                    if (i == 0 || i == 3) 1 else 0,
                    when (i % 4) {
                        1 -> Phone.TYPE_WORK
                        2 -> Phone.TYPE_HOME
                        3 -> Phone.TYPE_CUSTOM
                        else -> Phone.TYPE_MOBILE
                    }, if (i % 4 == 3) "Studio" else null, "key$i", i+1))
                if (i == 0 || i == 1) {
                    val address = if (i == 0) "+1$n" else "+14155550199"
                    addRow(arrayOf<Any?>(i+1, name, Service.GoogleMeet.mime, address, 200+i, null, null, 0, null, null, null, i+1))
                    addRow(arrayOf<Any?>(i+1, name, Service.GoogleMeet.videoMime, "tel:$address", 210+i, null, null, 0, null, null, null, i+1))
                }
                if (i == 2) {
                    addRow(arrayOf<Any?>(3, name, Service.GoogleMeet.mime, null, 202, null, null, 0,
                        "Meet", "Audio +1 (415) 555-0102", null, 3))
                    addRow(arrayOf<Any?>(3, name, Service.GoogleMeet.videoMime, "opaque", 212,
                        "tel:%2B14155550102", null, 0, null, null, null, 3))
                }
                if (i == 3) addRow(arrayOf<Any?>(4, name, MEET_EMAIL, "user@example.org", 203, null, null, 0, null, null, null, 4))
                if (i == 4) addRow(arrayOf<Any?>(5, name, Service.GoogleMeet.mime, "opaque", 204, null, null, 0, null, null, null, 5))
                if (i == 5) addRow(arrayOf<Any?>(6, name, Service.GoogleMeet.mime, "+14155550105", 205, null, null, 0, null, "+14155550199", null, 6))
                if (i in 4..5) {
                    addRow(arrayOf<Any?>(i+1, name, Service.Telegram.mime, "98765", 150+i, null, null, 0, null, null, null, 800+i))
                    addRow(arrayOf<Any?>(i+1, name, Service.Telegram.videoMime, "98765", 170+i, null, null, 0, null, null, null, 800+i))
                }
                if (i == 0) addRow(arrayOf<Any?>(i+1, name, Service.Signal.videoMime, "+1$n", 90+i, null, null, 0, null, null, null, i+1))
                if (i % 3 == 0 || i == 2) addRow(arrayOf<Any?>(i+1, name, Service.WhatsApp.videoMime, "1$n@s.whatsapp.net", 110+i, null, null, 0, null, null, null, i+1))
                if (i % 2 == 0) addRow(arrayOf<Any?>(i+1, name, Service.Signal.mime, "+1$n", 50+i, null, null, 0, null, null, null, i+1))
                if (i % 3 == 0) addRow(arrayOf<Any?>(i+1, name, Service.WhatsApp.mime, "1$n@s.whatsapp.net", 70+i, null, null, 0, null, null, null, i+1))
            }
        }
    }

    @Test fun phonePromptRunsOnceAndNeverDials() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.CALL_PHONE)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val request = Shadows.shadowOf(activity).lastRequestedPermission
                Assert.assertArrayEquals(arrayOf(Manifest.permission.CALL_PHONE), request.requestedPermissions)
                activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions,
                    intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED))
                val launched = generateSequence { Shadows.shadowOf(activity).nextStartedActivity }.toList()
                Assert.assertTrue(launched.any { it.action == "android.content.pm.action.REQUEST_PERMISSIONS" })
                Assert.assertTrue(launched.none { it.action in setOf(Intent.ACTION_DIAL, Intent.ACTION_CALL, Intent.ACTION_VIEW) })
            }
            ui.onNodeWithText("Keypad").assertIsSelected()
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { Assert.assertNull(Shadows.shadowOf(it).lastRequestedPermission) }
            ui.onNodeWithText("Keypad").assertIsSelected()
        }
    }

    @Test fun voiceIntents() {
        val person = Person("Alex", "4155550100", "+14155550100",
            mapOf(Service.Signal to 50L, Service.WhatsApp to 70L))
        for ((service, id) in person.shortcuts) {
            val intent = service.intent(person.number, person)
            Assert.assertEquals(Intent.ACTION_VIEW, intent.action)
            Assert.assertEquals(service.pkg, intent.getPackage())
            Assert.assertEquals(service.mime, intent.type)
            Assert.assertEquals("content://com.android.contacts/data/$id", intent.dataString)
        }
        val dial = Service.Mobile.intent("+14155550100", null)
        Assert.assertEquals(Intent.ACTION_DIAL, dial.action)
        Assert.assertEquals("+14155550100", dial.data?.schemeSpecificPart)
    }

    @Test fun freshLaunchRemembersMainTabOnly() {
        fun launch(check: () -> Unit) {
            ActivityScenario.launch(MainActivity::class.java).use { check() }
        }
        fun selected(title: String) = ui.onNodeWithText(title).assertIsSelected()
        fun tap(title: String) = ui.onNodeWithText(title).performClick()
        launch {
            selected("Keypad")
            tap("Contacts")
            ui.onNodeWithContentDescription("Settings").performClick()
        }
        launch {
            ui.onNode(hasText("Contacts") and isSelected()).assertExists()
            tap("Recents")
        }
        launch {
            ui.onNode(hasText("Recents") and isSelected()).assertExists()
            tap("Keypad")
            tap("5")
        }
        launch {
            selected("Keypad")
            ui.onNodeWithText("Enter a number").assertExists()
        }
    }

    private fun registerHandler(service: Service, video: Boolean, id: Long) {
        val app = RuntimeEnvironment.getApplication()
        val intent = Intent(Intent.ACTION_VIEW).setPackage(service.pkg).setDataAndType(
            ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id),
            if (video) service.videoMime else service.mime)
        registerActivity(intent, service.pkg)
    }

    private fun registerActivity(intent: Intent, pkg: String) {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(intent, ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = pkg + ".CallActivity"
                exported = true
                enabled = true
                applicationInfo = ApplicationInfo().apply { packageName = pkg; enabled = true }
            }
        })
    }

    @Test fun checksMeetWithoutLaunching() {
        val app = RuntimeEnvironment.getApplication()
        val pkg = MeetingApp.Google.pkg
        Shadows.shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply {
            packageName = pkg
            versionName = "test"
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        registerActivity(Intent(Intent.ACTION_VIEW).setPackage(pkg).setDataAndType(
            ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, 2L),
            "vnd.android.cursor.item/meet.video"), pkg)
        val report = app.meetReport()
        Assert.assertTrue(report, report.contains("meet.video — Accessible"))
        Assert.assertFalse(report.contains("12025550100"))
        Assert.assertNull(Shadows.shadowOf(app).nextStartedActivity)
    }

    @Test fun meetAlternativeFieldsAndReasons() {
        val app = RuntimeEnvironment.getApplication()
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        registerHandler(Service.GoogleMeet, false, 200)
        registerHandler(Service.GoogleMeet, true, 210)
        val directory = app.loadDirectory()
        fun contact(i: Int) = directory.lookup("415555010$i")!!
        Assert.assertEquals(202L, contact(2).shortcuts[Service.GoogleMeet])
        Assert.assertEquals(212L, contact(2).videoShortcuts[Service.GoogleMeet])
        Assert.assertEquals("Audio and video available", contact(2).meetStatus())
        Assert.assertEquals("Only email shortcuts available", contact(3).meetStatus())
        Assert.assertEquals("Meet number differs from this number", contact(1).meetStatus())
        for (i in 4..5) Assert.assertEquals("Meet shortcut has no clear phone number", contact(i).meetStatus())
        Assert.assertEquals("No Meet shortcuts on this contact", contact(6).meetStatus())
        Assert.assertEquals("4155550102", meetAddress(listOf(null, "(415) 555-0102")))
        Assert.assertNull(meetAddress(listOf("user+14155550102@example.org")))
        Assert.assertNull(meetAddress(listOf("tel:+14155550102;ext=2")))
        Assert.assertNull(Shadows.shadowOf(app).nextStartedActivity)
    }

    @Test fun meetAudioSwitchPersistsWithoutDisablingVideo() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        registerHandler(Service.GoogleMeet, false, 200)
        registerHandler(Service.GoogleMeet, true, 210)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ui.onNodeWithContentDescription("Settings").performClick()
            ui.onNodeWithText("Google Meet audio calls").performScrollTo().assertIsOn().performClick().assertIsOff()
            ui.onNodeWithText("Google Meet video calls").performScrollTo().assertIsOn()
            ui.onNodeWithContentDescription("Back").performClick()
            scenario.recreate()
            ui.onNodeWithText("Contacts").performClick()
            ui.waitUntil(20000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Alex Morgan").performClick()
            scenario.onActivity {
                Assert.assertEquals(Intent.ACTION_DIAL, Shadows.shadowOf(it).nextStartedActivity.action)
            }
            ui.onNodeWithContentDescription("Switch to video calls").performClick()
            ui.onNodeWithText("Alex Morgan").performClick()
            scenario.onActivity {
                Assert.assertEquals(Service.GoogleMeet.videoMime, Shadows.shadowOf(it).nextStartedActivity.type)
            }
        }
    }

    @Test fun disabledMeetStaysDisabledAfterUpgrade() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE)
        app.getSharedPreferences("calls", 0).edit().putBoolean("GoogleMeet", false).apply()
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.onNodeWithContentDescription("Settings").performClick()
            ui.onNodeWithText("Google Meet audio calls").performScrollTo().assertIsOff().performClick().assertIsOn()
            ui.onNodeWithText("Google Meet video calls").performScrollTo().assertIsOff()
        }
    }

    @Test fun meetDirectCallsUseMatchingPhoneRowsOnly() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        registerHandler(Service.GoogleMeet, false, 200)
        registerHandler(Service.GoogleMeet, true, 210)
        val directory = app.loadDirectory()
        Assert.assertTrue(directory.meetVideoAvailable)
        Assert.assertTrue(directory.lookup("4155550101")!!.shortcuts.isEmpty())
        Assert.assertTrue(directory.lookup("4155550101")!!.videoShortcuts.isEmpty())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ui.onNodeWithText("Contacts").performClick()
            ui.waitUntil(20000) { ui.onAllNodesWithText("Mobile  ·  Google Meet").fetchSemanticsNodes().isNotEmpty() }
            for (video in listOf(false, true)) {
                if (video) ui.onNodeWithContentDescription("Switch to video calls").performClick()
                ui.onNodeWithText("Alex Morgan").performClick()
                scenario.onActivity {
                    val handoff = Shadows.shadowOf(it).nextStartedActivity
                    Assert.assertEquals("com.google.android.apps.tachyon", handoff.getPackage())
                    Assert.assertEquals(Intent.ACTION_VIEW, handoff.action)
                    Assert.assertEquals("vnd.android.cursor.item/com.google.android.apps.tachyon.phone.meet" +
                        if (video) "" else ".audio", handoff.type)
                    Assert.assertEquals("content://com.android.contacts/data/" + if (video) "210" else "200", handoff.dataString)
                }
            }
        }
    }

    @Test fun meetingLaunchersNeverReceiveContactDetails() {
        val app = RuntimeEnvironment.getApplication()
        for (provider in MeetingApp.entries) {
            registerActivity(provider.launcher(), provider.pkg)
            Assert.assertTrue(app.openMeeting(provider))
            val launched = Shadows.shadowOf(app).nextStartedActivity
            Assert.assertEquals(provider.pkg, launched.getPackage())
            Assert.assertEquals(Intent.ACTION_MAIN, launched.action)
            Assert.assertNull(launched.data)
            Assert.assertNull(launched.extras)
        }
    }

    @Test fun meetingSettingsAndContactFallback() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        registerHandler(Service.Signal, true, 90)
        for (provider in MeetingApp.entries) registerActivity(provider.launcher(), provider.pkg)
        val create = Intent(Intent.ACTION_VIEW, Uri.parse("https://meet.google.com/new")).setPackage(MeetingApp.Google.pkg)
        registerActivity(create, MeetingApp.Google.pkg)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun tap(value: String) = ui.onNodeWithText(value).performClick()
            fun icon(value: String) = ui.onNodeWithContentDescription(value)
            fun settings() {
                icon("Settings").performClick()
                ui.onNodeWithText("Meeting service").performScrollTo().performClick()
            }
            tap("Contacts")
            ui.waitUntil(10000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
            icon("Switch to video calls").assertDoesNotExist()
            settings()
            ui.onNode(hasText("Disabled") and isSelected()).assertExists()
            scenario.capture("meeting-picker")
            tap("Google Meet")
            val fallback = "Offer meetings when direct video is unavailable"
            ui.onNodeWithText(fallback).performScrollTo().assertIsOn()
            scenario.capture("meeting-settings")
            icon("Back").performClick()
            scenario.recreate()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
            icon("Create meeting in Google Meet").assertDoesNotExist()
            icon("Switch to video calls").performClick()
            ui.onAllNodesWithText("Mobile  ·  Signal")[0].assertIsDisplayed()
            ui.onAllNodesWithText("Work  ·  Create meeting")[0].assertIsDisplayed()
            scenario.capture("meetings")
            tap("Ari Chen")
            scenario.onActivity {
                val intent = Shadows.shadowOf(it).nextStartedActivity
                Assert.assertTrue(create.filterEquals(intent))
                Assert.assertNull(intent.extras)
                Assert.assertTrue(it.getSharedPreferences("calls", 0).history().isEmpty())
            }
            tap("Alex Morgan")
            scenario.onActivity {
                Assert.assertEquals(Service.Signal.videoMime, Shadows.shadowOf(it).nextStartedActivity.type)
            }
            tap("Keypad")
            icon("Create meeting in Google Meet").assertDoesNotExist()
            tap("Recents")
            icon("Create meeting in Google Meet").performClick()
            scenario.onActivity {
                Assert.assertTrue(create.filterEquals(Shadows.shadowOf(it).nextStartedActivity))
                Assert.assertEquals(1, it.getSharedPreferences("calls", 0).history().size)
            }
            settings()
            tap("Zoom")
            ui.onNodeWithText(fallback).performScrollTo().performClick().assertIsOff()
            icon("Back").performClick()
            tap("Contacts")
            ui.onAllNodesWithText("Work  ·  No video")[0].assertIsDisplayed()
            icon("Create meeting in Zoom").performClick()
            scenario.onActivity {
                Assert.assertEquals(MeetingApp.Zoom.pkg, Shadows.shadowOf(it).nextStartedActivity.getPackage())
            }
            settings()
            tap("Disabled")
            icon("Back").performClick()
            icon("Switch to video calls").assertDoesNotExist()
            icon("Switch to audio calls").assertDoesNotExist()
        }
    }

    @Test fun telegramMatchesSyncedNumbersAndSkipsMismatches() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        Assert.assertTrue(app.loadDirectory().lookup("4155550104")!!.shortcuts.isEmpty())
        registerHandler(Service.Telegram, false, 154)
        registerHandler(Service.Telegram, true, 174)
        val directory = app.loadDirectory()
        val person = directory.lookup("4155550104")!!
        val intent = Service.Telegram.intent(person.number, person)
        Assert.assertEquals(Intent.ACTION_VIEW, intent.action)
        Assert.assertEquals("org.telegram.messenger", intent.getPackage())
        Assert.assertEquals("vnd.android.cursor.item/vnd.org.telegram.messenger.android.call", intent.type)
        Assert.assertEquals("154", intent.data?.lastPathSegment)
        val mismatch = directory.lookup("4155550105")!!
        Assert.assertTrue(mismatch.shortcuts.isEmpty() && mismatch.videoShortcuts.isEmpty())
        Assert.assertFalse(directory.videoAvailable)
    }

    @Test fun missingVideoHandlersKeepSwitchHidden() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        Assert.assertFalse(app.loadDirectory().videoAvailable)
        registerHandler(Service.Signal, true, 90)
        Assert.assertFalse(app.loadDirectory().videoAvailable)
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.onNodeWithText("Contacts").performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription("Switch to video calls").assertDoesNotExist()
            ui.onAllNodesWithText("Mobile  ·  Phone")[0].assertIsDisplayed()
        }
    }

    private fun ActivityScenario<MainActivity>.capture(name: String) {
        ui.waitForIdle()
        onActivity {
            val view = it.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File("build/screens/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    @Test fun numberOverridesPersistAndApplyToEveryTab() {
        registerHandler(Service.Signal, false, 50)
        registerHandler(Service.WhatsApp, false, 70)
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply { attachInfo(app, null) })
        fun tap(title: String) = ui.onNodeWithText(title).performClick()
        fun back() = ui.onNodeWithContentDescription("Back").performClick()
        fun openOverrides() {
            ui.onNodeWithContentDescription("Settings").performClick()
            tap("Call overrides")
            ui.waitUntil(10000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openOverrides()
            ui.onNode(hasSetTextAction()).performTextInput("Morgan")
            tap("Alex Morgan")
            tap("WhatsApp")
            scenario.capture("override-choice")
            ui.onNodeWithText("Save").performScrollTo().performClick()
            ui.onNodeWithText("Saved overrides").assertExists()
            back()
            back()
            scenario.recreate()
            tap("Contacts")
            ui.waitUntil(10000) { ui.onAllNodesWithText("Mobile  ·  WhatsApp").fetchSemanticsNodes().isNotEmpty() }
            tap("Alex Morgan")
            scenario.onActivity {
                Assert.assertEquals(Service.WhatsApp.pkg, Shadows.shadowOf(it).nextStartedActivity.getPackage())
            }
            tap("Keypad")
            "4155550100".forEach { tap(it.toString()) }
            ui.onNodeWithText("Call via WhatsApp").assertExists()
            openOverrides()
            scenario.capture("overrides")
            tap("Alex Morgan")
            tap("Phone")
            ui.onNodeWithText("Save").performScrollTo().performClick()
            back()
            back()
            ui.onNodeWithText("Open phone").assertExists()
            tap("Recents")
            tap("Alex Morgan")
            scenario.onActivity {
                Assert.assertEquals(Intent.ACTION_DIAL, Shadows.shadowOf(it).nextStartedActivity.action)
            }
            openOverrides()
            tap("Alex Morgan")
            tap("Automatic")
            ui.onNodeWithText("Remove override").performScrollTo().performClick()
            ui.onNodeWithText("Saved overrides").assertDoesNotExist()
            back()
            back()
            tap("Keypad")
            ui.onNodeWithText("Call via Signal").assertExists()
        }
    }

    @Test fun upgradeKeepsHistoryAndClearsOnlyRetiredOverrides() {
        val app = RuntimeEnvironment.getApplication()
        val calls = app.getSharedPreferences("calls", 0)
        val rules = app.getSharedPreferences("call_overrides", 0)
        calls.edit().putBoolean("phonePromptHandled", true).putBoolean("meetAudio", true)
            .putString("recent", """[["4155550101","Meet",1000,true],["4155550102","Mobile",900,false]]""").apply()
        rules.edit().putString("4155550101", "Meet").putString("4155550102", "Telegram").apply()
        ActivityScenario.launch(MainActivity::class.java).use {
            Assert.assertFalse(calls.contains("meetAudio"))
            Assert.assertFalse(rules.contains("4155550101"))
            Assert.assertEquals("Telegram", rules.getString("4155550102", null))
            calls.save(calls.history())
            Assert.assertEquals(listOf("Meet", "Phone"), calls.history().map { it.title })
            Assert.assertTrue(calls.history().first().video)
        }
    }

    @Test fun screensAndPriority() {
        registerHandler(Service.Signal, false, 50)
        registerHandler(Service.WhatsApp, false, 70)
        registerHandler(Service.Signal, true, 90)
        registerHandler(Service.WhatsApp, true, 110)
        registerHandler(Service.Telegram, true, 174)
        registerHandler(Service.Telegram, false, 154)
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Directory().apply {
            attachInfo(app, null)
        })
        val sample = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        sample.eraseColor(android.graphics.Color.WHITE)
        app.getDrawable(R.drawable.cat)!!.apply {
            setBounds(-42, -42, 186, 186)
            draw(Canvas(sample))
        }
        val bytes = java.io.ByteArrayOutputStream()
        sample.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        Shadows.shadowOf(app.contentResolver).registerInputStreamSupplier(
            Uri.parse("content://com.android.contacts/contacts/1/photo")) { bytes.toByteArray().inputStream() }
        val now = System.currentTimeMillis()
        app.getSharedPreferences("calls", 0).save(List(5) {
            Recent("415555010${it+1}", Service.values()[it % 3], now - (it+1)*720000L)
        })
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { Assert.assertNull(Shadows.shadowOf(it).lastRequestedPermission) }
            fun tap(text: String) = ui.onNodeWithText(text).performClick()
            tap("Contacts")
            ui.waitUntil(10000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(10000) { ui.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
            ui.onNodeWithText("Favorites").assertIsDisplayed()
            val favorite = ui.onNodeWithText("Cameron Lee").fetchSemanticsNode()
            val other = ui.onNodeWithText("Ari Chen").fetchSemanticsNode()
            Assert.assertTrue(favorite.boundsInRoot.top < other.boundsInRoot.top)
            ui.onAllNodesWithText("Mobile", substring = true)[0].assertIsDisplayed()
            ui.onAllNodesWithText("Work", substring = true)[0].assertIsDisplayed()
            ui.onAllNodesWithText("Studio", substring = true)[0].assertIsDisplayed()
            val initialLeft = ui.onNodeWithText("Alex Morgan").fetchSemanticsNode().boundsInRoot
            Assert.assertTrue(initialLeft.right <= favorite.boundsInRoot.left)
            ui.onAllNodesWithText("Mobile  ·  Signal")[0].assertIsDisplayed()
            ui.onAllNodesWithText("Studio  ·  WhatsApp")[0].assertIsDisplayed()
            ui.onAllNodesWithText("Work  ·  Phone")[0].assertIsDisplayed()
            fun assertFeedback(effect: Int) {
                scenario.onActivity { activity ->
                    val compose = activity.window.decorView.allViews.first { it.javaClass.simpleName == "AndroidComposeView" }
                    Assert.assertEquals(effect, Shadows.shadowOf(compose).lastHapticFeedbackPerformed())
                }
            }
            scenario.capture("grid")
            ui.onNodeWithText("Ari Chen").performTouchInput { longClick() }
            assertFeedback(HapticFeedbackConstants.LONG_PRESS)
            scenario.onActivity {
                val edit = Shadows.shadowOf(it).nextStartedActivity
                Assert.assertEquals(Intent.ACTION_EDIT, edit.action)
                Assert.assertEquals("2", edit.data?.lastPathSegment)
            }
            val handle = ui.onNodeWithContentDescription("Scroll by letter")
            val list = ui.onNode(hasScrollAction() and hasAnyDescendant(hasText("Alex Morgan")))
            list.performTouchInput {
                down(center)
                moveBy(Offset(0f, -120f))
                advanceEventTime(300)
                up()
            }
            handle.assertIsDisplayed().performTouchInput {
                down(center)
                moveBy(Offset(0f, 1f))
            }
            assertFeedback(HapticFeedbackConstants.LONG_PRESS)
            handle.performTouchInput {
                moveBy(Offset(0f, 459f))
            }
            assertFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            scenario.capture("alphabet")
            handle.performTouchInput {
                moveBy(Offset(0f, 1200f))
                up()
            }
            ui.onNodeWithText("Zoe Lake").assertIsDisplayed()
            handle.performTouchInput {
                down(center)
                moveBy(Offset(0f, -1800f))
                up()
            }
            ui.onNodeWithText("Favorites").assertIsDisplayed()
            ui.mainClock.advanceTimeBy(2600)
            handle.assertDoesNotExist()
            fun assertHandoff(service: Service, tab: String) {
                ui.onNode(hasText(tab) and isSelected()).assertExists()
                scenario.onActivity {
                    val intent = Shadows.shadowOf(it).nextStartedActivity
                    if (service == Service.Mobile) {
                        Assert.assertEquals(Intent.ACTION_DIAL, intent.action)
                        Assert.assertEquals("4155550101", intent.data?.schemeSpecificPart)
                    } else {
                        Assert.assertEquals(service.pkg, intent.getPackage())
                        Assert.assertEquals(service.mime, intent.type)
                    }
                }
            }
            ui.onNodeWithContentDescription("Settings").performClick()
            val option = "Show favorites as a grid"
            ui.onNodeWithText(option).assertIsOn().performClick().assertIsOff()
            ui.onNodeWithContentDescription("Back").performClick()
            scenario.recreate()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Alex Morgan").fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(10000) { ui.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
            val left = ui.onNodeWithText("Alex Morgan").fetchSemanticsNode().boundsInRoot
            val right = ui.onNodeWithText("Cameron Lee").fetchSemanticsNode().boundsInRoot
            Assert.assertTrue(left.bottom <= right.top)
            scenario.capture("contacts")
            ui.onNodeWithContentDescription("Settings").performClick()
            ui.onNodeWithText(option).assertIsOff().performClick().assertIsOn()
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Cameron Lee").performTouchInput { longClick() }
            assertFeedback(HapticFeedbackConstants.LONG_PRESS)
            scenario.onActivity {
                val edit = Shadows.shadowOf(it).nextStartedActivity
                Assert.assertEquals(Intent.ACTION_EDIT, edit.action)
                Assert.assertEquals("4", edit.data?.lastPathSegment)
            }
            tap("Alex Morgan")
            assertHandoff(Service.Signal, "Contacts")
            tap("Keypad")
            ui.onNodeWithText("Enter a number").assertExists()
            "4155550100".forEach { tap(it.toString()) }
            ui.onNodeWithText("Call via Signal").assertExists()
            scenario.capture("keypad")
            ui.onNodeWithContentDescription("Switch to video calls").assertDoesNotExist()
            tap("Contacts")
            ui.onNodeWithContentDescription("Switch to video calls").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp).performClick()
            tap("Keypad")
            ui.onNodeWithContentDescription("Switch to audio calls").assertDoesNotExist()
            ui.onNodeWithText("Video via Signal").assertExists()
            scenario.capture("video-keypad")
            tap("Contacts")
            ui.waitUntil(10000) { ui.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
            ui.onAllNodesWithText("Home  ·  WhatsApp")[0].assertIsDisplayed()
            scenario.capture("video")
            ui.onAllNodesWithText("Work  ·  No video")[0].assertIsDisplayed()
            tap("Ari Chen")
            scenario.onActivity { Assert.assertNull(Shadows.shadowOf(it).nextStartedActivity) }
            tap("Eli Rivera")
            scenario.onActivity {
                val action = Shadows.shadowOf(it).nextStartedActivity
                Assert.assertEquals("org.telegram.messenger", action.getPackage())
                Assert.assertEquals("vnd.android.cursor.item/vnd.org.telegram.messenger.android.call.video", action.type)
                Assert.assertEquals("174", action.data?.lastPathSegment)
            }
            tap("Alex Morgan")
            scenario.onActivity {
                val action = Shadows.shadowOf(it).nextStartedActivity
                Assert.assertEquals("vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.videocall", action.type)
                Assert.assertEquals("90", action.data?.lastPathSegment)
            }
            tap("Cameron Lee")
            scenario.onActivity {
                val action = Shadows.shadowOf(it).nextStartedActivity
                Assert.assertEquals("vnd.android.cursor.item/vnd.com.whatsapp.video.call", action.type)
                Assert.assertEquals("113", action.data?.lastPathSegment)
                Assert.assertTrue(it.getSharedPreferences("calls", 0).history().first().video)
            }
            ui.onNodeWithContentDescription("Switch to audio calls").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp).performClick()
            tap("Keypad")
            ui.onNodeWithContentDescription("Settings").performClick()
            tap("Dark")
            scenario.capture("settings")
            ui.onNodeWithText(option).assertIsOn().performClick().assertIsOff()
            tap("Signal")
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Call via WhatsApp").assertExists()
            scenario.capture("dark")
            tap("Recents")
            ui.onAllNodesWithText("Alex Morgan")[0].performClick()
            assertHandoff(Service.WhatsApp, "Recents")
            tap("Keypad")
            ui.onNodeWithContentDescription("Settings").performClick()
            tap("WhatsApp")
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Open phone").assertExists()
            tap("Recents")
            ui.waitUntil(10000) { ui.onAllNodesWithText("Ari Chen").fetchSemanticsNodes().isNotEmpty() }
            scenario.capture("recents")
            ui.onAllNodesWithText("Ari Chen")[0].performClick()
            assertHandoff(Service.Mobile, "Recents")
            tap("Contacts")
            tap("Eli Rivera")
            assertHandoff(Service.Telegram, "Contacts")
        }
    }
}
