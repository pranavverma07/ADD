package com.example.add1.server

import com.example.add1.shared.*
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ServerTest {
    @Test
    fun `the web layer checks who is asking`() = testApplication {
        val clinic = Clinic(Database(":memory:"))
        application { pharmacy(clinic) }
        val client = createClient { install(ContentNegotiation) { json() } }

        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/orders").status)
        val signup = client.post("/api/patient/signup") {
            contentType(ContentType.Application.Json)
            setBody(PatientSignup("Ravi Kumar", "9876543210", "password1"))
        }
        val session: Session = signup.body()
        val orders = client.get("/api/orders") { header("Authorization", "Bearer ${session.token}") }
        assertEquals("[]", orders.bodyAsText())

        val broken = client.post("/api/patient/login") {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        assertEquals(HttpStatusCode.BadRequest, broken.status)

        suspend fun kiosk(key: String) = client.post("/api/kiosk/lookup") {
            header("X-Kiosk-Key", key)
            contentType(ContentType.Application.Json)
            setBody(KioskCode("NOPE"))
        }
        assertEquals(HttpStatusCode.Unauthorized, kiosk("wrong").status)
        assertEquals("We don't know this code. Check it and try again.", kiosk(clinic.kioskKey).body<ApiError>().error)

        assertTrue("Collect your medicines" in client.get("/kiosk").bodyAsText())
    }
}
