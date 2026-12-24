package com.example.add1.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.add1.R
import com.example.add1.shared.Medicine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- the journey ----------

enum class Step(val label: String, @DrawableRes val icon: Int) {
    DOCTOR("Doctor", R.drawable.ic_doctor),
    PRESCRIPTION("Prescription", R.drawable.ic_prescription),
    PAY("Pay", R.drawable.ic_pay),
    COLLECT("Collect", R.drawable.ic_collect),
}

/** Where a patient is on the way from the doctor to the medicines. Without [now], it only shows the way. */
@Composable
fun Journey(now: Step?, modifier: Modifier = Modifier) {
    val steps = Step.values()
    val said = if (now == null) steps.joinToString(", then ") { it.label } else "Step ${now.ordinal + 1} of ${steps.size}: ${now.label}"
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }) {
        steps.forEach { step ->
            val done = now != null && step < now
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Track(visible = step != steps.first(), done = now != null && step <= now, Modifier.weight(1f))
                    StepCircle(step, done, current = step == now)
                    Track(visible = step != steps.last(), done, Modifier.weight(1f))
                }
                Text(
                    step.label, style = MaterialTheme.typography.labelSmall, softWrap = false,
                    color = if (step == now || now == null) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

@Composable
private fun Track(visible: Boolean, done: Boolean, modifier: Modifier) {
    val color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(modifier.height(3.dp).background(if (visible) color else Color.Transparent))
}

@Composable
private fun StepCircle(step: Step, done: Boolean, current: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (current) colors.primary else colors.primaryContainer,
        contentColor = if (current) colors.onPrimary else colors.primary,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(if (done) R.drawable.ic_check else step.icon), contentDescription = null, Modifier.size(22.dp))
        }
    }
}

// ---------- medicines ----------

private class Tint(val light: Color, val strong: Color)

/** Every kind of medicine has its own colour, so that packs are easy to tell apart. */
private fun tintOf(category: String) = when (category) {
    "Pain & fever" -> Tint(Color(0xFFFFE3E3), Color(0xFFF08589))
    "Allergy & cold" -> Tint(Color(0xFFE0EDF9), Color(0xFF5E9BD1))
    "Stomach" -> Tint(Color(0xFFFCEDCF), Color(0xFFE0A03C))
    "Vitamins" -> Tint(Color(0xFFE4F2DA), Color(0xFF7DB35C))
    "Antibiotics" -> Tint(Color(0xFFEBE5F8), Color(0xFF9079CC))
    else -> Tint(Color(0xFFD5EFEB), Color(0xFF3F9C91))
}

/** A small drawing of the pack: a strip of tablets, a strip of lozenges, or a sachet. */
@Composable
fun PackPicture(medicine: Medicine, size: Dp = 64.dp) {
    val tint = tintOf(medicine.category)
    Canvas(Modifier.size(size).background(tint.light, RoundedCornerShape(16.dp))) {
        rotate(-14f) { if (medicine.unit == "sachet") sachet(tint) else strip(tint, round = medicine.unit == "lozenge") }
    }
}

private fun DrawScope.strip(tint: Tint, round: Boolean) {
    val unit = size.width / 64f
    val pack = Size(34 * unit, 44 * unit)
    val corner = Offset((size.width - pack.width) / 2, (size.height - pack.height) / 2)
    drawRoundRect(Color.White, corner, pack, CornerRadius(5 * unit))
    val pill = if (round) Size(10 * unit, 10 * unit) else Size(12 * unit, 8 * unit)
    for (row in 0..2) for (column in 0..1) {
        val centre = corner + Offset(pack.width * (0.27f + 0.46f * column), pack.height * (0.2f + 0.3f * row))
        val start = centre - Offset(pill.width / 2, pill.height / 2)
        drawRoundRect(tint.strong, start, pill, CornerRadius(pill.height / 2))
        if (!round) drawLine(Color.White, centre - Offset(0f, pill.height / 2), centre + Offset(0f, pill.height / 2), 1.2f * unit)
    }
}

private fun DrawScope.sachet(tint: Tint) {
    val unit = size.width / 64f
    val pack = Size(32 * unit, 42 * unit)
    val corner = Offset((size.width - pack.width) / 2, (size.height - pack.height) / 2)
    drawRoundRect(Color.White, corner, pack, CornerRadius(3 * unit))
    drawRect(tint.strong, corner + Offset(0f, 5 * unit), Size(pack.width, 3 * unit))
    drawCircle(tint.strong, 8 * unit, corner + Offset(pack.width / 2, pack.height * 0.6f))
}

// ---------- doses ----------

enum class DoseTime(val label: String, @DrawableRes val icon: Int) {
    MORNING("Morning", R.drawable.ic_morning),
    AFTERNOON("Afternoon", R.drawable.ic_afternoon),
    NIGHT("Night", R.drawable.ic_night),
}

/** How many to take in the morning, in the afternoon and at night, side by side. */
@Composable
fun DoseStrip(morning: Int, afternoon: Int, night: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(morning, afternoon, night).zip(DoseTime.values()).forEach { (count, time) ->
            Surface(
                color = if (count > 0) colors.primaryContainer else colors.background,
                contentColor = if (count > 0) colors.onPrimaryContainer else colors.onSurfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${time.label}: ${if (count == 0) "none" else "$count"}" },
            ) {
                Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(time.icon), contentDescription = null, Modifier.size(20.dp))
                        Text(if (count == 0) "–" else "$count", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(time.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

// ---------- people, dates and symbols ----------

/** The first letters of a name in a circle. */
@Composable
fun Avatar(name: String, size: Dp = 52.dp) {
    val letters = name.removePrefix("Dr. ").split(" ").filter { it.isNotEmpty() }.let { it.take(1) + it.drop(1).takeLast(1) }
        .joinToString("") { it.take(1).uppercase() }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).background(colors.primaryContainer, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(letters, color = colors.primary, style = if (size > 60.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
    }
}

/** A symbol on a light round background. */
@Composable
fun Symbol(@DrawableRes icon: Int, size: Dp = 48.dp, attention: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).background(if (attention) colors.tertiaryContainer else colors.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(size / 2), tint = if (attention) colors.tertiary else colors.primary)
    }
}

private val MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

/** The day of a visit as a calendar page. The card next to it also has the date as text. */
@Composable
fun CalendarPage(date: String) {
    val day = LocalDate.parse(date.take(10))
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.clearAndSetSemantics {}) {
        Column(Modifier.widthIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleLarge)
            Text(day.format(MONTH), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** One day to choose from when booking. */
@Composable
fun DayChoice(date: String, selected: Boolean, onClick: () -> Unit) {
    val value = LocalDate.parse(date)
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected, onClick = onClick, shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primary else colors.surface,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            Modifier.widthIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 10.dp).clearAndSetSemantics { contentDescription = day(date) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(day(date).take(3), style = MaterialTheme.typography.labelMedium)
            Text("${value.dayOfMonth}", style = MaterialTheme.typography.titleLarge)
            Text(value.format(MONTH), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** For a list with nothing in it: what will appear here, and optionally what to do about it. */
@Composable
fun Empty(@DrawableRes icon: Int, title: String, text: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Symbol(icon, 88.dp)
        Gap()
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Gap()
        action()
    }
}
