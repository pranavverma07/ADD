package com.example.add1.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.add1.R
import com.example.add1.shared.Food
import com.example.add1.shared.Prescription
import com.example.add1.shared.PrescriptionStatus

/** "1 morning, 1 night, after food" */
fun schedule(morning: Int, afternoon: Int, night: Int, food: Food): String =
    listOf(morning to "morning", afternoon to "afternoon", night to "night")
        .filter { it.first > 0 }
        .joinToString { "${it.first} ${it.second}" } + ", " + food.label.lowercase()

@Composable
fun PrescriptionStatusTag(status: PrescriptionStatus) = when (status) {
    PrescriptionStatus.ACTIVE -> StatusTag("Ready to order", Tone.GOOD)
    PrescriptionStatus.ORDERED -> StatusTag("Waiting at the kiosk", Tone.GOOD)
    PrescriptionStatus.COLLECTED -> StatusTag("Collected", Tone.QUIET)
    PrescriptionStatus.EXPIRED -> StatusTag("Expired", Tone.ATTENTION)
}

/** [person] is the doctor for patients, and the patient for doctors. */
@Composable
fun PrescriptionCard(prescription: Prescription, person: String, onClick: () -> Unit) {
    Card(onClick = onClick, picture = { Symbol(R.drawable.ic_prescription) }) {
        Text(prescription.diagnosis, style = MaterialTheme.typography.titleMedium)
        Text(person)
        Note("${fullDay(prescription.issuedAt)}, ${plural(prescription.items.size, "medicine")}")
        Gap(2)
        PrescriptionStatusTag(prescription.status)
    }
}

/** The full prescription, the same for patients and doctors. */
fun LazyListScope.prescriptionDetails(prescription: Prescription) {
    item {
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(prescription.doctorName)
                Column(Modifier.weight(1f)) {
                    Text(prescription.doctorName, style = MaterialTheme.typography.titleMedium)
                    Note(prescription.specialization)
                }
            }
            Divider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            PrescriptionStatusTag(prescription.status)
            Text(prescription.diagnosis, style = MaterialTheme.typography.titleLarge)
            Text("For ${prescription.patientName} (ID ${prescription.patientCode})")
            Note("Written ${fullDay(prescription.issuedAt)}, valid until ${fullDay(prescription.validUntil)}")
        }
    }
    if (prescription.advice.isNotBlank()) {
        item {
            Card(picture = { Symbol(R.drawable.ic_advice) }) {
                Text("Doctor's advice", style = MaterialTheme.typography.titleSmall)
                Text(prescription.advice)
            }
        }
    }
    item { SectionTitle(plural(prescription.items.size, "medicine")) }
    items(prescription.items) { item ->
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PackPicture(item.medicine, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(item.medicine.title, style = MaterialTheme.typography.titleMedium)
                    Text("${item.food.label}, for ${plural(item.days, "day")}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Gap()
            DoseStrip(item.morning, item.afternoon, item.night)
            Gap(4)
            Line("${plural(item.packs, "pack")} (${item.medicine.packLabel.lowercase()})", rupees(item.packs * item.medicine.price), quiet = true)
        }
    }
}
