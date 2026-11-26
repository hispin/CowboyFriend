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
}
