package com.israel.cowboyfriend.global

/**
 * Understands a spoken yes or no (the answer to a question that the app read aloud, like the confirmation of the voice marking). a sentence with a "no"
 * word is a no (even with a "yes" word next to it: when in doubt nothing is changed), a sentence with only "yes" words is a yes, anything else is not an answer
 * (noise, other words) and gives null
 */
object YesNo {
    private val yesWords = setOf("כן", "אישור", "מאשר", "מאשרת", "אשר", "בסדר", "סבבה", "יאללה", "אוקיי", "אוקי", "בטח", "yes", "yeah", "yep", "ok", "okay", "sure", "confirm")
    //the longest sentence that counts as an answer
    private const val MAX_WORDS = 4
    private val noWords = setOf("לא", "ביטול", "בטל", "עצור", "אל", "no", "nope", "cancel", "stop")

    /** true = yes, false = no, null = not an answer */
    fun parse(text: String): Boolean? {
        val tokens = text.lowercase().split(Regex("""[\s,.!?;:]+""")).map { it.trim { c -> !c.isLetterOrDigit() } }.filter { it.isNotEmpty() }
        //a long sentence is not an answer to "confirm?": it is other talk near the phone (a yes inside it must not mark anything)
        if (tokens.size > MAX_WORDS) return null
        if (tokens.any { it in noWords }) return false
        if (tokens.any { it in yesWords }) return true
        return null
    }
}
