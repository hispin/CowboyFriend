package com.israel.cowboyfriend.global

/**
 * Turns spoken sentences into numbers, shared by the voice input of the new cow screen and the voice search
 * of the cattle tour screen.
 */
object VoiceNumbers {

    //the invisible direction marks that a recognizer may write around a number (left-to-right / right-to-left marks, embeddings and isolates)
    private fun isMark(c: Char): Boolean = c.code in 0x200E..0x200F || c.code in 0x202A..0x202E || c.code in 0x2066..0x2069
    //digits joined by dashes ("9-0-0-0-2", "90-002") or by two dots or more ("9.0.0.0.2"); one dot between two digits ("1.5") stays a decimal point
    private val JOINED_DIGITS = Regex("""\d(?:[-–]\d+)+|\d(?:\.\d){2,}""")

    /**
     * pull a number out of a recognized sentence. the number can be said as a whole ("123", "מספר 45") or digit after digit
     * ("אחת שתיים שלוש", "1 2 3", "one two three"): digits and number words that come one after the other are joined into one
     * number, and the first word that is not a number ends it ("משקל 1,200 קילו" = 1200). a comma or a period after a number
     * ends it too ("12, 7" = 12). a digit and "עשר/עשרה" is a teen: "שלוש עשרה" = 13.
     * returns the number as digits, or null when the sentence has no number (noise, other words)
     */
    fun extractNumber(text: String): String? {
        //the Hebrew recognizer may put invisible direction marks around a number: they are not a part of it, and a token that has them is not
        //"only digits" (a number of 5 digits said one by one then came out as its first digit only)
        val plain = text.filterNot { isMark(it) }
        if (plain.matches(Regex("""[\d\s]+"""))) {
            return plain.replace(" ", "").toIntOrNull()?.toString()
        }
        //digits that the recognizer joins with dashes or dots ("9-0-0-0-2", "90-002", "9.0.0.0.2") are one number; a dot between longer groups is a decimal point
        val joined = JOINED_DIGITS.replace(plain) { it.value.replace(Regex("""[-–.]"""), "") }
        //a comma of thousands ("1,200", as the recognizer writes a heavy weight) is a part of the number
        val cleaned = joined.replace(Regex("""(?<=\d),(?=\d{3}(?!\d))"""), "")
        //the digits of the number so far; every number word adds its digit (a teen replaces the digit before it)
        val run = StringBuilder()
        for (rawToken in cleaned.split(Regex("""\s+""")).filter { it.isNotBlank() }) {
            val token = rawToken.trim(',', '.', '!', '?')
            val digits = Regex("""\d+""").find(token)?.value
            val word = spokenDigit(token)
            when {
                //a token with digits ("45", "45קילו"): the first group of digits
                digits != null -> run.append(digits)
                word != null && word != "10" -> run.append(word)
                //"עשר" / "עשרה" after a digit makes a teen ("שלוש עשרה" = 13); alone it is the number 10
                word == "10" && run.length == 1 && run[0] != '0' -> run.insert(0, '1')
                word == "10" -> run.append(word)
                //another word ends the number, or is skipped when the number did not start yet
                run.isNotEmpty() -> break
                else -> continue
            }
            if (digits != null && token != digits || rawToken.endsWith(",") || rawToken.endsWith(".")) break
        }
        return run.toString().toIntOrNull()?.toString()
    }

    /**
     * the number of an animal that was dictated, maybe in several sentences, until the end word: every digit and number word in the order they were
     * said, whatever is between them (pauses, commas, other words). null when there is no number
     */
    fun extractSpokenNumber(text: String): String? {
        val numberTokens = text.filterNot { isMark(it) }
            //a comma of thousands ("90,002") stays inside its number
            .replace(Regex("""(?<=\d),(?=\d{3}(?!\d))"""), "")
            .split(Regex("""[\s,]+"""))
            .map { token -> token.trim { !it.isLetterOrDigit() } }
            //a token with digits is only its digits ("9-0-0", "45."), a number word stays, anything else is skipped
            .mapNotNull { token -> if (token.any { it.isDigit() }) token.filter { it.isDigit() } else token.takeIf { spokenDigit(it) != null } }
        return extractNumber(numberTokens.joinToString(" "))
    }

    //a number word (also with the "ו" prefix, "ושבע") as digits, or null
    private fun spokenDigit(token: String): String? =
        hebrewWordToDigit(token) ?: if (token.length > 1 && token.startsWith("ו")) hebrewWordToDigit(token.substring(1)) else null


    /**
     * pull several numbers out of one spoken sentence, in the order they were said: "12 7 31" -> [12, 7, 31].
     * every separate number (digits or a Hebrew number word, also with the "ו" prefix like "ושבע") counts as one,
     * other words are ignored and the same number is returned once
     */
    fun extractNumbers(text: String): List<Int> {
        val numbers = LinkedHashSet<Int>()
        for (token in text.split(Regex("""[\s,.]+""")).filter { it.isNotBlank() }) {
            val digitGroups = Regex("""\d+""").findAll(token).mapNotNull { it.value.toIntOrNull() }.toList()
            if (digitGroups.isNotEmpty()) {
                numbers.addAll(digitGroups)
                continue
            }
            val word = hebrewWordToDigit(token)
                ?: if (token.length > 1 && token.startsWith("ו")) hebrewWordToDigit(token.substring(1)) else null
            word?.toIntOrNull()?.let { numbers.add(it) }
        }
        return numbers.toList()
    }
    //the words that separate one cow from the next one in a spoken search ("comma"; the Hebrew recognizer also writes
    //the English word "comma" as a Hebrew word, so those spellings count too) and the characters a recognizer may write
    private val SEPARATOR_WORDS = setOf("פסיק", "comma", "קומה", "קומא", "קומה.", ",")
    //a number said digit after digit does not grow beyond 7 digits (more would not be a number of an animal)
    private const val LONGEST_SPELLED = 1_000_000

    /**
     * turns a spoken search into a list of cow queries, in the order they were said. the grammar:
     * - a cow is a number, optionally followed by the last two digits of the year of birth: "2 26" = cow 2 born in 2026
     *   (a four digit year like 2026 is also understood)
     * - a number may be said digit after digit: single digits that come one right after the other are one number
     *   ("5 2 3" = cow 523, "5 2 3 26" = cow 523 born in 2026); a number of two digits or more stays on its own
     * - cows are separated by the word "פסיק" / "comma": "2 26 פסיק 7 פסיק 15 24"
     * - a number without a year means every cow with that number, in any year
     * words that are not numbers or separators (the end word, noise) are ignored
     */
    fun parseCowQueries(text: String): List<CowQuery> {
        val queries = ArrayList<CowQuery>()
        var numbers = ArrayList<Int>()
        //true while the last number is being said digit after digit, so the next single digit is added to it
        var spelling = false

        //a finished group of numbers becomes one query: the first number is the cow, the second one the year
        fun closeGroup() {
            if (numbers.isNotEmpty()) {
                queries.add(CowQuery(numbers[0], numbers.getOrNull(1)?.let { it % 100 }))
            }
            numbers = ArrayList()
            spelling = false
        }

        //a number as it was heard ("523", "26", or one digit of a number that is said digit after digit)
        fun add(digits: String) {
            val value = digits.toIntOrNull() ?: return
            val single = digits.length == 1
            if (single && spelling && numbers.last() < LONGEST_SPELLED) numbers[numbers.lastIndex] = numbers.last() * 10 + value
            else numbers.add(value)
            spelling = single
        }

        //a comma written as a character is separated from the words around it
        val tokens = text.replace(",", " , ").split(Regex("""\s+""")).filter { it.isNotBlank() }
        for (token in tokens) {
            if (token.trim('.', '!', '?').lowercase() in SEPARATOR_WORDS || token == ",") {
                closeGroup()
                continue
            }
            val digitGroups = Regex("""\d+""").findAll(token).map { it.value }.toList()
            if (digitGroups.isNotEmpty()) {
                digitGroups.forEach { add(it) }
                continue
            }
            //a number word (also with the "ו" prefix, "ושבע"); any other word ends a number that was said digit after digit
            val word = spokenDigit(token)
            if (word != null) add(word) else spelling = false
        }
        closeGroup()
        return queries
    }

    /**
     * map a Hebrew number word (0-10) to its digit string, or null if not recognized
     */
    fun hebrewWordToDigit(text: String): String? {
        //the English number words are understood too (the English recognizer writes a spoken number as a word sometimes)
        englishWordToDigit(text)?.let { return it }
        return when(text){
            "אפס"-> "0"
            "אחד","אחת"-> "1"
            "שתיים","שניים","שתים","שנים"-> "2"
            "שלוש","שלושה"-> "3"
            "ארבע","ארבעה"-> "4"
            "חמש","חמישה"-> "5"
            "שש","שישה","ששה"-> "6"
            "שבע","שבעה"-> "7"
            "שמונה"-> "8"
            "תשע","תשעה"-> "9"
            "עשר","עשרה"-> "10"
            else-> null
        }
    }
}

/**
 * map an English number word (0-10) to its digit string, or null if not recognized ("to" / "for" are not numbers here:
 * they are common words and would turn ordinary sentences into numbers)
 */
private fun englishWordToDigit(text: String): String? {
    return when (text.trim('.', '!', '?').lowercase()) {
        "zero" -> "0"
        "one" -> "1"
        "two" -> "2"
        "three" -> "3"
        "four" -> "4"
        "five" -> "5"
        "six" -> "6"
        "seven" -> "7"
        "eight" -> "8"
        "nine" -> "9"
        "ten" -> "10"
        else -> null
    }
}

/**
 * one cow asked for by voice: its number, and the last two digits of its year of birth when the year was said
 * (null = any year)
 */
data class CowQuery(val number: Int, val year: Int?) {
    //how the query is shown on the search chip: "2/26" or just "7"
    fun label(): String = if (year != null) "$number/${"%02d".format(year)}" else number.toString()
}
