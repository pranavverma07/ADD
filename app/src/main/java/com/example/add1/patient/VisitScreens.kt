package com.example.add1.patient

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.add1.R
import com.example.add1.shared.Appointment
import com.example.add1.shared.AppointmentStatus
import com.example.add1.ui.Avatar
import com.example.add1.ui.CalendarPage
import com.example.add1.ui.Card
import com.example.add1.ui.Choice
import com.example.add1.ui.ConfirmDialog
import com.example.add1.ui.DayChoice
import com.example.add1.ui.DoseTime
import com.example.add1.ui.Empty
import com.example.add1.ui.Field
import com.example.add1.ui.Gap
import com.example.add1.ui.Loaded
import com.example.add1.ui.MainButton
import com.example.add1.ui.Note
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SectionTitle
import com.example.add1.ui.StatusTag
import com.example.add1.ui.Tone
import com.example.add1.ui.day
import com.example.add1.ui.dayAndTime
import com.example.add1.ui.isAhead
import com.example.add1.ui.openTab
import com.example.add1.ui.time

@Composable
fun VisitsScreen(viewModel: PatientViewModel, nav: NavController) {
    var cancelling by remember { mutableStateOf<Appointment?>(null) }
    Screen("Visits") {
        Loaded(viewModel.appointments, viewModel.loadError, viewModel::refresh) { all ->
            val (coming, past) = all.partition { it.status == AppointmentStatus.BOOKED }
            ScreenList(bar = { MainButton("Book a visit", icon = R.drawable.ic_visit) { nav.navigate("doctors") } }) {
                if (coming.isEmpty()) {
                    item { Empty(R.drawable.ic_visit, "No visits booked", "Choose a doctor and a time that suits you.") }
                }
                items(coming, key = { it.id }) { visit ->
                    VisitCard(visit) {
                        if (visit.isAhead()) TextButton(onClick = { cancelling = visit }) { Text("Cancel visit") }
                    }
                }
                if (past.isNotEmpty()) item { SectionTitle("Past visits") }
                items(past.asReversed(), key = { it.id }) { visit ->
                    VisitCard(visit) {
                        visit.prescriptionId?.let {
                            TextButton(onClick = { nav.navigate("prescription/$it") }) { Text("See prescription") }
                        }
                    }
                }
            }
        }
    }
    cancelling?.let { visit ->
        ConfirmDialog(
            "Cancel this visit?", "${visit.doctorName}, ${dayAndTime(visit.start)}. Someone else can then take this time.",
            "Cancel visit", "Keep it", onDismiss = { cancelling = null }, onConfirm = { viewModel.cancelAppointment(visit.id) },
        )
    }
}

@Composable
private fun VisitCard(visit: Appointment, action: @Composable () -> Unit) {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CalendarPage(visit.start)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(visit.doctorName, style = MaterialTheme.typography.titleMedium)
                Note(visit.specialization)
                Text(dayAndTime(visit.start))
                Note(visit.reason)
                Gap(2)
                when (visit.status) {
                    AppointmentStatus.BOOKED -> StatusTag(if (visit.isAhead()) "Booked" else "With the doctor", Tone.GOOD)
                    AppointmentStatus.COMPLETED -> StatusTag("Done", Tone.QUIET)
                    AppointmentStatus.CANCELLED -> StatusTag("Cancelled", Tone.ATTENTION)
                }
            }
        }
        action()
    }
}

@Composable
fun DoctorsScreen(viewModel: PatientViewModel, nav: NavController) {
    Screen("Choose a doctor", onBack = { nav.popBackStack() }) {
        Loaded(viewModel.doctors, viewModel.loadError, viewModel::refresh) { doctors ->
            ScreenList {
                if (doctors.isEmpty()) item { Note("No doctor has joined yet. Please check again later.") }
                items(doctors, key = { it.id }) { doctor ->
                    Card(onClick = { nav.navigate("book/${doctor.id}") }, picture = { Avatar(doctor.name) }) {
                        Text(doctor.name, style = MaterialTheme.typography.titleMedium)
                        Note(doctor.specialization)
                    }
                }
            }
        }
    }
}

@Composable
fun BookScreen(viewModel: PatientViewModel, nav: NavController, doctorId: Int) {
    val doctor = viewModel.doctors?.find { it.id == doctorId }
    var chosenDay by rememberSaveable { mutableStateOf<String?>(null) }
    var chosenTime by rememberSaveable { mutableStateOf<String?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(doctorId) { viewModel.loadSlots(doctorId) }

    Screen(doctor?.name ?: "Book a visit", doctor?.specialization, onBack = { nav.popBackStack() }) {
        Loaded(viewModel.slots, viewModel.slotsError, { viewModel.loadSlots(doctorId) }) { slots ->
            val free = slots.filter { it.times.isNotEmpty() }
            val day = free.find { it.date == chosenDay } ?: free.firstOrNull()
            val time = chosenTime.takeIf { day != null && it in day.times }
            val book: @Composable ColumnScope.() -> Unit = {
                if (time != null && reason.isBlank()) Note("Write the reason for your visit to continue.")
                MainButton(
                    if (time == null) "Choose a time" else "Book ${dayAndTime("${day?.date}T$time")}",
                    enabled = time != null && reason.isNotBlank(), busy = viewModel.busy,
                ) {
                    viewModel.book(doctorId, "${day?.date}T$time", reason) { nav.openTab("visits") }
                }
            }
            ScreenList(bar = book.takeIf { day != null }) {
                if (day == null) {
                    item { Note("${doctor?.name ?: "This doctor"} has no free time in the next seven days.") }
                    return@ScreenList
                }
                item { SectionTitle("Day") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        free.forEach { DayChoice(it.date, it == day) { chosenDay = it.date } }
                    }
                }
                val (morning, afternoon) = day.times.partition { it < "13:00" }
                if (morning.isNotEmpty()) item { Times(DoseTime.MORNING, morning, time) { chosenTime = it } }
                if (afternoon.isNotEmpty()) item { Times(DoseTime.AFTERNOON, afternoon, time) { chosenTime = it } }
                item { SectionTitle("Reason for the visit") }
                item { Field("For example: fever for two days", reason, { reason = it }, lines = 2) }
            }
        }
    }
}

@Composable
private fun Times(part: DoseTime, times: List<String>, chosen: String?, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(part.icon), contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(part.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        }
        times.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { Choice(time(it), it == chosen, Modifier.weight(1f)) { onChoose(it) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
