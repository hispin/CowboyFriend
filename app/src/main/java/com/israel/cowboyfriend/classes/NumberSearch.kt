package com.israel.cowboyfriend.classes

/** the search of an animal by its number while it is typed */
object NumberSearch {

    /**
     * the animals of [items] whose number (given by [numberOf]) begins with the digits of [typed]: the one with exactly that number first, then the
     * others from the small number up, so "23" shows the card of 23 at the top and below it 230, 231... zeros at the start are ignored
     */
    fun <T> find(items: List<T>, typed: String, numberOf: (T) -> Int?): List<T> {
        val digits = digits(typed)
        if (digits.isEmpty()) return emptyList()
        return items.filter { numberOf(it)?.toString()?.startsWith(digits) == true }
            .sortedWith(compareBy<T> { numberOf(it).toString() != digits }.thenBy { numberOf(it) })
    }

    /** the animals of [items] whose number is exactly the typed one (two animals of different years may share a number) */
    fun <T> exact(items: List<T>, typed: String, numberOf: (T) -> Int?): List<T> {
        val digits = digits(typed)
        return items.filter { numberOf(it)?.toString() == digits }
    }

    /** the number as it is searched: only the digits, without zeros at the start */
    fun digits(typed: String): String =
        typed.filter { it.isDigit() }.let { all -> all.trimStart('0').ifEmpty { all.take(1) } }
}
