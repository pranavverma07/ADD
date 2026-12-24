package com.example.add1.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.example.add1.ui.Loaded
import com.example.add1.ui.MainButton
import com.example.add1.ui.Note
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SectionTitle
import com.example.add1.ui.SignedInApp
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
    Tab("visits", "Visits") { rememberVectorPainter(Icons.Filled.DateRange) },
    Tab("prescriptions", "Prescriptions") { rememberVectorPainter(Icons.Filled.List) },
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
                        Card {
                            Text("Ready to collect", style = MaterialTheme.typography.titleLarge)
                            Text(order.items.joinToString { it.name })
                            Note("Pickup code ${pickupCode(order.pickupCode)}")
                            Gap()
                            MainButton("Show QR code") { nav.navigate("order/${order.id}") }
                        }
                    }
                }
                prescriptions.forEach { prescription ->
                    item(key = "prescription${prescription.id}") {
                        Card {
                            Text("Your prescription is ready", style = MaterialTheme.typography.titleLarge)
                            Text("${plural(prescription.items.size, "medicine")} from ${prescription.doctorName}")
                            Note("Order by ${fullDay(prescription.validUntil)}")
                            Gap()
                            MainButton("See prescription") { nav.navigate("prescription/${prescription.id}") }
                        }
                    }
                }
                if (visit != null) {
                    item(key = "visit") {
                        Card(onClick = { nav.openTab("visits") }) {
                            Text("Next visit", style = MaterialTheme.typography.titleLarge)
                            Text(dayAndTime(visit.start))
                            Note("${visit.doctorName}, ${visit.specialization}")
                        }
                    }
                }
                item { SectionTitle("What do you need?") }
                item {
                    Card(onClick = { nav.navigate("doctors") }) {
                        Text("See a doctor", style = MaterialTheme.typography.titleMedium)
                        Note("Book a visit. Your prescription arrives in this app.")
                    }
                }
                item {
                    Card(onClick = { nav.openTab("medicines") }) {
                        Text("Buy everyday medicines", style = MaterialTheme.typography.titleMedium)
                        Note("For fever, colds, acidity and more. No prescription needed.")
                    }
                }
                if (orders.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            TextButton(onClick = { nav.navigate("orders") }) { Text("All orders") }
                        }
                    }
                }
            }
        }
    }
}
