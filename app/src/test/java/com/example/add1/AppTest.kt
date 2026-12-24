package com.example.add1

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.add1.data.NotificationWorker
import com.example.add1.server.Clinic
import com.example.add1.server.Database
import com.example.add1.server.addDemoAccounts
import com.example.add1.server.pharmacy
import com.example.add1.shared.Food
import com.example.add1.shared.Login
import com.example.add1.shared.NewPrescription
import com.example.add1.shared.NewPrescriptionItem
import com.example.add1.shared.Role
import com.example.add1.ui.day
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Uses the app like a person would: real screens, real network calls, and the real server with an
 * empty database. To also save a picture of every step, for slides or a report:
 *
 *     ./gradlew :app:testDebugUnitTest -Pscreenshots=/some/folder
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w393dp-h851dp-xhdpi")
class AppTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var clinic: Clinic
    private lateinit var server: ApplicationEngine
    private lateinit var activity: ActivityScenario<MainActivity>
    private var port = 0
    private var pictures = 0

    @Before
    fun start() {
        clinic = Clinic(Database(":memory:"))
        addDemoAccounts(clinic)
        server = embeddedServer(CIO, port = 0) { pharmacy(clinic) }.start()
        port = runBlocking { server.resolvedConnectors().first().port }
        val app = ApplicationProvider.getApplicationContext<Application>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        activity = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun stop() {
        activity.close()
        server.stop(0, 0)
    }

    @Test
    fun `from booking a doctor to collecting at the kiosk`() {
        connect()

        // A new patient signs up and books a visit.
        tap("I'm a patient")
        tap("Create a new account")
        type("Full name", "Ravi Kumar")
        type("Mobile number", "9876543210")
        type("Password", "password1")
        type("Repeat password", "password2")
        tap("Create account", last = true)
        see("The two passwords are not the same.")
        picture("sign-up")
        replace("Repeat password", "password1")
        tap("Create account", last = true)
        see("Hello, Ravi")
        tap("See a doctor")
        see("Dr. Asha Rao")
        picture("doctors")
        tap("Dr. Asha Rao")
        find(hasText("Choose a time")).assertIsNotEnabled()
        tap("10:30 AM", chooseLastDay = true)
        type("For example: fever for two days", "Fever and sore throat")
        picture("booking")
        tap("Book ", part = true)
        see("Booked")
        picture("visits")
        signOut(fromHome = true)

        // The doctor sees the visit and writes a prescription.
        signIn("I'm a doctor", "Registration number", "demo-1")
        see("Fever and sore throat")
        picture("doctor-visits")
        tap("Write prescription")
        type("Diagnosis", "Throat infection")
        addMedicine("azithro", "Azithral 500 mg")
        addMedicine("dolo", "Dolo 650 mg")
        addMedicine("saridon", "Saridon")
        see("Dolo 650 mg and Saridon both contain paracetamol.")
        picture("prescribe")
        find(hasText("Remove"), last = true).performClick()
        tap("Send prescription")
        see("Azithral 500 mg\n1 morning, 1 night, after food, for 5 days", part = true)
        picture("prescribe-confirm")
        tap("Send")
        see("No visits booked. You get a notification when a patient books one.")
        signOut()

        // The patient gets a phone notification, orders, and gets a QR code.
        signIn("I'm a patient", "Mobile number or patient ID", "+91 98765 43210")
        see("Your prescription is ready")
        assertEquals(listOf("Your prescription is ready"), phoneNotifications())
        picture("home-prescription")
        tap("See prescription")
        see("1 morning, 1 night, after food")
        picture("prescription")
        tap("Order for ₹295")
        picture("payment")
        tap("Pay ₹295")
        see("Scan this at the kiosk")
        val patient = clinic.userFor(clinic.signIn(Role.PATIENT, Login("9876543210", "password1")).token)!!
        val code = clinic.orders(patient).single().pickupCode
        see(code.chunked(4).joinToString("-"))
        assertEquals(code, scan())
        picture("qr-code")

        // The kiosk hands out the medicines while the app is open.
        clinic.kioskDispense(code)
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS)
        see("You collected this order")
        picture("collected")
        tapIcon("Back")
        see("Hello, Ravi")
        tapIcon("Notifications, 2 unread")
        see("Medicines collected")
        picture("notifications")
    }

    @Test
    fun `buying everyday medicines`() {
        connect()
        signIn("I'm a patient", "Mobile number or patient ID", "9000000001", wrongPasswordFirst = true)
        see("What do you need?")
        picture("home-empty")
        tap("Medicines")
        see("Pack of 10 tablets")
        type("Search by name or problem", "fever")
        tap("Add to cart")
        see("View cart: 1 pack, ₹31")
        tapIcon("More packs of Dolo 650 mg")
        see("View cart: 2 packs, ₹62")
        picture("medicines")
        replace("Search by name or problem", "bacterial")
        see("Needs a prescription")
        picture("medicines-prescription-only")
        tap("View cart", part = true)
        see("This is the most you can buy without a prescription.")
        picture("cart")
        tap("Go to payment")
        tap("Card")
        tap("Pay ₹62")
        see("Scan this at the kiosk")

        // Turning the phone keeps the screen, and cancelling stops the code.
        activity.recreate()
        see("Scan this at the kiosk")
        tap("Cancel order")
        find(hasText("Cancel order"), last = true).performClick()
        see("This order was cancelled")
    }

    @Test
    fun `an unreachable server is explained`() {
        server.stop(0, 0)
        tap("Server address")
        replace("Address", "127.0.0.1:$port")
        tap("Save")
        see("Can't reach the server at http://127.0.0.1:$port. Check your Wi-Fi and the server address.")
    }

    @Test
    fun `a prescription reaches a closed app, and tapping the notification opens it`() {
        activity.close()
        val app = ApplicationProvider.getApplicationContext<AddApp>()
        app.store.serverUrl = "http://127.0.0.1:$port"
        val session = clinic.signIn(Role.PATIENT, Login("9000000001", "demo1234"))
        app.signedIn(session)
        val doctor = clinic.userFor(clinic.signIn(Role.DOCTOR, Login("DEMO-2", "demo1234")).token)!!
        val dose = NewPrescriptionItem(12, morning = 0, afternoon = 0, night = 1, days = 10, food = Food.ANY)
        clinic.prescribe(doctor, NewPrescription(null, session.profile.code, "Hay fever", "", listOf(dose)))

        runBlocking { TestListenableWorkerBuilder<NotificationWorker>(app).build().doWork() }
        assertEquals(listOf("Your prescription is ready"), phoneNotifications())
        // Checking again must not show the same notification a second time.
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val tapped = shadowOf(shadowOf(manager).allNotifications.single().contentIntent).savedIntent
        manager.cancelAll()
        runBlocking { TestListenableWorkerBuilder<NotificationWorker>(app).build().doWork() }
        assertEquals(emptyList<String>(), phoneNotifications())

        activity = ActivityScenario.launch(tapped)
        see("Hay fever")
        see("Order for ₹270")
    }

    // ---------- steps ----------

    private fun connect() {
        picture("welcome")
        tap("Server address")
        replace("Address", "127.0.0.1:$port")
        tap("Save")
        see("I'm a patient")
    }

    private fun signIn(role: String, loginLabel: String, login: String, wrongPasswordFirst: Boolean = false) {
        tap(role)
        type(loginLabel, login)
        val password = if (login.startsWith("+91")) "password1" else "demo1234"
        if (wrongPasswordFirst) {
            type("Password", "not-this-one")
            tap("Sign in", last = true)
            see("Wrong phone number, patient ID or password.")
            replace("Password", password)
        } else {
            type("Password", password)
        }
        tap("Sign in", last = true)
    }

    private fun signOut(fromHome: Boolean = false) {
        if (fromHome) tap("Home")
        tapIcon("Profile")
        tap("Sign out")
        find(hasText("Sign out"), last = true).performClick()
        see("I'm a patient")
    }

    private fun addMedicine(search: String, name: String) {
        tap("Add medicine")
        type("Search by name, ingredient or problem", search)
        tap(name)
        see("Send prescription")
        tapIcon("More morning for $name")
        tapIcon("More night for $name")
    }

    private fun phoneNotifications(): List<String> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager).allNotifications.map { it.extras.getString("android.title")!! }
    }

    // ---------- finding things on the screen ----------

    /** Waits for the server if needed, and scrolls if the thing is further down a list. */
    private fun find(matcher: SemanticsMatcher, last: Boolean = false): SemanticsNodeInteraction {
        val found = {
            val shown = { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
            shown() || compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices.any { index ->
                runCatching { compose.onAllNodes(hasScrollToNodeAction())[index].performScrollToNode(matcher) }.isSuccess
            } && shown()
        }
        try {
            compose.waitUntil(10_000, found)
        } catch (e: ComposeTimeoutException) {
            picture("not-found")
            throw AssertionError("Not on the screen: ${matcher.description}", e)
        }
        val nodes = compose.onAllNodes(matcher)
        val node = nodes[if (last) nodes.fetchSemanticsNodes().lastIndex else 0]
        runCatching { node.performScrollTo() }
        return node
    }

    private fun see(text: String, part: Boolean = false) {
        find(hasText(text, substring = part))
    }

    private fun tap(text: String, last: Boolean = false, part: Boolean = false, chooseLastDay: Boolean = false) {
        if (chooseLastDay) {
            // Today's times may be over when this test runs, but the last day is always free.
            val date = clinic.slots(clinic.doctors().first().id).last().date
            find(hasText(day(date))).performClick()
        }
        find(hasText(text, substring = part), last).performClick()
    }

    private fun tapIcon(description: String) {
        find(hasContentDescription(description)).performClick()
    }

    private fun type(label: String, text: String) {
        find(hasText(label) and hasSetTextAction()).performTextInput(text)
    }

    private fun replace(label: String, text: String) {
        find(hasText(label) and hasSetTextAction()).performTextClearance()
        type(label, text)
    }

    private fun picture(name: String) {
        val folder = System.getProperty("screenshots")?.let(::File) ?: return
        folder.mkdirs()
        File(folder, "%02d-%s.png".format(++pictures, name)).outputStream().use {
            screen().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun screen(): Bitmap {
        compose.waitForIdle()
        lateinit var image: Bitmap
        activity.onActivity {
            val main = it.window.decorView
            image = Bitmap.createBitmap(main.width, main.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            WindowInspector.getGlobalWindowViews().forEach { root ->
                if (root !== main) canvas.drawColor(0x66000000)
                canvas.save()
                canvas.translate((main.width - root.width) / 2f, (main.height - root.height) / 2f)
                root.draw(canvas)
                canvas.restore()
            }
        }
        return image
    }

    /** Reads the QR code off the screen, like the camera of a kiosk. */
    private fun scan(): String {
        val image = screen()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val light = RGBLuminanceSource(image.width, image.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(light))).text
    }
}
