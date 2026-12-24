package com.example.add1.patient

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.add1.R
import com.example.add1.shared.AppointmentStatus
import com.example.add1.shared.OrderStatus
import com.example.add1.shared.PrescriptionStatus
import com.example.add1.ui.Card
import com.example.add1.ui.Gap
import com.example.add1.ui.HeaderActions
import com.example.add1.ui.Journey
import com.example.add1.ui.Loaded
import com.example.add1.ui.MainButton
import com.example.add1.ui.Note
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SectionTitle
import com.example.add1.ui.SignedInApp
import com.example.add1.ui.Step
import com.example.add1.ui.Symbol
import com.example.add1.ui.Tab
import com.example.add1.ui.dayAndTime
import com.example.add1.ui.fullDay
import com.example.add1.ui.isAhead
import com.example.add1.ui.openTab
import com.example.add1.ui.pickupCode
import com.example.add1.ui.plural

private val tabs = listOf(
    Tab("home", "Home") { rememberVectorPainter(Icons.Filled.Home) },
    Tab("medicines", "Medicines") { painterResource(R.drawable.ic_medicines) },
    Tab("visits", "Visits") { painterResource(R.drawable.ic_visit) },
    Tab("prescriptions", "Prescriptions") { painterResource(R.drawable.ic_prescription) },
)

private val idArgument = listOf(navArgument("id") { type = NavType.IntType })

@Composable
fun PatientApp(viewModel: PatientViewModel, link: String?, onLinkOpened: () -> Unit) {
    SignedInApp(viewModel, tabs, link, onLinkOpened) { nav ->
        composable("home") { HomeScreen(viewModel, nav) }
        composable("medicines") { MedicinesScreen(viewModel, nav) }
        composable("cart") { CartScreen(viewModel, nav) }
        composable("checkout") { CheckoutScreen(viewModel, nav, prescriptionId = null) }
        composable("checkout/{id}", idArgument) { CheckoutScreen(viewModel, nav, it.arguments!!.getInt("id")) }
        composable("visits") { VisitsScreen(viewModel, nav) }
        composable("doctors") { DoctorsScreen(viewModel, nav) }
        composable("book/{id}", idArgument) { BookScreen(viewModel, nav, it.arguments!!.getInt("id")) }
        composable("prescriptions") { PrescriptionsScreen(viewModel, nav) }
        composable("prescription/{id}", idArgument) { PrescriptionScreen(viewModel, nav, it.arguments!!.getInt("id")) }
        composable("orders") { OrdersScreen(viewModel, nav) }
        composable("order/{id}", idArgument) { OrderScreen(viewModel, nav, it.arguments!!.getInt("id")) }
    }
}

/** Puts the patient's next step first: collect, then order, then the coming visit. */
@Composable
private fun HomeScreen(viewModel: PatientViewModel, nav: NavController) {
    Screen(
        "Hello, ${viewModel.profile.name.substringBefore(" ")}",
        subtitle = "Patient ID ${viewModel.profile.code}",
        actions = { HeaderActions(viewModel, nav) },
    ) {
        Loaded(viewModel.orders, viewModel.loadError, viewModel::refresh) { orders ->
            val ready = orders.filter { it.status == OrderStatus.READY }
            val prescriptions = viewModel.prescriptions.orEmpty().filter { it.status == PrescriptionStatus.ACTIVE }
            val visit = viewModel.appointments.orEmpty().firstOrNull { it.status == AppointmentStatus.BOOKED && it.isAhead() }
            ScreenList {
                ready.forEach { order ->
                    item(key = "order${order.id}") {
                        NextStep(
                            // Everyday medicines are bought without the first two steps.
                            Step.COLLECT.takeIf { order.prescriptionId != null }, "Ready to collect",
                            order.items.joinToString { it.name }, "Pickup code ${pickupCode(order.pickupCode)}",
                            "Show QR code", R.drawable.ic_collect,
                        ) { nav.navigate("order/${order.id}") }
                    }
                }
                prescriptions.forEach { prescription ->
                    item(key = "prescription${prescription.id}") {
                        NextStep(
                            Step.PAY, "Your prescription is ready",
                            "${plural(prescription.items.size, "medicine")} from ${prescription.doctorName}",
                            "Order by ${fullDay(prescription.validUntil)}",
                            "See prescription", R.drawable.ic_prescription,
                        ) { nav.navigate("prescription/${prescription.id}") }
                    }
                }
                if (visit != null) {
                    item(key = "visit") {
                        NextStep(
                            Step.DOCTOR, "Next visit", dayAndTime(visit.start), "${visit.doctorName}, ${visit.specialization}",
                            "See visit", R.drawable.ic_visit,
                        ) { nav.openTab("visits") }
                    }
                }
                if (ready.isEmpty() && prescriptions.isEmpty() && visit == null) {
                    item {
                        Card {
                            Text("From doctor to medicine", style = MaterialTheme.typography.titleLarge)
                            Text("See a doctor, get the prescription here, pay, and collect from the kiosk.")
                            Gap()
                            Journey(now = null)
                        }
                    }
                }
                item { SectionTitle("What do you need?") }
                item {
                    Card(onClick = { nav.navigate("doctors") }, picture = { Symbol(R.drawable.ic_doctor) }) {
                        Text("See a doctor", style = MaterialTheme.typography.titleMedium)
                        Note("Book a visit. Your prescription arrives in this app.")
                    }
                }
                item {
                    Card(onClick = { nav.openTab("medicines") }, picture = { Symbol(R.drawable.ic_bag, attention = true) }) {
                        Text("Buy everyday medicines", style = MaterialTheme.typography.titleMedium)
                        Note("For fever, colds, acidity and more. No prescription needed.")
                    }
                }
                if (orders.isNotEmpty()) {
                    item {
                        Card(onClick = { nav.navigate("orders") }, picture = { Symbol(R.drawable.ic_prescription) }) {
                            Text("All orders", style = MaterialTheme.typography.titleMedium)
                            Note("${plural(orders.size, "order")} so far")
                        }
                    }
                }
            }
        }
    }
}

/** What the patient should do now, and how far along they are. */
@Composable
private fun NextStep(
    step: Step?, title: String, text: String, note: String, button: String, @DrawableRes icon: Int, onClick: () -> Unit,
) {
    Card {
        if (step != null) {
            Journey(step)
            Gap(12)
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text)
        Note(note)
        Gap()
        MainButton(button, icon = icon, onClick = onClick)
    }
}
