package com.example.add1.server

import com.example.add1.shared.*
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClinicTest {
    /** Monday 5 January 2026, 9:00, before the first visit of the day. */
    private class TestClock(var time: Instant = Instant.parse("2026-01-05T09:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = time
    }

    private val clock = TestClock()
    private val db = Database(":memory:")
    private val clinic = Clinic(db, clock)
    private val patient = user(clinic.signUp(PatientSignup("Ravi Kumar", "98765 43210", "password1")))
    private val doctor = user(clinic.signUp(DoctorSignup("Dr. Asha Rao", "mci-1", "Physician", clinic.clinicCode, "password1")))

    @AfterTest
    fun close() = db.close()

    private fun user(session: Session): User = assertNotNull(clinic.userFor(session.token))
    private fun code(user: User) = clinic.profile(user).code
    private fun fails(status: Int, action: () -> Unit) = assertEquals(status, assertFailsWith<Problem> { action() }.status)

    private fun book(who: User = patient, start: String = "2026-01-05T10:00") =
        clinic.book(who, BookAppointment(clinic.doctors().first().id, start, "Fever"))

    private fun item(medicine: Int, days: Int = 7, morning: Int = 1, night: Int = 1) =
        NewPrescriptionItem(medicine, morning, 0, night, days, Food.AFTER)

    private fun prescribe(appointment: Int? = null, vararg items: NewPrescriptionItem = arrayOf(item(9), item(1, days = 3))) =
        clinic.prescribe(
            doctor,
            NewPrescription(appointment, if (appointment == null) code(patient) else null, "Infection", "Rest", items.toList()),
        )

    private fun buy(vararg lines: CartLine, request: String = randomToken()) =
        clinic.order(patient, NewOrder(request, lines.toList(), payment = PaymentMethod.UPI))

    private fun fill(prescription: Int) =
        clinic.order(patient, NewOrder(randomToken(), prescriptionId = prescription, payment = PaymentMethod.CARD))

    private fun stock(id: Int) = clinic.medicines().first { it.id == id }.stock

    @Test
    fun `the whole journey from appointment to kiosk`() {
        val visit = book()
        assertEquals("New appointment", clinic.notifications(doctor).single().title)

        val prescription = prescribe(visit.id)
        assertEquals("Dr. Asha Rao", prescription.doctorName)
        // 2 a day for 7 days is 14 tablets: two packs of 10. 6 tablets fit in one pack of 15.
        assertEquals(listOf(2, 1), prescription.items.map { it.packs })
        assertEquals(AppointmentStatus.COMPLETED, clinic.appointments(patient).single().status)
        val news = clinic.notifications(patient).single()
        assertEquals("prescription/${prescription.id}", news.link)

        val order = fill(prescription.id)
        assertEquals(204 * 2 + 31, order.total)
        assertEquals(28, stock(9))
        assertEquals(PrescriptionStatus.ORDERED, clinic.prescriptions(patient).single().status)

        val typed = order.pickupCode.lowercase().chunked(4).joinToString("-")
        assertEquals("Ravi", clinic.kioskLookup(typed).firstName)
        assertEquals(OrderStatus.COLLECTED, clinic.kioskDispense(typed).status)
        fails(409) { clinic.kioskDispense(typed) }
        assertEquals(PrescriptionStatus.COLLECTED, clinic.prescriptions(patient).single().status)
        assertEquals("Medicines collected", clinic.notifications(patient).first().title)
    }

    @Test
    fun `prescription medicines cannot be bought without a prescription`() {
        fails(403) { buy(CartLine(9, 1)) }
        fails(403) { buy(CartLine(1, 1), CartLine(9, 1)) }
        assertEquals(50, stock(1))
        assertTrue(clinic.orders(patient).isEmpty())
    }

    @Test
    fun `pack limits apply without a prescription`() {
        fails(400) { buy(CartLine(1, 3)) }
        fails(400) { buy(CartLine(1, 0)) }
        fails(400) { buy(CartLine(1, -1)) }
        fails(400) { buy(CartLine(1, 2), CartLine(1, 2)) }
        fails(400) { buy() }
        assertEquals(62, buy(CartLine(1, 2)).total)
    }

    @Test
    fun `retrying a checkout does not buy twice`() {
        val first = buy(CartLine(4, 1), request = "same")
        assertEquals(first, buy(CartLine(4, 1), request = "same"))
        assertEquals(49, stock(4))
    }

    @Test
    fun `a prescription is used once, but cancelling the order frees it`() {
        val prescription = prescribe()
        val order = fill(prescription.id)
        fails(409) { fill(prescription.id) }
        clinic.cancelOrder(patient, order.id)
        assertEquals(30, stock(9))
        fails(409) { clinic.kioskDispense(order.pickupCode) }
        fails(409) { clinic.cancelOrder(patient, order.id) }
        val again = fill(prescription.id)
        clinic.kioskDispense(again.pickupCode)
        fails(409) { clinic.cancelOrder(patient, again.id) }
        fails(409) { fill(prescription.id) }
    }

    @Test
    fun `a prescription lasts 30 days`() {
        val prescription = prescribe()
        clock.time += Duration.ofDays(30)
        assertEquals(PrescriptionStatus.ACTIVE, clinic.prescriptions(patient).single().status)
        clock.time += Duration.ofDays(1)
        assertEquals(PrescriptionStatus.EXPIRED, clinic.prescriptions(patient).single().status)
        fails(409) { fill(prescription.id) }
    }

    @Test
    fun `an order that is too big changes nothing`() {
        // 4 + 4 a day for 90 days is 720 tablets: 72 packs, and only 30 are in stock.
        val prescription = prescribe(null, item(1, days = 3), item(9, days = 90, morning = 4, night = 4))
        fails(409) { fill(prescription.id) }
        assertEquals(50, stock(1))
        assertEquals(30, stock(9))
        assertEquals(PrescriptionStatus.ACTIVE, clinic.prescriptions(patient).single().status)
    }

    @Test
    fun `prescriptions are checked`() {
        fails(400) { prescribe(null, *emptyArray()) }
        fails(400) { prescribe(null, item(9), item(9)) }
        fails(400) { prescribe(null, item(9, morning = 0, night = 0)) }
        fails(400) { prescribe(null, item(9, morning = -1)) }
        fails(400) { prescribe(null, item(9, days = 0)) }
        fails(404) { prescribe(null, item(999)) }
        fails(403) { clinic.prescribe(patient, NewPrescription(null, code(patient), "x", "", listOf(item(9)))) }
        assertTrue(clinic.prescriptions(patient).isEmpty())
        assertTrue(clinic.notifications(patient).isEmpty())
    }

    @Test
    fun `slots are half-hourly, in the future, and never double-booked`() {
        val id = clinic.doctors().single().id
        clock.time += Duration.ofMinutes(75) // 10:15
        val days = clinic.slots(id)
        assertEquals("10:30", days.first().times.first())
        assertEquals("17:30", days.first().times.last())
        assertTrue(days.none { it.date == "2026-01-11" }, "closed on Sunday")

        fails(409) { book(start = "2026-01-05T10:00") }
        fails(409) { book(start = "2026-01-06T10:07") }
        fails(409) { book(start = "2026-02-20T10:00") }
        fails(409) { book(start = "nonsense") }
        book(start = "2026-01-06T10:00")
        val other = user(clinic.signUp(PatientSignup("Sita", "9876543211", "password1")))
        fails(409) { book(other, "2026-01-06T10:00") }
        assertTrue("10:00" !in clinic.slots(id).first { it.date == "2026-01-06" }.times)
    }

    @Test
    fun `cancelling a visit frees the slot and tells the other person`() {
        val visit = book()
        clinic.cancelAppointment(doctor, visit.id)
        assertEquals("Appointment cancelled", clinic.notifications(patient).single().title)
        fails(409) { prescribe(visit.id) }
        val second = book()
        clinic.cancelAppointment(patient, second.id)
        assertEquals("Appointment cancelled", clinic.notifications(doctor).first().title)
        val third = book()
        clock.time += Duration.ofHours(2)
        fails(409) { clinic.cancelAppointment(patient, third.id) }
        clinic.completeAppointment(doctor, third.id)
        fails(409) { clinic.completeAppointment(doctor, third.id) }
    }

    @Test
    fun `people only see and change what is theirs`() {
        val stranger = user(clinic.signUp(PatientSignup("Sita", "9876543211", "password1")))
        val otherDoctor = user(clinic.signUp(DoctorSignup("Vik", "mci-2", "Skin", clinic.clinicCode, "password1")))
        val visit = book()
        fails(404) { clinic.cancelAppointment(stranger, visit.id) }
        fails(404) { clinic.completeAppointment(otherDoctor, visit.id) }
        val prescription = prescribe(visit.id)
        fails(404) { clinic.order(stranger, NewOrder("r", prescriptionId = prescription.id, payment = PaymentMethod.UPI)) }
        val order = fill(prescription.id)
        fails(404) { clinic.cancelOrder(stranger, order.id) }
        assertTrue(clinic.prescriptions(stranger).isEmpty() && clinic.orders(stranger).isEmpty())
        assertEquals(1, clinic.patient(doctor, code(patient)).history.size)
        assertTrue(clinic.patient(otherDoctor, code(patient)).history.isEmpty())
        fails(403) { clinic.patient(stranger, code(patient)) }
        fails(403) { clinic.orders(doctor) }
    }

    @Test
    fun `accounts are checked`() {
        fails(409) { clinic.signUp(PatientSignup("Ravi", "+91 98765-43210", "password1")) }
        fails(400) { clinic.signUp(PatientSignup("Ravi", "12345", "password1")) }
        fails(400) { clinic.signUp(PatientSignup("Ravi", "9876543212", "short")) }
        fails(400) { clinic.signUp(PatientSignup("  ", "9876543212", "password1")) }
        fails(403) { clinic.signUp(DoctorSignup("Fake", "mci-9", "Any", "WRONG", "password1")) }
        fails(409) { clinic.signUp(DoctorSignup("Copy", "MCI-1", "Any", clinic.clinicCode, "password1")) }
        fails(401) { clinic.signIn(Role.DOCTOR, Login(code(patient), "password1")) }

        assertEquals(patient, user(clinic.signIn(Role.PATIENT, Login(code(patient), "password1"))))
        val session = clinic.signIn(Role.PATIENT, Login("+919876543210", "password1"))
        clinic.signOut(session.token)
        assertNull(clinic.userFor(session.token))
        assertNull(clinic.userFor("made up"))
        val old = clinic.signIn(Role.PATIENT, Login("9876543210", "password1"))
        clock.time += Duration.ofDays(31)
        assertNull(clinic.userFor(old.token))
    }

    @Test
    fun `five wrong passwords block the login for a minute`() {
        repeat(5) { fails(401) { clinic.signIn(Role.PATIENT, Login("9876543210", "wrong")) } }
        fails(429) { clinic.signIn(Role.PATIENT, Login("9876543210", "password1")) }
        clock.time += Duration.ofSeconds(61)
        clinic.signIn(Role.PATIENT, Login("9876543210", "password1"))
    }

    @Test
    fun `notifications can be marked as read`() {
        prescribe()
        clinic.markRead(patient, clinic.notifications(patient).first().id)
        assertTrue(clinic.notifications(patient).all { it.read })
    }
}
