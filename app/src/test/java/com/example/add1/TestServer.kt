package com.example.add1

import com.example.add1.server.Clinic
import com.example.add1.server.Database
import com.example.add1.server.addDemoAccounts
import com.example.add1.server.pharmacy
import com.example.add1.shared.KioskCode
import com.example.add1.shared.KioskOrder
import com.example.add1.shared.Login
import com.example.add1.shared.NewPrescription
import com.example.add1.shared.Order
import com.example.add1.shared.Prescription
import com.example.add1.shared.Role
import com.example.add1.shared.Session
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** The server behind [AppTest], and what other people do there: the doctor, and the kiosk. */
class TestServer(val url: String, private val kioskKey: String, val stop: () -> Unit) {

    fun signIn(role: Role, login: String, password: String): Session =
        call("${role.name.lowercase()}/login", Json.encodeToString(Login(login, password)))

    fun orders(who: Session): List<Order> = call("orders", null, "Authorization" to "Bearer ${who.token}")

    fun prescribe(doctor: Session, form: NewPrescription): Prescription =
        call("prescriptions", Json.encodeToString(form), "Authorization" to "Bearer ${doctor.token}")

    fun dispense(code: String): KioskOrder = call("kiosk/dispense", Json.encodeToString(KioskCode(code)), "X-Kiosk-Key" to kioskKey)

    private inline fun <reified T> call(path: String, body: String?, vararg headers: Pair<String, String>): T {
        val connection = URL("$url/api/$path").openConnection() as HttpURLConnection
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        check(connection.responseCode == 200) { "$path: ${connection.responseCode} ${connection.errorStream?.reader()?.readText()}" }
        return Json.decodeFromString(connection.inputStream.reader().readText())
    }

    companion object {
        /** The backend given with -Pbackend and -PkioskKey, or a new server with an empty database. */
        fun start(): TestServer {
            System.getProperty("backend")?.let { return TestServer(it, System.getProperty("kioskKey"), stop = {}) }
            val clinic = Clinic(Database(":memory:"))
            addDemoAccounts(clinic)
            val engine = embeddedServer(CIO, port = 0) { pharmacy(clinic) }.start()
            val port = runBlocking { engine.resolvedConnectors().first().port }
            return TestServer("http://127.0.0.1:$port", clinic.kioskKey, stop = { engine.stop(0, 0) })
        }
    }
}
