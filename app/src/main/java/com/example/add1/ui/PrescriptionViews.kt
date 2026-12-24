package com.example.add1.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    Card(onClick = onClick) {
        PrescriptionStatusTag(prescription.status)
        Text(prescription.diagnosis, style = MaterialTheme.typography.titleMedium)
        Text(person)
        Note("${fullDay(prescription.issuedAt)}, ${plural(prescription.items.size, "medicine")}")
    }
}

/** The full prescription, the same for patients and doctors. */
fun LazyListScope.prescriptionDetails(prescription: Prescription) {
    item {
        Card {
            PrescriptionStatusTag(prescription.status)
            Text(prescription.diagnosis, style = MaterialTheme.typography.titleLarge)
            Text("${prescription.doctorName}, ${prescription.specialization}")
            Text("For ${prescription.patientName} (ID ${prescription.patientCode})")
            Note("Written ${fullDay(prescription.issuedAt)}, valid until ${fullDay(prescription.validUntil)}")
            if (prescription.advice.isNotBlank()) {
                Gap()
                Text("Doctor's advice", style = MaterialTheme.typography.titleSmall)
                Text(prescription.advice)
            }
        }
    }
    items(prescription.items) { item ->
        Card {
            Text(item.medicine.title, style = MaterialTheme.typography.titleMedium)
            Text(schedule(item.morning, item.afternoon, item.night, item.food))
            Text("For ${plural(item.days, "day")}")
            Note("${plural(item.packs, "pack")} (${item.medicine.packLabel.lowercase()}), ${rupees(item.packs * item.medicine.price)}")
        }
    }
}
