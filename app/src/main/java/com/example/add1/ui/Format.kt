package com.example.add1.ui

import com.example.add1.shared.Appointment
import com.example.add1.shared.Medicine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun pattern(text: String) = DateTimeFormatter.ofPattern(text, Locale.ENGLISH)

private val DAY = pattern("EEE d MMM")
private val FULL_DAY = pattern("d MMM yyyy")
private val TIME = pattern("h:mm a")

fun rupees(amount: Int): String = "₹" + "%,d".format(Locale.ENGLISH, amount)

fun plural(count: Int, one: String): String = if (count == 1) "1 $one" else "$count ${one}s"

/** "2026-01-31" to "Sat 31 Jan" */
fun day(date: String): String = LocalDate.parse(date).format(DAY)

/** "2026-01-31" or "2026-01-31T10:30" to "31 Jan 2026" */
fun fullDay(date: String): String = LocalDate.parse(date.take(10)).format(FULL_DAY)

/** "10:30" or "2026-01-31T10:30" to "10:30 AM" */
fun time(value: String): String = LocalTime.parse(value.substringAfter("T")).format(TIME)

/** "2026-01-31T10:30" to "Sat 31 Jan, 10:30 AM" */
fun dayAndTime(value: String): String = LocalDateTime.parse(value).let { "${it.format(DAY)}, ${it.format(TIME)}" }

/** False for a visit whose time has come. It stays booked until the doctor closes it. */
fun Appointment.isAhead(): Boolean = LocalDateTime.parse(start) > LocalDateTime.now()

/** "ABCD2345" to "ABCD-2345", which is easier to read out and type. */
fun pickupCode(code: String): String = code.chunked(4).joinToString("-")

/** One warning for every active ingredient that appears in more than one of [medicines]. */
fun repeatedIngredients(medicines: List<Medicine>): List<String> =
    medicines.flatMap { medicine -> medicine.ingredients.map { it to medicine.title } }
        .groupBy({ it.first }, { it.second })
        .filterValues { it.size > 1 }
        .map { (ingredient, names) ->
            "${names.dropLast(1).joinToString(", ")} and ${names.last()} all contain ${ingredient.lowercase()}."
                .let { if (names.size == 2) it.replace(" all contain ", " both contain ") else it }
        }

/** Finds a medicine by name, problem, category or active ingredient. */
fun Medicine.matches(search: String): Boolean =
    (listOf(title, uses, category) + ingredients).any { it.contains(search.trim(), ignoreCase = true) }
