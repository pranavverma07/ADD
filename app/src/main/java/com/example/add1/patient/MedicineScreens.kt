package com.example.add1.patient

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.add1.shared.Medicine
import com.example.add1.shared.PaymentMethod
import com.example.add1.ui.Card
import com.example.add1.ui.Choice
import com.example.add1.ui.Field
import com.example.add1.ui.Line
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
import com.example.add1.ui.matches
import com.example.add1.ui.plural
import com.example.add1.ui.repeatedIngredients
import com.example.add1.ui.rupees
import java.util.UUID

@Composable
fun MedicinesScreen(viewModel: PatientViewModel, nav: NavController) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val cart = viewModel.cartLines

    Screen("Medicines") {
        Loaded(viewModel.medicines, viewModel.loadError, viewModel::refresh) { medicines ->
            val found = medicines.filter { it.matches(search) && (category == null || it.category == category) }
            Column {
                ScreenList(Modifier.weight(1f)) {
                    item { Field("Search by name or problem", search, { search = it }, imeAction = ImeAction.Search) }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice("All", category == null) { category = null }
                            medicines.map { it.category }.distinct().forEach {
                                Choice(it, category == it) { category = it }
                            }
                        }
                    }
                    if (found.isEmpty()) item { Note("No medicine matches. Try another word or category.") }
                    items(found, key = { it.id }) { MedicineCard(it, viewModel, nav) }
                }
                if (cart.isNotEmpty()) {
                    Surface(shadowElevation = 8.dp) {
                        MainButton(
                            "View cart: ${plural(cart.sumOf { it.second }, "pack")}, ${rupees(cart.total())}",
                            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        ) { nav.navigate("cart") }
                    }
                }
            }
        }
    }
}

private fun List<Pair<Medicine, Int>>.total() = sumOf { (medicine, packs) -> medicine.price * packs }

@Composable
private fun MedicineCard(medicine: Medicine, viewModel: PatientViewModel, nav: NavController) {
    Card {
        Text(medicine.title, style = MaterialTheme.typography.titleMedium)
        Text(medicine.uses, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(rupees(medicine.price), style = MaterialTheme.typography.titleMedium)
                Note(medicine.packLabel)
            }
            val packs = viewModel.inCart(medicine)
            when {
                medicine.prescriptionOnly -> SecondButton("See a doctor") { nav.navigate("doctors") }
                medicine.stock == 0 -> StatusTag("Out of stock", Tone.QUIET)
                packs == 0 -> SecondButton("Add to cart") { viewModel.setPacks(medicine, 1) }
                else -> PackStepper(medicine, packs, viewModel)
            }
        }
        if (medicine.prescriptionOnly) StatusTag("Needs a prescription", Tone.ATTENTION)
    }
}

@Composable
private fun PackStepper(medicine: Medicine, packs: Int, viewModel: PatientViewModel) {
    Stepper(packs, 0..minOf(medicine.maxPacks, medicine.stock), "packs of ${medicine.title}") { viewModel.setPacks(medicine, it) }
}

@Composable
fun CartScreen(viewModel: PatientViewModel, nav: NavController) {
    val cart = viewModel.cartLines
    Screen("Cart", onBack = { nav.popBackStack() }) {
        ScreenList {
            if (cart.isEmpty()) {
                item { Note("Your cart is empty.") }
                item { SecondButton("Browse medicines") { nav.popBackStack() } }
                return@ScreenList
            }
            items(cart, key = { it.first.id }) { (medicine, packs) ->
                Card {
                    Text(medicine.title, style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rupees(medicine.price * packs))
                            Note(medicine.packLabel)
                        }
                        PackStepper(medicine, packs, viewModel)
                    }
                    if (packs == medicine.maxPacks) Note("This is the most you can buy without a prescription.")
                }
            }
            items(repeatedIngredients(cart.map { it.first })) { Warning("$it Taking them together can be an overdose.") }
            item { Line("Total", rupees(cart.total()), strong = true) }
            item { MainButton("Go to payment") { nav.navigate("checkout") } }
        }
    }
}

/** Pays for the cart, or for everything on a prescription. */
@Composable
fun CheckoutScreen(viewModel: PatientViewModel, nav: NavController, prescriptionId: Int?) {
    val requestId = rememberSaveable { UUID.randomUUID().toString() }
    var payment by rememberSaveable { mutableStateOf(PaymentMethod.UPI) }
    val prescription = viewModel.prescriptions?.find { it.id == prescriptionId }
    val lines = if (prescriptionId == null) viewModel.cartLines else prescription?.items.orEmpty().map { it.medicine to it.packs }

    Screen("Payment", onBack = { nav.popBackStack() }) {
        ScreenList {
            item {
                Card {
                    lines.forEach { (medicine, packs) -> Line("${medicine.title} × $packs", rupees(medicine.price * packs)) }
                    Line("Total", rupees(lines.total()), strong = true)
                }
            }
            item { SectionTitle("Pay with") }
            item {
                Column(Modifier.selectableGroup()) {
                    PaymentMethod.values().forEach { method ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(payment == method, role = Role.RadioButton) { payment = method }
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = payment == method, onClick = null)
                            Text(method.label)
                        }
                    }
                }
            }
            item { Note("This is a demo. No money is taken and you are not asked for card or UPI details.") }
            item {
                MainButton("Pay ${rupees(lines.total())}", enabled = lines.isNotEmpty(), busy = viewModel.busy) {
                    viewModel.order(requestId, prescriptionId, payment) { order ->
                        // Going back from the QR code should lead home, not to the payment page.
                        nav.navigate("order/${order.id}") { popUpTo("home") }
                    }
                }
            }
        }
    }
}
