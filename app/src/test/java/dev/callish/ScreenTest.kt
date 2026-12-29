package dev.callish

import android.Manifest
import android.content.*
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.ui.test.*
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
                "Jamie Brooks", "Maya Patel", "Noah Bell", "Sam Jones").forEachIndexed { i, name ->
                val n = "415555010$i"
                addRow(arrayOf<Any?>(i+1, name, Phone.CONTENT_ITEM_TYPE, n, i+1, "+1$n",
                    if (i == 0) "content://com.android.contacts/contacts/1/photo" else null,
                    if (i == 0 || i == 3) 1 else 0))
                if (i % 2 == 0) addRow(arrayOf<Any?>(i+1, name, Service.Signal.mime, "+1$n", 50+i, null, null, 0))
                if (i % 3 == 0) addRow(arrayOf<Any?>(i+1, name, Service.WhatsApp.mime, "1$n@s.whatsapp.net", 70+i, null, null, 0))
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

    @Test fun screensAndPriority() {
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
            capture("contacts")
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
            tap("Alex Morgan")
            assertHandoff(Service.Signal, "Contacts")
            tap("Keypad")
            ui.onNodeWithText("Enter a number").assertExists()
            "4155550100".forEach { tap(it.toString()) }
            ui.onNodeWithText("Call via Signal").assertExists()
            capture("keypad")
            ui.onNodeWithContentDescription("Settings").performClick()
            tap("Dark")
            capture("settings")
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
