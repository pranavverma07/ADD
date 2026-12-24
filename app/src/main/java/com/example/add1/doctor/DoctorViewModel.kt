package com.example.add1.doctor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.add1.AddApp
import com.example.add1.shared.Appointment
import com.example.add1.shared.Food
import com.example.add1.shared.Medicine
import com.example.add1.shared.NewPrescription
import com.example.add1.shared.NewPrescriptionItem
import com.example.add1.shared.PatientSummary
import com.example.add1.shared.Prescription
import com.example.add1.shared.Profile
import com.example.add1.shared.packsFor
import com.example.add1.ui.AccountViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class DoctorViewModel(app: AddApp, profile: Profile) : AccountViewModel(app, profile) {
    var medicines by mutableStateOf<List<Medicine>?>(null)
        private set
    var appointments by mutableStateOf<List<Appointment>?>(null)
        private set
    var prescriptions by mutableStateOf<List<Prescription>?>(null)
        private set

    override suspend fun load() = coroutineScope {
        val medicines = async { api.medicines() }
        val appointments = async { api.appointments() }
        val prescriptions = async { api.prescriptions() }
        this@DoctorViewModel.medicines = medicines.await()
        this@DoctorViewModel.appointments = appointments.await()
        this@DoctorViewModel.prescriptions = prescriptions.await()
    }

    suspend fun patient(code: String): PatientSummary = api.patient(code)

    /** Checks that a patient ID exists before the doctor starts writing. */
    fun findPatient(code: String, onFound: (PatientSummary) -> Unit) = act { onFound(api.patient(code)) }

    fun prescribe(form: NewPrescription, onDone: () -> Unit) = act {
        val prescription = api.prescribe(form)
        message = "Prescription sent to ${prescription.patientName}"
        onDone()
        reload()
    }

    fun complete(id: Int) = act {
        api.completeAppointment(id)
        reload()
    }

    fun cancel(id: Int) = act {
        api.cancelAppointment(id)
        message = "Visit cancelled. The patient has been told."
        reload()
    }
}

/**
 * One medicine on a prescription that is still being written. Doses start at zero on purpose: the doctor
 * has to choose them, so a suggestion made by the app can never be sent by accident.
 */
data class DraftItem(
    val medicine: Medicine,
    val morning: Int = 0,
    val afternoon: Int = 0,
    val night: Int = 0,
    val days: Int = 5,
    val food: Food = Food.AFTER,
) {
    val units: Int get() = (morning + afternoon + night) * days
    val packs: Int get() = packsFor(units, medicine.unitsPerPack)
    fun toItem() = NewPrescriptionItem(medicine.id, morning, afternoon, night, days, food)
}

/** The prescription being written. It belongs to one screen, and survives turning the phone. */
class PrescriptionDraft : ViewModel() {
    var patient by mutableStateOf<PatientSummary?>(null)
    var diagnosis by mutableStateOf("")
    var advice by mutableStateOf("")
    val items = mutableStateListOf<DraftItem>()

    val isEmpty: Boolean get() = diagnosis.isBlank() && advice.isBlank() && items.isEmpty()

    /** What still has to be filled in, or null when the prescription can be sent. */
    val problem: String?
        get() = when {
            diagnosis.isBlank() -> "Write a diagnosis to continue."
            items.isEmpty() -> "Add at least one medicine to continue."
            items.any { it.units == 0 } -> "Choose when ${items.first { it.units == 0 }.medicine.title} should be taken."
            else -> null
        }
}
