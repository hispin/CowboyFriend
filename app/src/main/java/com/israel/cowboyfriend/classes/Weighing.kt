package com.israel.cowboyfriend.classes

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** why an animal was weighed; [stored] is the word of the column kind of the table weighings (supabase/weighings.sql) */
enum class WeighingKind(val stored: String) {
    BIRTH("birth"),
    WEANING("weaning"),
    REGULAR("regular");

    companion object {
        //a word that is not known (a newer version of the app) is an ordinary weighing
        fun fromStored(word: String?): WeighingKind = entries.firstOrNull { it.stored == word } ?: REGULAR
    }
}

/**
 * one weighing of an animal: the day ([weighedAt], milliseconds), the weight in kilograms and why it was weighed. [id] is a uuid that is made on the
 * phone (so a second try of the sending writes the same row), [animalId] is the id of the row of the animal. an animal keeps all its weighings
 * (Cow.weighings), so its growth can be worked out (see [Weighings.dailyGain])
 */
data class Weighing(
    var id: String? = null,
    var animalId: Int? = null,
    val weighedAt: Long,
    val weightKg: Double,
    val kind: WeighingKind = WeighingKind.REGULAR,
    var recordedBy: String? = null,
    var recordedAt: Long? = null
)

/**
 * all the weighings of an animal in a few numbers: from [first] to [last] it gained [gain] kilograms (negative when it lost weight) in [days] calendar
 * days, [dailyGain] a day on the average (null when both are of the same day)
 */
data class WeighingSummary(val first: Weighing, val last: Weighing, val gain: Double, val days: Long, val dailyGain: Double?)

/** the rules of the weighings, without the screen and without the database (so they are tested on their own) */
object Weighings {

    //the limits of a weight: inside the check of the table; the highest one is of the species of the app (Species.kt)
    const val MIN_KG = 0.5
    const val MAX_KG = com.israel.cowboyfriend.species.Species.MAX_WEIGHT_KG

    //the weight that the user typed ("35", "35.5" or "35,5"), kept with one digit after the point; null when it is not a weight in the limits
    fun parseKg(text: String?): Double? {
        val number = text?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return null
        if (number.isNaN() || number < MIN_KG || number > MAX_KG) return null
        return (number * 10).roundToInt() / 10.0
    }

    //a weight as it is shown: "314", or "35.5" when it has a part of a kilogram
    fun kgText(weight: Double): String =
        if (weight % 1.0 == 0.0) weight.toLong().toString() else String.format(Locale.US, "%.1f", weight)

    //the latest first; two of the same day: the one that was recorded later first
    fun newestFirst(list: List<Weighing>): List<Weighing> =
        list.sortedWith(compareByDescending<Weighing> { it.weighedAt }.thenByDescending { it.recordedAt ?: 0L })

    fun latest(list: List<Weighing>): Weighing? = newestFirst(list).firstOrNull()

    /**
     * the average gain in kilograms a day between two weighings (negative when the animal lost weight), by the calendar days between them; null when
     * both are of the same day or [newer] is not after [older]
     */
    fun dailyGain(older: Weighing, newer: Weighing, zone: ZoneId = ZoneId.systemDefault()): Double? {
        val days = daysBetween(older, newer, zone)
        if (days < 1) return null
        return (newer.weightKg - older.weightKg) / days
    }

    /** the summary from the earliest weighing to the latest one; null when there are less than two */
    fun summary(list: List<Weighing>, zone: ZoneId = ZoneId.systemDefault()): WeighingSummary? {
        if (list.size < 2) return null
        val sorted = newestFirst(list)
        val first = sorted.last()
        val last = sorted.first()
        //the difference is kept with one digit after the point, like the weights
        val gain = ((last.weightKg - first.weightKg) * 10).roundToInt() / 10.0
        return WeighingSummary(first, last, gain, daysBetween(first, last, zone), dailyGain(first, last, zone))
    }

    private fun daysBetween(older: Weighing, newer: Weighing, zone: ZoneId): Long {
        fun day(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(day(older.weighedAt), day(newer.weighedAt))
    }

    /**
     * the weighings of the ranch as they are known now: the rows of the server, with the ones that were saved on the phone and are not sent yet
     * ([waiting], they win over the row of the server), without the ones that were deleted on the phone ([deleted])
     */
    fun merge(server: List<Weighing>, waiting: List<Weighing>, deleted: Set<String>): List<Weighing> {
        val waitingIds = waiting.mapNotNull { it.id }.toSet()
        return (waiting + server.filter { it.id !in waitingIds }).filter { it.id !in deleted }
    }
}
