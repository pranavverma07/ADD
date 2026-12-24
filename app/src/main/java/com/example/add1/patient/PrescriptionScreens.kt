package com.example.add1.patient

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.add1.R
import com.example.add1.shared.PrescriptionStatus
import com.example.add1.ui.Empty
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
                    item {
                        Empty(R.drawable.ic_prescription, "No prescriptions yet", "After a visit, your doctor's prescription appears here and you get a notification.") {
                            SecondButton("See a doctor") { nav.navigate("doctors") }
                        }
                    }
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
            val missing = prescription?.items.orEmpty().filter { it.packs > it.medicine.stock }
            val bar: @Composable ColumnScope.() -> Unit = {
                when (prescription?.status) {
                    PrescriptionStatus.ACTIVE -> MainButton("Order for ${rupees(prescription.total)}", enabled = missing.isEmpty()) {
                        nav.navigate("checkout/${prescription.id}")
                    }
                    PrescriptionStatus.ORDERED -> MainButton("Show QR code", icon = R.drawable.ic_collect) {
                        nav.navigate("order/${prescription.orderId}")
                    }
                    PrescriptionStatus.COLLECTED -> MainButton("See order") { nav.navigate("order/${prescription.orderId}") }
                    PrescriptionStatus.EXPIRED -> {
                        Note("This prescription can no longer be used. Please see your doctor again.")
                        MainButton("See a doctor", icon = R.drawable.ic_doctor) { nav.navigate("doctors") }
                    }
                    null -> {}
                }
            }
            ScreenList(bar = bar.takeIf { prescription != null }) {
                if (prescription == null) {
                    item { Note("This prescription was not found.") }
                    return@ScreenList
                }
                prescriptionDetails(prescription)
                if (prescription.status == PrescriptionStatus.ACTIVE) {
                    items(missing) { Warning("${it.medicine.title} is out of stock right now. Please try again later.") }
                }
            }
        }
    }
}
