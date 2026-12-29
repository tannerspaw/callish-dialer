package dev.callish

import android.Manifest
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
                    }, if (i % 4 == 3) "Studio" else null, "key$i"))
                if (i == 0) addRow(arrayOf<Any?>(i+1, name, Service.Signal.videoMime, "+1$n", 90+i, null, null, 0, null, null, null))
                if (i % 3 == 0 || i == 2) addRow(arrayOf<Any?>(i+1, name, Service.WhatsApp.videoMime, "1$n@s.whatsapp.net", 110+i, null, null, 0, null, null, null))
                if (i % 2 == 0) addRow(arrayOf<Any?>(i+1, name, Service.Signal.mime, "+1$n", 50+i, null, null, 0, null, null, null))
                if (i % 3 == 0) addRow(arrayOf<Any?>(i+1, name, Service.WhatsApp.mime, "1$n@s.whatsapp.net", 70+i, null, null, 0, null, null, null))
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
        Shadows.shadowOf(app.packageManager).addResolveInfoForIntent(intent, ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                packageName = service.pkg
                name = service.pkg + ".CallActivity"
                exported = true
                enabled = true
                applicationInfo = ApplicationInfo().apply { packageName = service.pkg; enabled = true }
            }
        })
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

    @Test fun screensAndPriority() {
        registerHandler(Service.Signal, false, 50)
        registerHandler(Service.WhatsApp, false, 70)
        registerHandler(Service.Signal, true, 90)
        registerHandler(Service.WhatsApp, true, 110)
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
            fun capture(name: String) {
                ui.waitForIdle()
                scenario.onActivity {
                    val view = it.window.decorView
                    val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                    view.draw(Canvas(bmp))
                    File("build/screens/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }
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
            capture("grid")
            ui.onNodeWithText("Ari Chen").performTouchInput { longClick() }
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
                moveBy(Offset(0f, 460f))
            }
            capture("alphabet")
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
            capture("contacts")
            ui.onNodeWithContentDescription("Settings").performClick()
            ui.onNodeWithText(option).assertIsOff().performClick().assertIsOn()
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Cameron Lee").performTouchInput { longClick() }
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
            capture("keypad")
            ui.onNodeWithContentDescription("Switch to video calls").assertDoesNotExist()
            tap("Contacts")
            ui.onNodeWithContentDescription("Switch to video calls").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp).performClick()
            tap("Keypad")
            ui.onNodeWithContentDescription("Switch to audio calls").assertDoesNotExist()
            ui.onNodeWithText("Video via Signal").assertExists()
            capture("video-keypad")
            tap("Contacts")
            ui.waitUntil(10000) { ui.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
            ui.onAllNodesWithText("Home  ·  WhatsApp")[0].assertIsDisplayed()
            ui.onAllNodesWithText("Work  ·  No video")[0].assertIsDisplayed()
            capture("video")
            tap("Ari Chen")
            scenario.onActivity { Assert.assertNull(Shadows.shadowOf(it).nextStartedActivity) }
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
            capture("settings")
            ui.onNodeWithText(option).assertIsOn().performClick().assertIsOff()
            tap("Signal")
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Call via WhatsApp").assertExists()
            capture("dark")
            tap("Recents")
            ui.onAllNodesWithText("Alex Morgan")[0].performClick()
            assertHandoff(Service.WhatsApp, "Recents")
            tap("Keypad")
            ui.onNodeWithContentDescription("Settings").performClick()
            tap("WhatsApp")
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Open phone").assertExists()
            tap("Recents")
            ui.waitUntil(10000) { ui.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
            capture("recents")
            tap("Ari Chen")
            assertHandoff(Service.Mobile, "Recents")
        }
    }
}
