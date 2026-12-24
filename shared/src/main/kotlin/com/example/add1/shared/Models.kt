package com.example.add1.shared

import kotlinx.serialization.Serializable

/*
 * Dates and times travel as ISO strings in the clinic's (server's) time zone:
 *   date       "2026-01-31"
 *   date-time  "2026-01-31T10:30"
 * Money is always whole rupees.
 */

@Serializable
enum class Role { PATIENT, DOCTOR }

// ---------- accounts ----------

@Serializable
data class PatientSignup(val name: String, val phone: String, val password: String)

@Serializable
data class DoctorSignup(
    val name: String,
    val registrationNumber: String,
    val specialization: String,
    /** Handed out by the clinic, so that a stranger cannot register as a doctor and prescribe. */
    val clinicCode: String,
    val password: String,
)

/** [login] is a phone number or patient ID for patients, and a registration number for doctors. */
@Serializable
data class Login(val login: String, val password: String)

@Serializable
data class Session(val token: String, val profile: Profile)

@Serializable
data class Profile(
    val role: Role,
    val name: String,
    /** Patient ID for patients, registration number for doctors. */
    val code: String,
    val phone: String = "",
    val specialization: String = "",
)

@Serializable
data class ApiError(val error: String)

// ---------- medicines ----------

@Serializable
data class Medicine(
    val id: Int,
    val name: String,
    val strength: String,
    val category: String,
    val uses: String,
    /** Active ingredients. Used to warn about taking the same drug twice under two brand names. */
    val ingredients: List<String>,
    /** "tablet", "capsule", "sachet" or "lozenge". */
    val unit: String,
    val unitsPerPack: Int,
    val price: Int,
    val prescriptionOnly: Boolean,
    /** Most packs that can be bought in one order without a prescription. */
    val maxPacks: Int,
    val stock: Int,
) {
    val title: String get() = "$name $strength".trim()
    val packLabel: String get() = if (unitsPerPack == 1) "1 $unit" else "Pack of $unitsPerPack ${unit}s"
}

// ---------- appointments ----------

@Serializable
data class Doctor(val id: Int, val name: String, val specialization: String)

@Serializable
data class DaySlots(val date: String, val times: List<String>)

@Serializable
enum class AppointmentStatus { BOOKED, COMPLETED, CANCELLED }

@Serializable
data class BookAppointment(val doctorId: Int, val start: String, val reason: String)

@Serializable
data class Appointment(
    val id: Int,
    val doctorName: String,
    val specialization: String,
    val patientName: String,
    val patientCode: String,
    val start: String,
    val reason: String,
    val status: AppointmentStatus,
    val prescriptionId: Int? = null,
)

// ---------- prescriptions ----------

@Serializable
enum class Food(val label: String) {
    AFTER("After food"),
    BEFORE("Before food"),
    ANY("With or without food"),
}

@Serializable
data class NewPrescriptionItem(
    val medicineId: Int,
    val morning: Int,
    val afternoon: Int,
    val night: Int,
    val days: Int,
    val food: Food,
) {
    val unitsNeeded: Int get() = (morning + afternoon + night) * days
}

/** Whole packs needed to cover [units], because the kiosk hands out sealed packs. */
fun packsFor(units: Int, unitsPerPack: Int): Int = (units + unitsPerPack - 1) / unitsPerPack

/** Exactly one of [appointmentId] and [patientCode] (a walk-in patient) must be set. */
@Serializable
data class NewPrescription(
    val appointmentId: Int? = null,
    val patientCode: String? = null,
    val diagnosis: String,
    val advice: String,
    val items: List<NewPrescriptionItem>,
)

@Serializable
data class PrescriptionItem(
    val medicine: Medicine,
    val morning: Int,
    val afternoon: Int,
    val night: Int,
    val days: Int,
    val food: Food,
    val packs: Int,
)

@Serializable
enum class PrescriptionStatus { ACTIVE, ORDERED, COLLECTED, EXPIRED }

@Serializable
data class Prescription(
    val id: Int,
    val doctorName: String,
    val specialization: String,
    val patientName: String,
    val patientCode: String,
    val diagnosis: String,
    val advice: String,
    val issuedAt: String,
    val validUntil: String,
    val status: PrescriptionStatus,
    val items: List<PrescriptionItem>,
    val orderId: Int? = null,
) {
    val total: Int get() = items.sumOf { it.packs * it.medicine.price }
}

/** What a doctor sees before prescribing. [history] stays empty until the two have an appointment. */
@Serializable
data class PatientSummary(val name: String, val code: String, val history: List<Prescription>)

// ---------- orders ----------

@Serializable
data class CartLine(val medicineId: Int, val packs: Int)

@Serializable
enum class PaymentMethod(val label: String) { UPI("UPI"), CARD("Card") }

/** Either [items] (no prescription needed) or [prescriptionId] (everything on that prescription). */
@Serializable
data class NewOrder(
    /** Made up by the app once per checkout. Sending the same one again returns the first order. */
    val requestId: String,
    val items: List<CartLine> = emptyList(),
    val prescriptionId: Int? = null,
    val payment: PaymentMethod,
)

@Serializable
enum class OrderStatus { READY, COLLECTED, CANCELLED }

@Serializable
data class OrderItem(val name: String, val packLabel: String, val packs: Int, val price: Int)

@Serializable
data class Order(
    val id: Int,
    val items: List<OrderItem>,
    val total: Int,
    val status: OrderStatus,
    /** Single-use code the kiosk reads. This is also exactly what the QR code contains. */
    val pickupCode: String,
    val createdAt: String,
    val collectedAt: String? = null,
    val prescriptionId: Int? = null,
    val payment: PaymentMethod,
)

// ---------- notifications ----------

@Serializable
data class Notification(
    val id: Int,
    val title: String,
    val body: String,
    /** Screen to open: "prescription/3", "order/8" or "appointments". */
    val link: String,
    val createdAt: String,
    val read: Boolean,
)

@Serializable
data class ReadNotifications(val upTo: Int)

// ---------- kiosk ----------

@Serializable
data class KioskCode(val code: String)

/** All a kiosk needs to know, and no more: no surname, phone number or diagnosis. */
@Serializable
data class KioskOrder(
    val orderId: Int,
    val firstName: String,
    val items: List<KioskItem>,
    val status: OrderStatus,
)

@Serializable
data class KioskItem(val medicineId: Int, val name: String, val packLabel: String, val packs: Int)
