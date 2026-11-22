package com.israel.cowboyfriend.classes

import java.util.Calendar

/**
 * Who can be the mother of a new calf, and how she is found in the list: by the digits that were typed, or by the number (and the year of birth) that
 * was said. the list is only the living mothers (a first-cow or a cow). it has no screens in it, so it can be tested without a phone.
 */
object MotherSearch {

    //the animals that can be a mother now: a first-cow or a cow that is alive, by number and then by birth day
    fun mothers(animals: List<Cow>): List<Cow> =
        animals.filterIsInstance<Mom>().filter { !it.isCorpse }.sortedWith(compareBy({ it.number }, { it.created_at }))

    /**
     * the mothers whose number starts with the digits of [query] (the list that is shown while the user types); an empty query, or one without any
     * digit, gives all of them. a number can belong to cows of several years, so the same number may be found more than once
     */
    fun filter(mothers: List<Cow>, query: String): List<Cow> {
        val digits = query.filter { it.isDigit() }
        if (digits.isEmpty()) return mothers
        return mothers.filter { it.number?.toString()?.startsWith(digits) == true }
    }

    /**
     * the mothers that a spoken [number] (and the last two digits of the year of birth, when [year] was said) stand for: the cows with exactly that
     * number, narrowed to the year when there is one. one result is the mother, several are chosen from the list, none is an error
     */
    fun byVoice(mothers: List<Cow>, number: Int?, year: Int?): List<Cow> =
        mothers.filter { it.number == number && (year == null || birthYearTwoDigits(it) == year) }

    //the last two digits of the year of birth of [cow], or null when its birth day is not known
    fun birthYearTwoDigits(cow: Cow): Int? {
        val born = cow.created_at ?: return null
        return Calendar.getInstance().apply { timeInMillis = born }.get(Calendar.YEAR) % 100
    }
}
