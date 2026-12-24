package com.example.add1.patient

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.add1.shared.PrescriptionStatus
import com.example.add1.ui.Loaded
import com.example.add1.ui.MainButton
import com.example.add1.ui.Note
import com.example.add1.ui.PrescriptionCard
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SecondButton
import com.example.add1.ui.Warning
import com.example.add1.ui.prescriptionDetails
import com.example.add1.ui.rupees

@Composable
fun PrescriptionsScreen(viewModel: PatientViewModel, nav: NavController) {
    Screen("Prescriptions") {
        Loaded(viewModel.prescriptions, viewModel.loadError, viewModel::refresh) { prescriptions ->
            ScreenList {
                if (prescriptions.isEmpty()) {
                    item { Note("After a visit, your doctor's prescription appears here and you get a notification.") }
                    item { SecondButton("See a doctor") { nav.navigate("doctors") } }
                }
                items(prescriptions, key = { it.id }) {
                    PrescriptionCard(it, person = it.doctorName) { nav.navigate("prescription/${it.id}") }
                }
            }
        }
    }
}

@Composable
fun PrescriptionScreen(viewModel: PatientViewModel, nav: NavController, id: Int) {
    Screen("Prescription", onBack = { nav.popBackStack() }) {
        Loaded(viewModel.prescriptions, viewModel.loadError, viewModel::refresh) { all ->
            val prescription = all.find { it.id == id }
            ScreenList {
                if (prescription == null) {
                    item { Note("This prescription was not found.") }
                    return@ScreenList
                }
                prescriptionDetails(prescription)
                when (prescription.status) {
                    PrescriptionStatus.ACTIVE -> {
                        val missing = prescription.items.filter { it.packs > it.medicine.stock }
                        items(missing) { Warning("${it.medicine.title} is out of stock right now. Please try again later.") }
                        item {
                            MainButton("Order for ${rupees(prescription.total)}", enabled = missing.isEmpty()) {
                                nav.navigate("checkout/${prescription.id}")
                            }
                        }
                    }
                    PrescriptionStatus.ORDERED, PrescriptionStatus.COLLECTED -> item {
                        MainButton(if (prescription.status == PrescriptionStatus.ORDERED) "Show QR code" else "See order") {
                            nav.navigate("order/${prescription.orderId}")
                        }
                    }
                    PrescriptionStatus.EXPIRED -> item { Text("This prescription can no longer be used. Please see your doctor again.") }
                }
            }
        }
    }
}
