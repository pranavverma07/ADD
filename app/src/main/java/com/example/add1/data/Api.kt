package com.example.add1.data

import com.example.add1.shared.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/** A failure with a message that can be shown to the user as it is. */
class ApiException(message: String) : Exception(message)

/** Every request the app makes. Each function either returns its result or throws [ApiException]. */
class Api(private val store: SessionStore) {
    private val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 15_000
        }
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }

    // accounts
    suspend fun signUp(form: PatientSignup): Session = post("patient/signup", form)
    suspend fun signUp(form: DoctorSignup): Session = post("doctor/signup", form)
    suspend fun signIn(role: Role, form: Login): Session = post("${role.name.lowercase()}/login", form)
    suspend fun signOut(token: String) {
        send("logout", HttpMethod.Post, token)
    }

    // both roles
    suspend fun medicines(): List<Medicine> = get("medicines")
    suspend fun appointments(): List<Appointment> = get("appointments")
    suspend fun cancelAppointment(id: Int): Appointment = post("appointments/$id/cancel")
    suspend fun prescriptions(): List<Prescription> = get("prescriptions")
    suspend fun notifications(): List<Notification> = get("notifications")
    suspend fun markRead(upTo: Int): List<Notification> = post("notifications/read", ReadNotifications(upTo))

    // patients
    suspend fun doctors(): List<Doctor> = get("doctors")
    suspend fun slots(doctorId: Int): List<DaySlots> = get("doctors/$doctorId/slots")
    suspend fun book(form: BookAppointment): Appointment = post("appointments", form)
    suspend fun orders(): List<Order> = get("orders")
    suspend fun order(form: NewOrder): Order = post("orders", form)
    suspend fun cancelOrder(id: Int): Order = post("orders/$id/cancel")

    // doctors
    suspend fun completeAppointment(id: Int): Appointment = post("appointments/$id/complete")
    suspend fun patient(code: String): PatientSummary = get("patients/${code.encodeURLPathPart()}")
    suspend fun prescribe(form: NewPrescription): Prescription = post("prescriptions", form)

    /** Makes sure an ADD server really answers at [url] before the app starts using it. */
    suspend fun checkServer(url: String) {
        val answer = connecting(url) { http.request("$url/health").bodyAsText() }
        if (!answer.startsWith("ADD server")) throw ApiException("Something answered at $url, but it is not the ADD server.")
    }

    private suspend inline fun <reified T> get(path: String): T = read(send(path, HttpMethod.Get, token()))

    private suspend inline fun <reified T> post(path: String): T = read(send(path, HttpMethod.Post, token()))

    private suspend inline fun <reified B : Any, reified T> post(path: String, body: B): T =
        read(
            send(path, HttpMethod.Post, token()) {
                contentType(ContentType.Application.Json)
                setBody(body)
            },
        )

    private fun token(): String? = store.session.value?.token

    private suspend fun send(
        path: String,
        method: HttpMethod,
        token: String?,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        val response = connecting(store.serverUrl) {
            http.request("${store.serverUrl}/api/$path") {
                this.method = method
                if (token != null) header("Authorization", "Bearer $token")
                configure()
            }
        }
        if (response.status.isSuccess()) return response
        // The session has expired or was ended: go back to the sign-in screen.
        if (response.status.value == 401 && token != null && token == token()) store.signOut()
        val message = runCatching { response.body<ApiError>().error }.getOrNull()
        throw ApiException(message ?: "The server answered with an error (${response.status.value}).")
    }

    private suspend inline fun <reified T> read(response: HttpResponse): T =
        try {
            response.body()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("The app could not read the server's answer. Check that both are up to date.")
        }

    private suspend inline fun <T> connecting(url: String, request: () -> T): T =
        try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("Can't reach the server at $url. Check your Wi-Fi and the server address.")
        }
}
