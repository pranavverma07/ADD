package com.example.add1.doctor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.add1.R
import com.example.add1.shared.Appointment
import com.example.add1.shared.AppointmentStatus
import com.example.add1.ui.Avatar
import com.example.add1.ui.Card
import com.example.add1.ui.ConfirmDialog
import com.example.add1.ui.Empty
import com.example.add1.ui.Field
import com.example.add1.ui.Gap
import com.example.add1.ui.HeaderActions
import com.example.add1.ui.Loaded
import com.example.add1.ui.MainButton
import com.example.add1.ui.Note
import com.example.add1.ui.PrescriptionCard
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SectionTitle
import com.example.add1.ui.SignedInApp
import com.example.add1.ui.Symbol
import com.example.add1.ui.Tab
import com.example.add1.ui.day
import com.example.add1.ui.dayAndTime
import com.example.add1.ui.plural
import com.example.add1.ui.prescriptionDetails
import com.example.add1.ui.time
import java.time.LocalDate

private val tabs = listOf(
    Tab("visits", "Visits") { painterResource(R.drawable.ic_visit) },
    Tab("prescriptions", "Prescriptions") { painterResource(R.drawable.ic_prescription) },
)

@Composable
fun DoctorApp(viewModel: DoctorViewModel, link: String?, onLinkOpened: () -> Unit) {
    SignedInApp(viewModel, tabs, link, onLinkOpened) { nav ->
        composable("visits") { VisitsScreen(viewModel, nav) }
        composable("prescriptions") { PrescriptionsScreen(viewModel, nav) }
        composable("prescription/{id}", listOf(navArgument("id") { type = NavType.IntType })) {
            PrescriptionScreen(viewModel, nav, it.arguments!!.getInt("id"))
        }
        composable("walk-in") { WalkInScreen(viewModel, nav) }
        // "appointment" is left out for a walk-in patient.
        composable(
            "prescribe/{patient}?appointment={appointment}",
            listOf(navArgument("appointment") { type = NavType.IntType; defaultValue = 0 }),
        ) {
            PrescribeScreen(viewModel, nav, it.arguments!!.getString("patient")!!, it.arguments!!.getInt("appointment").takeIf { id -> id != 0 })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisitsScreen(viewModel: DoctorViewModel, nav: NavController) {
    var cancelling by remember { mutableStateOf<Appointment?>(null) }
    var finishing by remember { mutableStateOf<Appointment?>(null) }

    Screen(viewModel.profile.name, viewModel.profile.specialization, actions = { HeaderActions(viewModel, nav) }) {
        Loaded(viewModel.appointments, viewModel.loadError, viewModel::refresh) { all ->
            val coming = all.filter { it.status == AppointmentStatus.BOOKED }
            ScreenList {
                item {
                    Card(onClick = { nav.navigate("walk-in") }, picture = { Symbol(R.drawable.ic_walk_in) }) {
                        Text("Walk-in patient", style = MaterialTheme.typography.titleMedium)
                        Note("Prescribe with just the patient ID.")
                    }
                }
                if (coming.isEmpty()) {
                    item { Empty(R.drawable.ic_visit, "No visits booked", "You get a notification when a patient books one.") }
                }
                coming.groupBy { it.start.substringBefore("T") }.forEach { (date, visits) ->
                    item(key = date) {
                        SectionTitle("${if (date == LocalDate.now().toString()) "Today" else day(date)}: ${plural(visits.size, "visit")}")
                    }
                    items(visits, key = { it.id }) { visit ->
                        Card {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(visit.patientName)
                                Column(Modifier.weight(1f)) {
                                    Text(visit.patientName, style = MaterialTheme.typography.titleMedium)
                                    Note("Patient ID ${visit.patientCode}")
                                }
                                Text(time(visit.start), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Gap(4)
                            Text(visit.reason)
                            Gap()
                            MainButton("Write prescription", icon = R.drawable.ic_prescription) { nav.navigate("prescribe/${visit.patientCode}?appointment=${visit.id}") }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = { finishing = visit }) { Text("No medicine needed") }
                                TextButton(onClick = { cancelling = visit }) { Text("Cancel visit") }
                            }
                        }
                    }
                }
            }
        }
    }
    cancelling?.let { visit ->
        ConfirmDialog(
            "Cancel this visit?", "${visit.patientName}, ${dayAndTime(visit.start)}. The patient is told right away.",
            "Cancel visit", "Keep it", onDismiss = { cancelling = null }, onConfirm = { viewModel.cancel(visit.id) },
        )
    }
    finishing?.let { visit ->
        ConfirmDialog(
            "Finish without a prescription?", "The visit with ${visit.patientName} is marked as done.",
            "Finish visit", "Go back", onDismiss = { finishing = null }, onConfirm = { viewModel.complete(visit.id) },
        )
    }
}

@Composable
private fun WalkInScreen(viewModel: DoctorViewModel, nav: NavController) {
    var code by rememberSaveable { mutableStateOf("") }
    val find = {
        viewModel.findPatient(code.trim()) { nav.navigate("prescribe/${it.code}") { popUpTo("visits") } }
    }
    Screen("Walk-in patient", onBack = { nav.popBackStack() }) {
        ScreenList {
            item { Text("Ask for the patient ID. It is on the home screen of the patient's app.") }
            item { Field("Patient ID", code, { code = it }, keyboard = KeyboardType.Number, imeAction = ImeAction.Done, onDone = find) }
            item { MainButton("Continue", enabled = code.isNotBlank(), busy = viewModel.busy, onClick = find) }
        }
    }
}

@Composable
private fun PrescriptionsScreen(viewModel: DoctorViewModel, nav: NavController) {
    Screen("Prescriptions") {
        Loaded(viewModel.prescriptions, viewModel.loadError, viewModel::refresh) { prescriptions ->
            ScreenList {
                if (prescriptions.isEmpty()) {
                    item { Empty(R.drawable.ic_prescription, "No prescriptions yet", "Prescriptions you write are listed here.") }
                }
                items(prescriptions, key = { it.id }) {
                    PrescriptionCard(it, person = it.patientName) { nav.navigate("prescription/${it.id}") }
                }
            }
        }
    }
}

@Composable
private fun PrescriptionScreen(viewModel: DoctorViewModel, nav: NavController, id: Int) {
    Screen("Prescription", onBack = { nav.popBackStack() }) {
        Loaded(viewModel.prescriptions, viewModel.loadError, viewModel::refresh) { all ->
            ScreenList {
                val prescription = all.find { it.id == id }
                if (prescription == null) item { Note("This prescription was not found.") } else prescriptionDetails(prescription)
            }
        }
    }
}
