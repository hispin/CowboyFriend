package com.israel.cowboyfriend.UI.widget

/** the arithmetic of one step of a digit of [OdometerNumberView], without the screen (so it is tested on its own) */
object OdometerSteps {

    /**
     * the number after the digit [tile] (0 is the leftmost of [digitCount]) goes up or down by [delta] (1 or -1). a digit goes around (9 to 0, 0 to 9),
     * and the number never passes [max]: going up, a step that would pass it stops on [max] (and when even the digit alone passes it, the digit goes back
     * to 0); going down from 0, the digit goes to the highest one that fits
     */
    fun step(number: Int, tile: Int, delta: Int, digitCount: Int, max: Int): Int {
        var place = 1
        repeat(digitCount - 1 - tile) { place *= 10 }
        val digit = (number / place) % 10
        val without = number - digit * place
        val next = (digit + delta + 10) % 10
        if (without + next * place <= max) return without + next * place
        if (delta < 0) {
            val highest = (next downTo 0).first { without + it * place <= max }
            return without + highest * place
        }
        //only the digits after this one push it over: it stops on the highest value
        val digitsBefore = number - number % (place * 10)
        return if (digitsBefore + next * place <= max && number < max) max else without
    }

    /**
     * the number after the user types [digit] (0-9) on the keyboard. the first digit after the keyboard opened ([fresh]) starts a new number
     * (so typing 1, 2, 3 gives 123 and not the old number with a digit added); the next digits are added at the right, like a calculator.
     * a digit that would make the number longer than [digitCount] digits or higher than [max] is ignored (the number stays)
     */
    fun type(number: Int, digit: Int, fresh: Boolean, digitCount: Int, max: Int): Int {
        if (fresh) return digit.coerceAtMost(max)
        val next = number * 10 + digit
        val tooLong = next >= Math.pow(10.0, digitCount.toDouble()).toInt()
        return if (tooLong || next > max) number else next
    }

    //the number after the user deletes the last typed digit (the right one goes, the others move right)
    fun backspace(number: Int): Int = number / 10
}
