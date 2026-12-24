package com.example.add1.doctor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.add1.data.ApiException
import com.example.add1.shared.Food
import com.example.add1.shared.Medicine
import com.example.add1.shared.NewPrescription
import com.example.add1.ui.Card
import com.example.add1.ui.Choice
import com.example.add1.ui.ConfirmDialog
import com.example.add1.ui.Field
import com.example.add1.ui.Loaded
import com.example.add1.ui.MainButton
import com.example.add1.ui.Note
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SecondButton
import com.example.add1.ui.SectionTitle
import com.example.add1.ui.StatusTag
import com.example.add1.ui.Stepper
import com.example.add1.ui.Tone
import com.example.add1.ui.Warning
import com.example.add1.ui.fullDay
import com.example.add1.ui.matches
import com.example.add1.ui.plural
import com.example.add1.ui.repeatedIngredients
import com.example.add1.ui.schedule

@Composable
fun PrescribeScreen(viewModel: DoctorViewModel, nav: NavController, patientCode: String, appointmentId: Int?) {
    val draft = viewModel<PrescriptionDraft>()
    var picking by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val patient = draft.patient
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        if (draft.patient != null) return@LaunchedEffect
        error = null
        try {
            draft.patient = viewModel.patient(patientCode)
        } catch (e: ApiException) {
            error = e.message
        }
    }

    val leave = { if (draft.isEmpty) nav.popBackStack() else leaving = true }
    BackHandler(enabled = !picking && !draft.isEmpty) { leaving = true }

    if (picking) {
        MedicinePicker(viewModel, draft.items.map { it.medicine.id }, onBack = { picking = false }) {
            draft.items.add(DraftItem(it))
            picking = false
        }
        return
    }

    Screen(patient?.name ?: "Patient", "Patient ID $patientCode", onBack = { leave() }) {
        Loaded(patient, error, { attempt++ }) { patient ->
            ScreenList {
                if (patient.history.isNotEmpty()) {
                    item {
                        Card {
                            Text("Earlier prescriptions", style = MaterialTheme.typography.titleMedium)
                            patient.history.take(3).forEach { past ->
                                Text(past.diagnosis)
                                Note("${fullDay(past.issuedAt)}: ${past.items.joinToString { it.medicine.title }}")
                            }
                        }
                    }
                }
                item { Field("Diagnosis", draft.diagnosis, { draft.diagnosis = it }) }
                item { SectionTitle("Medicines") }
                itemsIndexed(draft.items, key = { _, item -> item.medicine.id }) { index, item ->
                    DraftCard(item, onChange = { draft.items[index] = it }, onRemove = { draft.items.removeAt(index) })
                }
                items(repeatedIngredients(draft.items.map { it.medicine })) { Warning(it) }
                item { SecondButton("Add medicine", Modifier.fillMaxWidth(), enabled = draft.items.size < 10) { picking = true } }
                item { Field("Advice for the patient (optional)", draft.advice, { draft.advice = it }, lines = 3) }
                item {
                    MainButton("Send prescription", enabled = draft.problem == null, busy = viewModel.busy) { sending = true }
                }
                draft.problem?.let { item { Note(it) } }
            }
        }
    }
    if (sending) {
        ConfirmDialog(
            "Send to ${patient?.name ?: "patient $patientCode"}?",
            draft.items.joinToString("\n\n") {
                "${it.medicine.title}\n${schedule(it.morning, it.afternoon, it.night, it.food)}, for ${plural(it.days, "day")}"
            } + "\n\nIt cannot be changed after you send it.",
            "Send", "Check again", onDismiss = { sending = false },
            onConfirm = {
                viewModel.prescribe(
                    NewPrescription(
                        appointmentId, patientCode.takeIf { appointmentId == null },
                        draft.diagnosis, draft.advice, draft.items.map { it.toItem() },
                    ),
                ) { nav.popBackStack() }
            },
        )
    }
    if (leaving) {
        ConfirmDialog(
            "Discard this prescription?", "It has not been sent.", "Discard", "Keep writing",
            onDismiss = { leaving = false }, onConfirm = { nav.popBackStack() },
        )
    }
}

@Composable
private fun DraftCard(item: DraftItem, onChange: (DraftItem) -> Unit, onRemove: () -> Unit) {
    val name = item.medicine.title
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onRemove) { Text("Remove") }
        }
        DoseRow("Morning", item.morning, 0..4, name) { onChange(item.copy(morning = it)) }
        DoseRow("Afternoon", item.afternoon, 0..4, name) { onChange(item.copy(afternoon = it)) }
        DoseRow("Night", item.night, 0..4, name) { onChange(item.copy(night = it)) }
        DoseRow("Days", item.days, 1..90, name) { onChange(item.copy(days = it)) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Food.values().forEach { food ->
                Choice(if (food == Food.ANY) "Any time" else food.label, item.food == food) {
                    onChange(item.copy(food = food))
                }
            }
        }
        if (item.units > 0) Note("${plural(item.units, item.medicine.unit)} in total, ${plural(item.packs, "pack")} from the kiosk")
        if (item.packs > item.medicine.stock) Warning("The kiosk has only ${plural(item.medicine.stock, "pack")} of this right now.")
    }
}

@Composable
private fun DoseRow(label: String, value: Int, range: IntRange, medicine: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Stepper(value, range, "${label.lowercase()} for $medicine", onChange = onChange)
    }
}

@Composable
private fun MedicinePicker(viewModel: DoctorViewModel, chosen: List<Int>, onBack: () -> Unit, onPick: (Medicine) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    BackHandler(onBack = onBack)
    Screen("Add medicine", onBack = onBack) {
        Loaded(viewModel.medicines, viewModel.loadError, viewModel::refresh) { medicines ->
            val found = medicines.filter { it.id !in chosen && it.matches(search) }
            ScreenList {
                item { Field("Search by name, ingredient or problem", search, { search = it }, imeAction = ImeAction.Search) }
                if (found.isEmpty()) item { Note("No medicine matches.") }
                items(found, key = { it.id }) { medicine ->
                    Card(onClick = { onPick(medicine) }) {
                        Text(medicine.title, style = MaterialTheme.typography.titleMedium)
                        Text(medicine.ingredients.joinToString(), style = MaterialTheme.typography.bodyMedium)
                        Note("${medicine.packLabel}, ${plural(medicine.stock, "pack")} in the kiosk")
                        if (medicine.prescriptionOnly) StatusTag("Prescription only", Tone.ATTENTION)
                    }
                }
            }
        }
    }
}
