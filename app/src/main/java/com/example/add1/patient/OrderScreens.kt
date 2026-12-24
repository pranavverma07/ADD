package com.example.add1.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.add1.R
import com.example.add1.shared.OrderStatus
import com.example.add1.ui.Card
import com.example.add1.ui.ConfirmDialog
import com.example.add1.ui.Gap
import com.example.add1.ui.Journey
import com.example.add1.ui.Line
import com.example.add1.ui.Loaded
import com.example.add1.ui.Note
import com.example.add1.ui.Screen
import com.example.add1.ui.ScreenList
import com.example.add1.ui.SecondButton
import com.example.add1.ui.StatusTag
import com.example.add1.ui.Step
import com.example.add1.ui.Symbol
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
                    Card(onClick = { nav.navigate("order/${order.id}") }, picture = { Symbol(R.drawable.ic_bag) }) {
                        Text(order.items.joinToString { it.name }, style = MaterialTheme.typography.titleMedium)
                        Note("${dayAndTime(order.createdAt)}, ${rupees(order.total)}")
                        Gap(2)
                        OrderStatusTag(order.status)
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
                if (order.prescriptionId != null && order.status == OrderStatus.READY) item { Journey(Step.COLLECT) }
                item {
                    Ticket(
                        top = {
                            when (order.status) {
                                OrderStatus.READY -> {
                                    Text("Scan this at the kiosk", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                                    QrCode(order.pickupCode, Modifier.widthIn(max = 240.dp))
                                    Text(pickupCode(order.pickupCode), style = MaterialTheme.typography.headlineMedium)
                                    Note("Or type this code. It works once, so don't share it.", align = TextAlign.Center)
                                }
                                OrderStatus.COLLECTED -> {
                                    Symbol(R.drawable.ic_check, 72.dp)
                                    Text("You collected this order", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                                    order.collectedAt?.let { Note(dayAndTime(it)) }
                                }
                                OrderStatus.CANCELLED -> {
                                    Symbol(R.drawable.ic_bag, 72.dp, attention = true)
                                    Text("This order was cancelled", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                                }
                            }
                        },
                        bottom = {
                            order.items.forEach { Line("${it.name} × ${it.packs}", rupees(it.price * it.packs)) }
                            Line("Total", rupees(order.total), strong = true)
                            Note("${order.payment.label} (demo payment), ${dayAndTime(order.createdAt)}")
                        },
                    )
                }
                order.prescriptionId?.let {
                    item { SecondButton("See prescription", Modifier.fillMaxWidth()) { nav.navigate("prescription/$it") } }
                }
                if (order.status == OrderStatus.READY) {
                    item {
                        TextButton(onClick = { cancelling = true }, Modifier.fillMaxWidth(), enabled = !viewModel.busy) { Text("Cancel order") }
                    }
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

/** A paper ticket: [top] and [bottom] are separated by a dotted line with a notch at both ends. */
@Composable
private fun Ticket(top: @Composable ColumnScope.() -> Unit, bottom: @Composable ColumnScope.() -> Unit) {
    var tear by remember { mutableStateOf(0f) }
    val line = MaterialTheme.colorScheme.outlineVariant
    val shape = remember(tear) {
        GenericShape { size, _ ->
            val corner = CornerRadius(size.width * 0.06f)
            addRoundRect(RoundRect(Rect(Offset.Zero, size), corner))
            if (tear > 0f) {
                val notches = Path().apply {
                    addOval(Rect(Offset(0f, tear), size.width * 0.03f))
                    addOval(Rect(Offset(size.width, tear), size.width * 0.03f))
                }
                op(this, notches, PathOperation.Difference)
            }
        }
    }
    Surface(shape = shape, border = BorderStroke(1.dp, line), modifier = Modifier.fillMaxWidth()) {
        Column {
            Column(
                Modifier.fillMaxWidth().padding(20.dp), content = top,
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            )
            Canvas(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp).onPlaced { tear = it.positionInParent().y }) {
                val dots = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
                drawLine(line, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx(), pathEffect = dots)
            }
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = bottom)
        }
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
