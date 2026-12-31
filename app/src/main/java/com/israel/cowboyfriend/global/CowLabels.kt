package com.israel.cowboyfriend.global

import android.content.Context
import com.israel.cowboyfriend.R

/**
 * The cow type and the gender are saved in the database as text. the text in the table is the Hebrew one (the app was
 * only in Hebrew), and it must not depend on the language of the app, so a cow saved in one language is understood in
 * the other. this object turns the saved text into a position (type: 0 calf, 1 first-cow, 2 cow, 3 bull; gender: 0 male,
 * 1 female), the position into the text of the current language to show, and the position back into the saved text.
 * a saved text in English (if any) is understood too.
 */
object CowLabels {

    //the texts saved in the database (do not change them: they are in the existing rows). the first four are the old ones (an old "שור" was a bull: the
    //migration of supabase/cow_stages.sql makes it a "פר", and "שור" is now a steer, a castrated bull); the positions are the ones of the array cow_type
    private val STORED_TYPES = listOf("עגל", "מבכירה", "פרה", "שור", "עגל רביה", "עגלת גידול", "פר")
    private val STORED_GENDERS = listOf("זכר", "נקבה")
    //the first item of the gender options is the "choose" placeholder, so the options start from this position
    private const val GENDER_OPTIONS_OFFSET = 1

    private val ENGLISH_TYPES = listOf("calf", "first-cow", "cow", "steer", "breeding calf", "heifer", "bull")
    private val ENGLISH_GENDERS = listOf("male", "female")

    //the stages of an animal (see the document "טבלת המעברים"): the position is the place in the saved texts above and in the array cow_type
    const val TYPE_CALF = 0
    //a heifer that is pregnant or nursing (before the age of 3)
    const val TYPE_FIRST_COW = 1
    //a female from the age of 3
    const val TYPE_COW = 2
    //a steer: a castrated bull
    const val TYPE_STEER = 3
    //a male calf that was weaned and stayed in the herd
    const val TYPE_BREEDING_CALF = 4
    //a female that was weaned and stayed in the herd, up to the age of 3, not pregnant and not nursing
    const val TYPE_HEIFER = 5
    //a bull: a male with testicles that can mate
    const val TYPE_BULL = 6

    /** the stages in the order that the user sees them in a list to choose from (the positions are not in this order, they are kept for the old rows) */
    val DISPLAY_ORDER = listOf(TYPE_CALF, TYPE_BREEDING_CALF, TYPE_HEIFER, TYPE_FIRST_COW, TYPE_COW, TYPE_BULL, TYPE_STEER)

    /** a female that can be pregnant and can calve (the animals of the class Mom): a heifer, a first-cow and a cow */
    fun isFemaleBreeder(type: Int): Boolean = type == TYPE_HEIFER || type == TYPE_FIRST_COW || type == TYPE_COW

    /** a male that is not a calf (the animals of the class Bull): a breeding calf, a bull and a steer */
    fun isMale(type: Int): Boolean = type == TYPE_BREEDING_CALF || type == TYPE_BULL || type == TYPE_STEER

    //the position of a saved type, or -1 when it is empty or unknown
    fun typeIndex(stored: String?): Int {
        val text = stored?.trim().orEmpty()
        val index = STORED_TYPES.indexOf(text)
        return if (index >= 0) index else ENGLISH_TYPES.indexOf(text.lowercase())
    }

    //the saved text of a type position
    fun storedType(index: Int): String? = STORED_TYPES.getOrNull(index)

    //the type in the current language (the saved text itself when it is not a known type)
    fun typeLabel(context: Context, stored: String?): String {
        val index = typeIndex(stored)
        val names = context.resources.getStringArray(R.array.cow_type)
        return if (index in names.indices) names[index] else stored.orEmpty()
    }

    //the position of a saved gender, or -1 when it is empty or unknown
    fun genderIndex(stored: String?): Int {
        val text = stored?.trim().orEmpty()
        val index = STORED_GENDERS.indexOf(text)
        return if (index >= 0) index else ENGLISH_GENDERS.indexOf(text.lowercase())
    }

    //the gender in the current language (the saved text itself when it is not a known gender)
    fun genderLabel(context: Context, stored: String?): String {
        val index = genderIndex(stored)
        val options = context.resources.getStringArray(R.array.gender_options)
        return if (index >= 0 && index + GENDER_OPTIONS_OFFSET in options.indices) options[index + GENDER_OPTIONS_OFFSET] else stored.orEmpty()
    }

    //the line under the number of the card: the type and the gender ("cow · female"), each one only when it is known (empty when neither is)
    fun typeAndGender(context: Context, type: String?, gender: String?): String = listOfNotNull(
        type?.takeIf { it.isNotBlank() }?.let { typeLabel(context, it) },
        gender?.takeIf { it.isNotBlank() }?.let { genderLabel(context, it) }
    ).joinToString(" · ")

    //the sign in front of the year of birth, like in "class of '24": it tells the year from the number
    private const val YEAR_SIGN = '’'

    /**
     * the order of the animals in every list: by number, and animals with the same number (the number is used again in other years) by the date of birth, so
     * the older year comes first ("16 ’23" before "16 ’26"). an animal without a number or a birth date comes first
     */
    val byNumberThenBirth: Comparator<com.israel.cowboyfriend.classes.Cow> =
        compareBy<com.israel.cowboyfriend.classes.Cow>({ it.number }, { it.created_at })

    /**
     * how a cow is named when it is chosen or shown as a mother: its number, a space and the last two digits of its birth year
     * after an apostrophe, for example "12 ’24" is cow 12 born in 2024 (the same number is used again in other years). only
     * the number when the birth date is unknown, null when there is no number
     */
    fun momLabel(number: Int?, createdAt: Long?, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String? {
        if (number == null) return null
        if (createdAt == null) return number.toString()
        val year = java.util.Calendar.getInstance(zone).apply { timeInMillis = createdAt }.get(java.util.Calendar.YEAR)
        return String.format(java.util.Locale.US, "%d %c%02d", number, YEAR_SIGN, year % 100)
    }

    /**
     * the two parts of the plate drawn under the pin of a cow on the map: the number and the last two digits of the birth year
     * (null when the birth date is unknown, so only the number is drawn). null when the cow has no number, then no plate is drawn
     */
    fun pinLabelParts(number: Int?, createdAt: Long?, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Pair<String, String?>? {
        if (number == null) return null
        if (createdAt == null) return Pair(number.toString(), null)
        val year = java.util.Calendar.getInstance(zone).apply { timeInMillis = createdAt }.get(java.util.Calendar.YEAR)
        return Pair(number.toString(), String.format(java.util.Locale.US, "%02d", year % 100))
    }

    /**
     * the label of a mother ([momLabel]) made safe for a right to left screen: it is always shown left to right, so the number
     * stays first and the year after it, whatever the language of the text around it
     */
    fun momLabelForScreen(label: String): String =
        androidx.core.text.BidiFormatter.getInstance().unicodeWrap(label, androidx.core.text.TextDirectionHeuristicsCompat.LTR)

    /**
     * how an animal is named wherever it is identified in a title or a question ("add to the animal...", "mark the calf as weaned"): its number and the
     * last two digits of its birth year ("12 ’24"), made safe for a right to left screen; "-" when it has no number. the same number is used again in
     * other years, so the number alone does not tell which animal it is
     */
    fun cowIdLabel(context: android.content.Context, cow: com.israel.cowboyfriend.classes.Cow): String =
        momLabel(cow.number, cow.created_at)?.let { momLabelForScreen(it) } ?: com.israel.cowboyfriend.UI.Unmarked.withYear(context, cow)

    /** the same with the sign of a number ("№ 12 ’24"); an animal that is shown as "not marked" has no sign */
    fun cowSignLabel(context: android.content.Context, cow: com.israel.cowboyfriend.classes.Cow): String =
        if (com.israel.cowboyfriend.UI.Unmarked.isShown(context, cow)) cowIdLabel(context, cow)
        else context.getString(com.israel.cowboyfriend.R.string.card_cow_number, cowIdLabel(context, cow))

    /**
     * the name of an animal in a row of a list, in the order of the cards of the main list: the number with its sign is one piece, and the year follows it in
     * the direction of the text (so in Hebrew the number is first from the right, and the year is to its left)
     */
    fun cowRowLabel(context: android.content.Context, cow: com.israel.cowboyfriend.classes.Cow, withSign: Boolean = true): String {
        if (com.israel.cowboyfriend.UI.Unmarked.isShown(context, cow)) return cowIdLabel(context, cow)
        val label = momLabel(cow.number, cow.created_at) ?: "-"
        val digits = label.substringBefore(' ')
        val number = momLabelForScreen(if (withSign) context.getString(com.israel.cowboyfriend.R.string.card_cow_number, digits) else digits)
        val year = label.substringAfter(' ', "")
        return if (year.isEmpty()) number else number + "\u00A0" + momLabelForScreen(year)
    }

    /**
     * styles the year of birth of a mother inside [text] (a text that holds a label of [momLabel]): the year after the
     * apostrophe is smaller and has the color [yearColor], like the year next to the number in the head of the cow card.
     * the same text when there is no year in it
     */
    fun styleMomYear(text: CharSequence, yearColor: Int): CharSequence {
        val start = text.indexOf(YEAR_SIGN)
        if (start < 0) return text
        var end = start + 1
        while (end < text.length && text[end].isDigit()) end++
        return android.text.SpannableString(text).apply {
            setSpan(android.text.style.RelativeSizeSpan(0.8f), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(android.text.style.ForegroundColorSpan(yearColor), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /**
     * the text to save for the position selected in the gender spinner (0 is the "choose" placeholder, which is saved
     * as the Hebrew placeholder text, like before)
     */
    fun storedGenderFromSpinner(position: Int): String =
        STORED_GENDERS.getOrNull(position - GENDER_OPTIONS_OFFSET) ?: "בחר"
}
