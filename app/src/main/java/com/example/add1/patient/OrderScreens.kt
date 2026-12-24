package com.example.add1.patient

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.add1.shared.OrderStatus
import com.example.add1.ui.Card
import com.example.add1.ui.ConfirmDialog
import com.example.add1.ui.Line
import com.example.add1.ui.Loaded
import com.example.add1.ui.Note
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.StatusTag
import com.example.add1.ui.Tone
import com.example.add1.ui.dayAndTime
import com.example.add1.ui.pickupCode
import com.example.add1.ui.rupees
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun OrdersScreen(viewModel: PatientViewModel, nav: NavController) {
    Screen("Orders", onBack = { nav.popBackStack() }) {
        Loaded(viewModel.orders, viewModel.loadError, viewModel::refresh) { orders ->
            ScreenList {
                if (orders.isEmpty()) item { Note("You have not ordered anything yet.") }
                items(orders, key = { it.id }) { order ->
                    Card(onClick = { nav.navigate("order/${order.id}") }) {
                        OrderStatusTag(order.status)
                        Text(order.items.joinToString { it.name }, style = MaterialTheme.typography.titleMedium)
                        Note("${dayAndTime(order.createdAt)}, ${rupees(order.total)}")
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStatusTag(status: OrderStatus) = when (status) {
    OrderStatus.READY -> StatusTag("Ready to collect", Tone.GOOD)
    OrderStatus.COLLECTED -> StatusTag("Collected", Tone.QUIET)
    OrderStatus.CANCELLED -> StatusTag("Cancelled", Tone.ATTENTION)
}

@Composable
fun OrderScreen(viewModel: PatientViewModel, nav: NavController, id: Int) {
    var cancelling by remember { mutableStateOf(false) }
    Screen("Order #$id", onBack = { nav.popBackStack() }) {
        Loaded(viewModel.orders, viewModel.loadError, viewModel::refresh) { orders ->
            val order = orders.find { it.id == id }
            ScreenList {
                if (order == null) {
                    item { Note("This order was not found.") }
                    return@ScreenList
                }
                item {
                    when (order.status) {
                        OrderStatus.READY -> Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Scan this at the kiosk", style = MaterialTheme.typography.titleLarge)
                            QrCode(order.pickupCode, Modifier.widthIn(max = 260.dp))
                            Text(pickupCode(order.pickupCode), style = MaterialTheme.typography.headlineMedium)
                            Note("Or type this code. It works once, so don't share it.")
                        }
                        OrderStatus.COLLECTED -> Card {
                            OrderStatusTag(order.status)
                            Text("You collected this order", style = MaterialTheme.typography.titleLarge)
                            order.collectedAt?.let { Note(dayAndTime(it)) }
                        }
                        OrderStatus.CANCELLED -> Card {
                            OrderStatusTag(order.status)
                            Text("This order was cancelled", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                item {
                    Card {
                        order.items.forEach { Line("${it.name} × ${it.packs}", rupees(it.price * it.packs)) }
                        Line("Total", rupees(order.total), strong = true)
                        Note("${order.payment.label} (demo payment), ${dayAndTime(order.createdAt)}")
                    }
                }
                order.prescriptionId?.let {
                    item { TextButton(onClick = { nav.navigate("prescription/$it") }) { Text("See prescription") } }
                }
                if (order.status == OrderStatus.READY) {
                    item { TextButton(onClick = { cancelling = true }, enabled = !viewModel.busy) { Text("Cancel order") } }
                }
            }
        }
    }
    if (cancelling) {
        ConfirmDialog(
            "Cancel this order?", "The pickup code stops working. If it came from a prescription, you can order it again.",
            "Cancel order", "Keep it", onDismiss = { cancelling = false }, onConfirm = { viewModel.cancelOrder(id) },
        )
    }
}

@Composable
private fun QrCode(text: String, modifier: Modifier = Modifier) {
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 4)) }
    Canvas(modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "QR code for pickup" }) {
        drawRect(Color.White)
        // Whole pixels, or thin light lines would appear between the squares.
        val cell = size.width.toInt() / matrix.width
        val start = (size.width.toInt() - cell * matrix.width) / 2
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (matrix[x, y]) {
                val corner = Offset((start + x * cell).toFloat(), (start + y * cell).toFloat())
                drawRect(Color.Black, corner, Size(cell.toFloat(), cell.toFloat()))
            }
        }
    }
}
