package com.israel.cowboyfriend.UI.ewe

import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import java.util.Calendar
import kotlin.math.roundToInt

/** What the card of a lamb shows, worked out from the animals of the list (no screen, so it is tested alone) */
object LambCard {

    /** the weights in kilograms and the average gain in grams a day, from the first weighing to the last; null is "not known" */
    data class Growth(val birth: Double?, val last: Double?, val gramsPerDay: Int?)

    fun growth(weighings: List<Weighing>): Growth = Growth(
        birth = weighings.firstOrNull { it.kind == WeighingKind.BIRTH }?.weightKg,
        //the birth weight has its own place, so it is not shown again as the last one
        last = Weighings.latest(weighings.filter { it.kind != WeighingKind.BIRTH })?.weightKg,
        gramsPerDay = Weighings.summary(weighings)?.dailyGain?.let { (it * GRAMS).roundToInt() }
    )

    /** the lambing that gave this lamb; null when its mother is not known or the lambing has no record */
    fun lambing(lamb: Cow, mother: Mom?): Calving? = mother?.calvings?.firstOrNull { lamb.id != null && lamb.id in it.calfIds }

    /** the other lambs of the same lambing that are in the list */
    fun siblings(lamb: Cow, mother: Mom?, flock: List<Cow>): List<Cow> {
        val ids = lambing(lamb, mother)?.calfIds.orEmpty()
        return flock.filter { it.id != lamb.id && it.id in ids }
    }

    /** the events of the lamb as in the card of a ewe, without the birth weight (it is written in the row of the birth, the last one) */
    fun events(lamb: Cow): List<EweCard.Other> =
        EweCard.others(lamb).filterNot { it is EweCard.Other.OfWeighing && it.weighing.kind == WeighingKind.BIRTH }

    /** whole months from [bornAt] to [now] */
    fun ageMonths(bornAt: Long, now: Long): Int {
        val born = Calendar.getInstance().apply { timeInMillis = bornAt }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val months = (today.get(Calendar.YEAR) - born.get(Calendar.YEAR)) * MONTHS + today.get(Calendar.MONTH) - born.get(Calendar.MONTH)
        born.add(Calendar.MONTH, months)
        return (if (born.after(today)) months - 1 else months).coerceAtLeast(0)
    }

    private const val GRAMS = 1000
    private const val MONTHS = 12
}
