package com.example.add1.server

import com.example.add1.shared.*
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.http.content.staticResources
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** The web address of every action. The actions themselves are in [Clinic]. */
fun Application.pharmacy(clinic: Clinic) {
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    install(StatusPages) {
        exception<Problem> { call, problem ->
            call.respond(HttpStatusCode.fromValue(problem.status), ApiError(problem.message!!))
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("The server could not read that request."))
        }
        exception<Throwable> { call, error ->
            if (error is CancellationException) throw error
            call.application.log.error("Request failed", error)
            call.respond(HttpStatusCode.InternalServerError, ApiError("Something went wrong on the server. Please try again."))
        }
    }

    routing {
        get("/") { call.respondRedirect("/kiosk") }
        get("/health") { call.respondText("ADD server is running", ContentType.Text.Plain) }
        staticResources("/kiosk", "kiosk")

        route("/api") {
            post("/patient/signup") { call.receive<PatientSignup>().let { call.reply { clinic.signUp(it) } } }
            post("/patient/login") { call.receive<Login>().let { call.reply { clinic.signIn(Role.PATIENT, it) } } }
            post("/doctor/signup") { call.receive<DoctorSignup>().let { call.reply { clinic.signUp(it) } } }
            post("/doctor/login") { call.receive<Login>().let { call.reply { clinic.signIn(Role.DOCTOR, it) } } }
            post("/logout") {
                call.token()?.let { token -> withContext(Dispatchers.IO) { clinic.signOut(token) } }
                call.respond(HttpStatusCode.NoContent)
            }

            get("/me") { call.asUser(clinic) { clinic.profile(it) } }
            get("/medicines") { call.asUser(clinic) { clinic.medicines() } }

            get("/doctors") { call.asUser(clinic) { clinic.doctors() } }
            get("/doctors/{id}/slots") { call.asUser(clinic) { clinic.slots(call.id()) } }
            get("/appointments") { call.asUser(clinic) { clinic.appointments(it) } }
            post("/appointments") { call.receive<BookAppointment>().let { form -> call.asUser(clinic) { clinic.book(it, form) } } }
            post("/appointments/{id}/cancel") { call.asUser(clinic) { clinic.cancelAppointment(it, call.id()) } }
            post("/appointments/{id}/complete") { call.asUser(clinic) { clinic.completeAppointment(it, call.id()) } }

            get("/patients/{code}") { call.asUser(clinic) { clinic.patient(it, call.parameters["code"]!!) } }
            get("/prescriptions") { call.asUser(clinic) { clinic.prescriptions(it) } }
            post("/prescriptions") { call.receive<NewPrescription>().let { form -> call.asUser(clinic) { clinic.prescribe(it, form) } } }

            get("/orders") { call.asUser(clinic) { clinic.orders(it) } }
            post("/orders") { call.receive<NewOrder>().let { form -> call.asUser(clinic) { clinic.order(it, form) } } }
            post("/orders/{id}/cancel") { call.asUser(clinic) { clinic.cancelOrder(it, call.id()) } }

            get("/notifications") { call.asUser(clinic) { clinic.notifications(it) } }
            post("/notifications/read") {
                val upTo = call.receive<ReadNotifications>().upTo
                call.asUser(clinic) { clinic.markRead(it, upTo); clinic.notifications(it) }
            }

            post("/kiosk/lookup") { call.receive<KioskCode>().let { call.asKiosk(clinic) { clinic.kioskLookup(it.code) } } }
            post("/kiosk/dispense") { call.receive<KioskCode>().let { call.asKiosk(clinic) { clinic.kioskDispense(it.code) } } }
        }
    }
}

/** Database work and password hashing block, so they run away from the threads that serve requests. */
private suspend inline fun <reified T : Any> ApplicationCall.reply(crossinline action: () -> T) =
    respond(withContext(Dispatchers.IO) { action() })

private suspend inline fun <reified T : Any> ApplicationCall.asUser(clinic: Clinic, crossinline action: (User) -> T) =
    reply { action(token()?.let(clinic::userFor) ?: throw Problem(401, "Please sign in again.")) }

private suspend inline fun <reified T : Any> ApplicationCall.asKiosk(clinic: Clinic, crossinline action: () -> T) =
    reply { if (clinic.isKiosk(request.headers["X-Kiosk-Key"])) action() else throw Problem(401, "Wrong kiosk key.") }

private fun ApplicationCall.token(): String? =
    request.headers["Authorization"]?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() }

private fun ApplicationCall.id(): Int = parameters["id"]?.toIntOrNull() ?: throw Problem(404, "Not found.")
