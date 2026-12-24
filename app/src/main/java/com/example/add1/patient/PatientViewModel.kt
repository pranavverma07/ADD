package com.example.add1.patient

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.example.add1.AddApp
import com.example.add1.data.ApiException
import com.example.add1.shared.Appointment
import com.example.add1.shared.BookAppointment
import com.example.add1.shared.CartLine
import com.example.add1.shared.DaySlots
import com.example.add1.shared.Doctor
import com.example.add1.shared.Medicine
import com.example.add1.shared.NewOrder
import com.example.add1.shared.Order
import com.example.add1.shared.PaymentMethod
import com.example.add1.shared.Prescription
import com.example.add1.shared.Profile
import com.example.add1.ui.AccountViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Everything the patient screens show. A list is null until it has been loaded for the first time. */
class PatientViewModel(app: AddApp, profile: Profile) : AccountViewModel(app, profile) {
    var medicines by mutableStateOf<List<Medicine>?>(null)
        private set
    var doctors by mutableStateOf<List<Doctor>?>(null)
        private set
    var appointments by mutableStateOf<List<Appointment>?>(null)
        private set
    var prescriptions by mutableStateOf<List<Prescription>?>(null)
        private set
    var orders by mutableStateOf<List<Order>?>(null)
        private set

    /** Free times of the doctor being booked, or why they could not be loaded. */
    var slots by mutableStateOf<List<DaySlots>?>(null)
        private set
    var slotsError by mutableStateOf<String?>(null)
        private set

    /** Packs in the cart, by medicine id. */
    private val cart = mutableStateMapOf<Int, Int>()

    override suspend fun load() = coroutineScope {
        val medicines = async { api.medicines() }
        val doctors = async { api.doctors() }
        val appointments = async { api.appointments() }
        val prescriptions = async { api.prescriptions() }
        val orders = async { api.orders() }
        this@PatientViewModel.medicines = medicines.await()
        this@PatientViewModel.doctors = doctors.await()
        this@PatientViewModel.appointments = appointments.await()
        this@PatientViewModel.prescriptions = prescriptions.await()
        this@PatientViewModel.orders = orders.await()
    }

    // cart

    val cartLines: List<Pair<Medicine, Int>>
        get() = medicines.orEmpty().mapNotNull { medicine -> cart[medicine.id]?.let { medicine to it } }

    fun inCart(medicine: Medicine): Int = cart[medicine.id] ?: 0

    fun setPacks(medicine: Medicine, packs: Int) {
        if (packs <= 0) cart.remove(medicine.id) else cart[medicine.id] = packs
    }

    // actions

    /** [requestId] stays the same when the patient presses Pay again, so a slow network never buys twice. */
    fun order(requestId: String, prescriptionId: Int?, payment: PaymentMethod, onDone: (Order) -> Unit) = act {
        val items = if (prescriptionId == null) cartLines.map { (medicine, packs) -> CartLine(medicine.id, packs) } else emptyList()
        val order = api.order(NewOrder(requestId, items, prescriptionId, payment))
        if (prescriptionId == null) cart.clear()
        orders = listOf(order) + orders.orEmpty().filter { it.id != order.id }
        onDone(order)
        reload()
    }

    fun cancelOrder(id: Int) = act {
        api.cancelOrder(id)
        message = "Order cancelled"
        reload()
    }

    fun loadSlots(doctorId: Int) {
        slots = null
        slotsError = null
        viewModelScope.launch {
            try {
                slots = api.slots(doctorId)
            } catch (e: ApiException) {
                slotsError = e.message
            }
        }
    }

    fun book(doctorId: Int, start: String, reason: String, onDone: () -> Unit) = act {
        try {
            api.book(BookAppointment(doctorId, start, reason))
        } catch (e: ApiException) {
            // Most likely somebody else took this time, so show what is still free.
            try {
                slots = api.slots(doctorId)
            } catch (_: ApiException) {
                // Keep the old list. The first error is the one worth showing.
            }
            throw e
        }
        message = "Appointment booked"
        onDone()
        reload()
    }

    fun cancelAppointment(id: Int) = act {
        api.cancelAppointment(id)
        message = "Appointment cancelled"
        reload()
    }
}
