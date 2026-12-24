package com.example.add1.server

import com.example.add1.shared.DoctorSignup
import com.example.add1.shared.PatientSignup
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import java.net.Inet4Address
import java.net.NetworkInterface

private const val DEMO_PASSWORD = "demo1234"

/** Options: --port=7000  --db=add-pharmacy.db  --demo (adds sample accounts) */
fun main(args: Array<String>) {
    fun option(name: String) = args.firstOrNull { it.startsWith("--$name=") }?.substringAfter("=")
    val port = option("port")?.toInt() ?: 7000
    val clinic = Clinic(Database(option("db") ?: "add-pharmacy.db"))
    val demo = "--demo" in args
    if (demo) addDemoAccounts(clinic)

    println(
        buildString {
            appendLine()
            appendLine("ADD server")
            appendLine("  Server address to enter in the app:")
            localAddresses().forEach { appendLine("    http://$it:$port") }
            appendLine("    http://10.0.2.2:$port   (Android emulator on this computer)")
            appendLine("  Kiosk screen:            http://localhost:$port/kiosk")
            appendLine("  Kiosk key:               ${clinic.kioskKey}")
            appendLine("  Clinic code for doctors: ${clinic.clinicCode}")
            if (demo) {
                appendLine("  Demo patient:            phone 9000000001, password $DEMO_PASSWORD")
                appendLine("  Demo doctors:            registration DEMO-1 to DEMO-4, password $DEMO_PASSWORD")
            }
        },
    )
    embeddedServer(CIO, port = port) { pharmacy(clinic) }.start(wait = true)
}

fun addDemoAccounts(clinic: Clinic) {
    if (clinic.doctors().any()) return
    listOf(
        "Asha Rao" to "General physician",
        "Vikram Shah" to "Dermatologist",
        "Meera Iyer" to "Paediatrician",
        "Arjun Nair" to "Cardiologist",
    ).forEachIndexed { index, (name, specialization) ->
        clinic.signUp(DoctorSignup(name, "DEMO-${index + 1}", specialization, clinic.clinicCode, DEMO_PASSWORD))
    }
    clinic.signUp(PatientSignup("Demo Patient", "9000000001", DEMO_PASSWORD))
}

private fun localAddresses(): List<String> =
    NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.asSequence() }
        .filterIsInstance<Inet4Address>()
        .map { it.hostAddress }
        .toList()
