package com.example.add1.server

import com.example.add1.shared.*
import java.sql.ResultSet
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Something the user can understand and act on. Sent to the app as `{"error": message}`. */
class Problem(val status: Int, message: String) : Exception(message)

/** The signed-in person making a request. */
data class User(val role: Role, val id: Int)

/**
 * Every rule of the pharmacy lives here, on the server, where a modified app cannot get around it:
 *  - prescription-only medicines need a prescription from a registered doctor
 *  - a prescription can be used once, and only for 30 days
 *  - a pickup code works once
 */
class Clinic(private val db: Database, private val clock: Clock = Clock.systemDefaultZone()) {
    private val guard = LoginGuard(clock::millis)

    val clinicCode: String = setting("clinic_code") { randomCode(8) }
    val kioskKey: String = setting("kiosk_key") { randomCode(20) }

    init {
        db.tx {
            if (one("SELECT 1 FROM medicines") { true } == null) sampleCatalogue.forEach {
                insert(
                    "INSERT INTO medicines VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                    it.id, it.name, it.strength, it.category, it.uses, it.ingredients.joinToString("|"),
                    it.unit, it.unitsPerPack, it.price, if (it.prescriptionOnly) 1 else 0, it.maxPacks, it.stock,
                )
            }
        }
    }

    // ---------- accounts ----------

    fun signUp(form: PatientSignup): Session {
        val name = text(form.name, "your name", 60)
        val phone = phone(form.phone) ?: throw Problem(400, "Enter a 10-digit mobile number.")
        val password = hashPassword(newPassword(form.password))
        return db.tx {
            if (one("SELECT 1 FROM patients WHERE phone = ?", phone) { true } != null) {
                throw Problem(409, "This phone number already has an account. Sign in instead.")
            }
            var code = randomPatientCode()
            while (one("SELECT 1 FROM patients WHERE code = ?", code) { true } != null) code = randomPatientCode()
            val id = insert("INSERT INTO patients (code, name, phone, password) VALUES (?,?,?,?)", code, name, phone, password)
            startSession(User(Role.PATIENT, id))
        }
    }

    fun signUp(form: DoctorSignup): Session {
        val name = text(form.name.trim().replace(Regex("^dr\\.?\\s+", RegexOption.IGNORE_CASE), ""), "your name", 60)
        val registration = registration(text(form.registrationNumber, "your registration number", 30))
        val specialization = text(form.specialization, "your specialisation", 60)
        val password = newPassword(form.password)
        val attempt = "clinic-code:$registration"
        if (guard.isBlocked(attempt)) throw Problem(429, "Too many wrong attempts. Try again in a minute.")
        if (!sameSecret(normalCode(form.clinicCode), clinicCode)) {
            guard.failed(attempt)
            throw Problem(403, "That clinic code is not right. Ask the clinic for it.")
        }
        val hash = hashPassword(password)
        return db.tx {
            if (one("SELECT 1 FROM doctors WHERE registration = ?", registration) { true } != null) {
                throw Problem(409, "This registration number already has an account. Sign in instead.")
            }
            val id = insert(
                "INSERT INTO doctors (registration, name, specialization, password) VALUES (?,?,?,?)",
                registration, name, specialization, hash,
            )
            startSession(User(Role.DOCTOR, id))
        }
    }

    fun signIn(role: Role, form: Login): Session {
        val login = if (role == Role.DOCTOR) registration(form.login) else phone(form.login) ?: form.login.trim()
        val attempt = "$role:$login"
        if (guard.isBlocked(attempt)) throw Problem(429, "Too many wrong passwords. Try again in a minute.")
        val found = db.tx {
            when (role) {
                Role.PATIENT -> one("SELECT id, password FROM patients WHERE phone = ? OR code = ?", login, login, map = ::idAndPassword)
                Role.DOCTOR -> one("SELECT id, password FROM doctors WHERE registration = ?", login, map = ::idAndPassword)
            }
        }
        if (found == null || !checkPassword(form.password, found.second)) {
            guard.failed(attempt)
            val what = if (role == Role.PATIENT) "phone number, patient ID" else "registration number"
            throw Problem(401, "Wrong $what or password.")
        }
        guard.succeeded(attempt)
        return db.tx { startSession(User(role, found.first)) }
    }

    fun signOut(token: String) {
        db.tx { update("DELETE FROM sessions WHERE token_hash = ?", sha256(token)) }
    }

    fun userFor(token: String): User? = db.tx {
        one("SELECT role, user_id FROM sessions WHERE token_hash = ? AND expires_at > ?", sha256(token), stamp(now())) {
            User(Role.valueOf(it.getString("role")), it.getInt("user_id"))
        }
    }

    fun profile(user: User): Profile = db.tx { profileOf(user) }

    private fun Database.startSession(user: User): Session {
        val token = randomToken()
        update("DELETE FROM sessions WHERE expires_at <= ?", stamp(now()))
        insert(
            "INSERT INTO sessions (token_hash, role, user_id, expires_at) VALUES (?,?,?,?)",
            sha256(token), user.role.name, user.id, stamp(now().plusDays(30)),
        )
        return Session(token, profileOf(user))
    }

    private fun Database.profileOf(user: User): Profile = when (user.role) {
        Role.PATIENT -> one("SELECT * FROM patients WHERE id = ?", user.id) {
            Profile(Role.PATIENT, it.getString("name"), it.getString("code"), phone = it.getString("phone"))
        }
        Role.DOCTOR -> one("SELECT * FROM doctors WHERE id = ?", user.id) {
            Profile(
                Role.DOCTOR, "Dr. " + it.getString("name"), it.getString("registration"),
                specialization = it.getString("specialization"),
            )
        }
    } ?: throw Problem(401, "Please sign in again.")

    // ---------- medicines ----------

    fun medicines(): List<Medicine> =
        db.tx { query("SELECT * FROM medicines ORDER BY prescription_only, category, name, id", map = ::medicine) }

    // ---------- appointments ----------

    fun doctors(): List<Doctor> = db.tx {
        query("SELECT id, name, specialization FROM doctors ORDER BY name") {
            Doctor(it.getInt("id"), "Dr. " + it.getString("name"), it.getString("specialization"))
        }
    }

    /** Free slots for the next seven days. Days with none left are listed with no times. */
    fun slots(doctorId: Int): List<DaySlots> = db.tx {
        one("SELECT 1 FROM doctors WHERE id = ?", doctorId) { true } ?: throw Problem(404, "Doctor not found.")
        freeSlots(doctorId)
    }

    private fun Database.freeSlots(doctorId: Int): List<DaySlots> {
        val taken = query("SELECT start FROM appointments WHERE doctor_id = ? AND status <> 'CANCELLED'", doctorId) {
            it.getString("start")
        }.toSet()
        val today = now().toLocalDate()
        return (0L..7L).map(today::plusDays).filter { it.dayOfWeek != DayOfWeek.SUNDAY }.map { day ->
            DaySlots(
                day.toString(),
                VISIT_TIMES.filter { day.atTime(it) > now() && stamp(day.atTime(it)) !in taken }.map { it.toString() },
            )
        }
    }

    fun book(user: User, form: BookAppointment): Appointment = db.tx {
        requireRole(user, Role.PATIENT)
        val reason = text(form.reason, "a reason for the visit", 300)
        val day = freeSlots(form.doctorId).find { form.start.startsWith(it.date + "T") }
        if (day == null || form.start.substringAfter("T") !in day.times) {
            throw Problem(409, "That time has just been taken. Choose another one.")
        }
        if (one(
                "SELECT 1 FROM appointments WHERE patient_id = ? AND start = ? AND status = 'BOOKED'",
                user.id, form.start,
            ) { true } != null
        ) throw Problem(409, "You already have an appointment at this time.")
        val id = insert(
            "INSERT INTO appointments (patient_id, doctor_id, start, reason, status) VALUES (?,?,?,?,'BOOKED')",
            user.id, form.doctorId, form.start, reason,
        )
        val booked = appointment(id)
        notify(
            User(Role.DOCTOR, form.doctorId), "New appointment",
            "${booked.patientName} booked ${friendly(booked.start)}.", "appointments",
        )
        booked
    }

    fun appointments(user: User): List<Appointment> = db.tx {
        val column = if (user.role == Role.PATIENT) "patient_id" else "doctor_id"
        query("$APPOINTMENT_SQL WHERE a.$column = ? ORDER BY a.start", user.id, map = ::appointment)
    }

    fun cancelAppointment(user: User, id: Int): Appointment = db.tx {
        val (patientId, doctorId) = ownAppointment(user, id)
        val old = appointment(id)
        if (old.status != AppointmentStatus.BOOKED) throw Problem(409, "This appointment is already closed.")
        if (user.role == Role.PATIENT && old.start <= stamp(now())) {
            throw Problem(409, "This appointment has already started.")
        }
        update("UPDATE appointments SET status = 'CANCELLED' WHERE id = ?", id)
        if (user.role == Role.PATIENT) {
            notify(User(Role.DOCTOR, doctorId), "Appointment cancelled", "${old.patientName} cancelled ${friendly(old.start)}.", "appointments")
        } else {
            notify(
                User(Role.PATIENT, patientId), "Appointment cancelled",
                "${old.doctorName} had to cancel ${friendly(old.start)}. Please book another time.", "appointments",
            )
        }
        appointment(id)
    }

    /** For a visit that ends without any medicine. Writing a prescription completes a visit by itself. */
    fun completeAppointment(user: User, id: Int): Appointment = db.tx {
        requireRole(user, Role.DOCTOR)
        ownAppointment(user, id)
        if (update("UPDATE appointments SET status = 'COMPLETED' WHERE id = ? AND status = 'BOOKED'", id) == 0) {
            throw Problem(409, "This appointment is already closed.")
        }
        appointment(id)
    }

    private fun Database.ownAppointment(user: User, id: Int): Pair<Int, Int> =
        one("SELECT patient_id, doctor_id FROM appointments WHERE id = ?", id) {
            it.getInt("patient_id") to it.getInt("doctor_id")
        }?.takeIf { (patient, doctor) -> user.id == if (user.role == Role.PATIENT) patient else doctor }
            ?: throw Problem(404, "Appointment not found.")

    private fun Database.appointment(id: Int): Appointment =
        one("$APPOINTMENT_SQL WHERE a.id = ?", id, map = ::appointment)!!

    // ---------- prescriptions ----------

    fun patient(user: User, code: String): PatientSummary = db.tx {
        requireRole(user, Role.DOCTOR)
        val (id, name) = one("SELECT id, name FROM patients WHERE code = ?", code.trim()) {
            it.getInt("id") to it.getString("name")
        } ?: throw Problem(404, "No patient has this ID.")
        // Past prescriptions are private: only a doctor this patient has booked or been treated by sees them.
        val known = one(
            """SELECT 1 FROM appointments WHERE patient_id = ? AND doctor_id = ? AND status <> 'CANCELLED'
               UNION SELECT 1 FROM prescriptions WHERE patient_id = ? AND doctor_id = ?""",
            id, user.id, id, user.id,
        ) { true } ?: false
        val history = if (known) prescriptionsWhere("p.patient_id = ?", id) else emptyList()
        PatientSummary(name, code.trim(), history)
    }

    fun prescribe(user: User, form: NewPrescription): Prescription = db.tx {
        requireRole(user, Role.DOCTOR)
        val diagnosis = text(form.diagnosis, "a diagnosis", 200)
        val advice = optionalText(form.advice, "Advice", 500)
        if (form.items.isEmpty()) throw Problem(400, "Add at least one medicine.")
        if (form.items.size > 10) throw Problem(400, "A prescription can have at most 10 medicines.")
        if (form.items.distinctBy { it.medicineId }.size != form.items.size) {
            throw Problem(400, "The same medicine is listed twice.")
        }
        form.items.forEach {
            if (listOf(it.morning, it.afternoon, it.night).any { dose -> dose !in 0..4 } || it.days !in 1..90) {
                throw Problem(400, "Doses must be 0 to 4 at a time, for 1 to 90 days.")
            }
            if (it.unitsNeeded == 0) throw Problem(400, "Choose when each medicine should be taken.")
        }

        val patientId = when {
            form.appointmentId != null -> {
                val (patient, _) = ownAppointment(user, form.appointmentId!!)
                if (appointment(form.appointmentId!!).status != AppointmentStatus.BOOKED) {
                    throw Problem(409, "This appointment is already closed.")
                }
                patient
            }
            form.patientCode != null ->
                one("SELECT id FROM patients WHERE code = ?", form.patientCode!!.trim()) { it.getInt("id") }
                    ?: throw Problem(404, "No patient has this ID.")
            else -> throw Problem(400, "Choose a patient.")
        }

        val id = insert(
            """INSERT INTO prescriptions (doctor_id, patient_id, appointment_id, diagnosis, advice, issued_at, valid_until)
               VALUES (?,?,?,?,?,?,?)""",
            user.id, patientId, form.appointmentId, diagnosis, advice, stamp(now()), now().toLocalDate().plusDays(30).toString(),
        )
        form.items.forEach {
            val medicine = medicineById(it.medicineId)
            insert(
                """INSERT INTO prescription_items (prescription_id, medicine_id, morning, afternoon, night, days, food, packs)
                   VALUES (?,?,?,?,?,?,?,?)""",
                id, medicine.id, it.morning, it.afternoon, it.night, it.days, it.food.name,
                packsFor(it.unitsNeeded, medicine.unitsPerPack),
            )
        }
        form.appointmentId?.let { update("UPDATE appointments SET status = 'COMPLETED' WHERE id = ?", it) }
        val saved = prescriptionsWhere("p.id = ?", id).single()
        notify(
            User(Role.PATIENT, patientId), "Your prescription is ready",
            "${saved.doctorName} has prescribed and validated your medicines. Order them now and collect them at the kiosk.",
            "prescription/$id",
        )
        saved
    }

    fun prescriptions(user: User): List<Prescription> = db.tx {
        prescriptionsWhere(if (user.role == Role.PATIENT) "p.patient_id = ?" else "p.doctor_id = ?", user.id)
    }

    private fun Database.prescriptionsWhere(condition: String, value: Int): List<Prescription> {
        val today = now().toLocalDate().toString()
        return query(
            """SELECT p.*, d.name AS doctor, d.specialization, t.name AS patient, t.code,
                      o.id AS order_id, o.status AS order_status
               FROM prescriptions p
               JOIN doctors d ON d.id = p.doctor_id
               JOIN patients t ON t.id = p.patient_id
               LEFT JOIN orders o ON o.prescription_id = p.id AND o.status <> 'CANCELLED'
               WHERE $condition ORDER BY p.id DESC""",
            value,
        ) {
            Prescription(
                id = it.getInt("id"),
                doctorName = "Dr. " + it.getString("doctor"),
                specialization = it.getString("specialization"),
                patientName = it.getString("patient"),
                patientCode = it.getString("code"),
                diagnosis = it.getString("diagnosis"),
                advice = it.getString("advice"),
                issuedAt = it.getString("issued_at"),
                validUntil = it.getString("valid_until"),
                status = when {
                    it.getString("order_status") == "COLLECTED" -> PrescriptionStatus.COLLECTED
                    it.getString("order_status") == "READY" -> PrescriptionStatus.ORDERED
                    it.getString("valid_until") < today -> PrescriptionStatus.EXPIRED
                    else -> PrescriptionStatus.ACTIVE
                },
                items = emptyList(),
                orderId = it.intOrNull("order_id"),
            )
        }.map { prescription ->
            prescription.copy(
                items = query(
                    """SELECT m.*, i.morning, i.afternoon, i.night, i.days, i.food, i.packs
                       FROM prescription_items i JOIN medicines m ON m.id = i.medicine_id
                       WHERE i.prescription_id = ? ORDER BY i.id""",
                    prescription.id,
                ) {
                    PrescriptionItem(
                        medicine(it), it.getInt("morning"), it.getInt("afternoon"), it.getInt("night"),
                        it.getInt("days"), Food.valueOf(it.getString("food")), it.getInt("packs"),
                    )
                },
            )
        }
    }

    // ---------- orders ----------

    /**
     * Places and pays for an order in one step. Payment is simulated: no money moves. A real payment
     * gateway would be called here, before the order is saved.
     */
    fun order(user: User, form: NewOrder): Order = db.tx {
        requireRole(user, Role.PATIENT)
        val requestId = text(form.requestId, "a request ID", 64)
        one("SELECT id FROM orders WHERE patient_id = ? AND request_id = ?", user.id, requestId) { it.getInt("id") }
            ?.let { return@tx ordersWhere("id = ?", it).single() }

        val lines: List<Pair<Medicine, Int>> = if (form.prescriptionId != null) {
            val prescription = prescriptionsWhere("p.patient_id = ?", user.id).find { it.id == form.prescriptionId }
                ?: throw Problem(404, "Prescription not found.")
            when (prescription.status) {
                PrescriptionStatus.ACTIVE -> prescription.items.map { it.medicine to it.packs }
                PrescriptionStatus.EXPIRED -> throw Problem(409, "This prescription has expired. Please see your doctor again.")
                else -> throw Problem(409, "This prescription has already been used.")
            }
        } else {
            if (form.items.isEmpty()) throw Problem(400, "Your cart is empty.")
            if (form.items.distinctBy { it.medicineId }.size != form.items.size) {
                throw Problem(400, "The same medicine is listed twice.")
            }
            form.items.map { line ->
                val medicine = medicineById(line.medicineId)
                if (medicine.prescriptionOnly) {
                    throw Problem(403, "${medicine.title} needs a doctor's prescription.")
                }
                if (line.packs !in 1..medicine.maxPacks) {
                    throw Problem(400, "You can buy 1 to ${medicine.maxPacks} packs of ${medicine.title} at a time.")
                }
                medicine to line.packs
            }
        }

        lines.forEach { (medicine, packs) ->
            if (update("UPDATE medicines SET stock = stock - ? WHERE id = ? AND stock >= ?", packs, medicine.id, packs) == 0) {
                throw Problem(409, "${medicine.title} is out of stock. Only ${medicine.stock} left, and you need $packs.")
            }
        }
        val id = insert(
            """INSERT INTO orders (patient_id, prescription_id, request_id, status, pickup_code, payment, created_at)
               VALUES (?,?,?,'READY',?,?,?)""",
            user.id, form.prescriptionId, requestId, randomCode(8), form.payment.name, stamp(now()),
        )
        lines.forEach { (medicine, packs) ->
            insert("INSERT INTO order_items (order_id, medicine_id, packs, price) VALUES (?,?,?,?)", id, medicine.id, packs, medicine.price)
        }
        ordersWhere("id = ?", id).single()
    }

    fun orders(user: User): List<Order> = db.tx {
        requireRole(user, Role.PATIENT)
        ordersWhere("patient_id = ?", user.id)
    }

    /** Puts the medicines back on the shelf and lets a prescription be used again. */
    fun cancelOrder(user: User, id: Int): Order = db.tx {
        requireRole(user, Role.PATIENT)
        val order = ordersWhere("patient_id = ?", user.id).find { it.id == id } ?: throw Problem(404, "Order not found.")
        if (order.status != OrderStatus.READY) throw Problem(409, "This order can no longer be cancelled.")
        update("UPDATE orders SET status = 'CANCELLED' WHERE id = ?", id)
        query("SELECT medicine_id, packs FROM order_items WHERE order_id = ?", id) {
            it.getInt("medicine_id") to it.getInt("packs")
        }.forEach { (medicine, packs) -> update("UPDATE medicines SET stock = stock + ? WHERE id = ?", packs, medicine) }
        ordersWhere("id = ?", id).single()
    }

    private fun Database.ordersWhere(condition: String, value: Int): List<Order> =
        query("SELECT * FROM orders WHERE $condition ORDER BY id DESC", value) {
            Order(
                id = it.getInt("id"),
                items = emptyList(),
                total = 0,
                status = OrderStatus.valueOf(it.getString("status")),
                pickupCode = it.getString("pickup_code"),
                createdAt = it.getString("created_at"),
                collectedAt = it.getString("collected_at"),
                prescriptionId = it.intOrNull("prescription_id"),
                payment = PaymentMethod.valueOf(it.getString("payment")),
            )
        }.map { order ->
            val items = query(
                """SELECT m.*, i.packs, i.price AS paid FROM order_items i JOIN medicines m ON m.id = i.medicine_id
                   WHERE i.order_id = ? ORDER BY i.id""",
                order.id,
            ) { row -> medicine(row).let { OrderItem(it.title, it.packLabel, row.getInt("packs"), row.getInt("paid")) } }
            order.copy(items = items, total = items.sumOf { it.packs * it.price })
        }

    // ---------- kiosk ----------

    fun isKiosk(key: String?): Boolean = key != null && sameSecret(key.trim(), kioskKey)

    fun kioskLookup(code: String): KioskOrder = db.tx { kioskOrder(code).second }

    /** Hands the order out. A second call with the same code is refused, so nothing is given out twice. */
    fun kioskDispense(code: String): KioskOrder = db.tx {
        val (patientId, order) = kioskOrder(code)
        update("UPDATE orders SET status = 'COLLECTED', collected_at = ? WHERE id = ?", stamp(now()), order.orderId)
        notify(User(Role.PATIENT, patientId), "Medicines collected", "Order #${order.orderId} was collected at the kiosk. Get well soon!", "order/${order.orderId}")
        order.copy(status = OrderStatus.COLLECTED)
    }

    private fun Database.kioskOrder(code: String): Pair<Int, KioskOrder> {
        val (patientId, order) = one(
            """SELECT o.id, o.status, o.patient_id, p.name FROM orders o JOIN patients p ON p.id = o.patient_id
               WHERE o.pickup_code = ?""",
            normalCode(code),
        ) {
            it.getInt("patient_id") to KioskOrder(
                it.getInt("id"), it.getString("name").substringBefore(" "), emptyList(), OrderStatus.valueOf(it.getString("status")),
            )
        } ?: throw Problem(404, "We don't know this code. Check it and try again.")
        when (order.status) {
            OrderStatus.READY -> Unit
            OrderStatus.COLLECTED -> throw Problem(409, "This order has already been collected.")
            OrderStatus.CANCELLED -> throw Problem(409, "This order was cancelled.")
        }
        val items = query(
            "SELECT m.*, i.packs FROM order_items i JOIN medicines m ON m.id = i.medicine_id WHERE i.order_id = ? ORDER BY i.id",
            order.orderId,
        ) { row -> medicine(row).let { KioskItem(it.id, it.title, it.packLabel, row.getInt("packs")) } }
        return patientId to order.copy(items = items)
    }

    // ---------- notifications ----------

    fun notifications(user: User): List<Notification> = db.tx {
        query("SELECT * FROM notifications WHERE role = ? AND user_id = ? ORDER BY id DESC LIMIT 50", user.role.name, user.id) {
            Notification(
                it.getInt("id"), it.getString("title"), it.getString("body"), it.getString("link"),
                it.getString("created_at"), it.getInt("is_read") == 1,
            )
        }
    }

    fun markRead(user: User, upTo: Int) {
        db.tx { update("UPDATE notifications SET is_read = 1 WHERE role = ? AND user_id = ? AND id <= ?", user.role.name, user.id, upTo) }
    }

    private fun Database.notify(to: User, title: String, body: String, link: String) {
        insert(
            "INSERT INTO notifications (role, user_id, title, body, link, created_at) VALUES (?,?,?,?,?,?)",
            to.role.name, to.id, title, body, link, stamp(now()),
        )
    }

    // ---------- helpers ----------

    private fun now(): LocalDateTime = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)

    private fun setting(key: String, create: () -> String): String = db.tx {
        one("SELECT value FROM settings WHERE key = ?", key) { it.getString("value") }
            ?: create().also { insert("INSERT INTO settings (key, value) VALUES (?,?)", key, it) }
    }

    private fun Database.medicineById(id: Int): Medicine =
        one("SELECT * FROM medicines WHERE id = ?", id, map = ::medicine) ?: throw Problem(404, "Medicine not found.")

    private fun requireRole(user: User, role: Role) {
        if (user.role != role) throw Problem(403, "Only a ${role.name.lowercase()} can do this.")
    }
}

/** 10:00 to 13:00 and 15:00 to 18:00, every half hour. */
private val VISIT_TIMES: List<LocalTime> =
    listOf(10, 11, 12, 15, 16, 17).flatMap { listOf(LocalTime.of(it, 0), LocalTime.of(it, 30)) }

private const val APPOINTMENT_SQL = """
    SELECT a.*, d.name AS doctor, d.specialization, p.name AS patient, p.code, r.id AS prescription_id
    FROM appointments a
    JOIN doctors d ON d.id = a.doctor_id
    JOIN patients p ON p.id = a.patient_id
    LEFT JOIN prescriptions r ON r.appointment_id = a.id"""

private fun appointment(row: ResultSet) = Appointment(
    id = row.getInt("id"),
    doctorName = "Dr. " + row.getString("doctor"),
    specialization = row.getString("specialization"),
    patientName = row.getString("patient"),
    patientCode = row.getString("code"),
    start = row.getString("start"),
    reason = row.getString("reason"),
    status = AppointmentStatus.valueOf(row.getString("status")),
    prescriptionId = row.intOrNull("prescription_id"),
)

private fun medicine(row: ResultSet) = Medicine(
    id = row.getInt("id"),
    name = row.getString("name"),
    strength = row.getString("strength"),
    category = row.getString("category"),
    uses = row.getString("uses"),
    ingredients = row.getString("ingredients").split("|"),
    unit = row.getString("unit"),
    unitsPerPack = row.getInt("units_per_pack"),
    price = row.getInt("price"),
    prescriptionOnly = row.getInt("prescription_only") == 1,
    maxPacks = row.getInt("max_packs"),
    stock = row.getInt("stock"),
)

private fun idAndPassword(row: ResultSet) = row.getInt("id") to row.getString("password")

private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ROOT)
private fun stamp(time: LocalDateTime): String = time.format(STAMP)

private val FRIENDLY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM 'at' h:mm a", Locale.ENGLISH)
private fun friendly(stamp: String): String = "on " + LocalDateTime.parse(stamp).format(FRIENDLY)

private fun text(value: String, what: String, max: Int): String {
    val clean = value.trim()
    if (clean.isEmpty()) throw Problem(400, "Enter $what.")
    if (clean.length > max) throw Problem(400, "Please keep $what under $max characters.")
    return clean
}

private fun optionalText(value: String, what: String, max: Int): String =
    value.trim().also { if (it.length > max) throw Problem(400, "$what must be under $max characters.") }

private fun newPassword(value: String): String = value.also {
    if (it.length !in 8..100) throw Problem(400, "Use a password of at least 8 characters.")
}

/** "+91 98765 43210", "098765-43210" and "9876543210" are all the same number. */
private fun phone(value: String): String? {
    val digits = value.filter { it.isDigit() }
    val local = when {
        digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
        digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }
    return local.takeIf { it.length == 10 && it[0] in '6'..'9' }
}

private fun registration(value: String): String = value.trim().uppercase()

private fun normalCode(value: String): String = value.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
