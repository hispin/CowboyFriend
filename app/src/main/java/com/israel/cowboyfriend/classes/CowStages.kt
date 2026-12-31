package com.israel.cowboyfriend.classes

import com.israel.cowboyfriend.global.CowLabels
import java.util.Calendar

/**
 * The stages of an animal and how it moves from one to the next, by the document "טבלת המעברים" (see [CowLabels] for the stages). this is the part that
 * is worked out from the data and not asked from the user:
 *  - a calf that was weaned becomes a heifer (a female) or a breeding calf (a male);
 *  - a heifer or a first-cow of 3 years or more becomes a cow;
 *  - a heifer that is pregnant or nursing becomes a first-cow, and a first-cow that is not pregnant and not nursing goes back to a heifer (up to the age of 3).
 * a cow stays a cow, and the male stages (a bull, a steer, a breeding calf that is not weaned) change only by the user ("make it a bull", "castration", "fix
 * the status"). it is a pure function of the animal, so it is tested, and the view model saves the result
 */
object CowStages {

    //the age at which a heifer is a cow, in years (of the species of the app: Species.kt)
    const val COW_AGE_YEARS = com.israel.cowboyfriend.species.Species.ADULT_AGE_YEARS

    /** true when the birth date is at least [years] years before [now] (false when the birth date is not known) */
    fun isAtLeast(birthDate: Long?, years: Int, now: Long): Boolean {
        if (birthDate == null) return false
        val limit = Calendar.getInstance().apply {
            timeInMillis = birthDate
            add(Calendar.YEAR, years)
        }.timeInMillis
        return now >= limit
    }

    /**
     * the stage (the position of [CowLabels]) that [cow] should have now, or null when it stays as it is (or nothing is known to change it).
     * [nursing]: she has a calf that is not weaned (see Mom.nursingMotherIds). [eventsKnown]: the events of the animals were read, so "not pregnant" is
     * true and not only "no event is known" (without it a heifer is never sent back, only moved forward)
     */
    fun derive(cow: Cow, nursing: Boolean, eventsKnown: Boolean, now: Long = System.currentTimeMillis()): Int? {
        if (cow.isCorpse) return null
        val current = CowLabels.typeIndex(cow.cowType)
        return when (current) {
            //a calf that was weaned stays in the herd: a heifer or a breeding calf, by its gender (an unknown gender cannot be decided)
            CowLabels.TYPE_CALF -> {
                val weaned = (cow as? Calf)?.isWeaned() == true
                //one that was weaned for sale or for fattening stays young
                if (!weaned || cow.weanedFor != null) null
                else when (CowLabels.genderIndex(cow.gender)) {
                    FEMALE -> CowLabels.TYPE_HEIFER
                    MALE -> CowLabels.TYPE_BREEDING_CALF
                    else -> null
                }
            }
            CowLabels.TYPE_HEIFER, CowLabels.TYPE_FIRST_COW -> {
                val age = cow.created_at
                val pregnant = (cow as? Mom)?.isPregnant() == true
                when {
                    //from the age of 3 she is a cow, in any state
                    isAtLeast(age, COW_AGE_YEARS, now) -> CowLabels.TYPE_COW
                    pregnant || nursing -> if (current == CowLabels.TYPE_FIRST_COW) null else CowLabels.TYPE_FIRST_COW
                    //not pregnant and not nursing: a first-cow goes back to a heifer, when it is known that she is not pregnant; an animal without a birth date that
                    //is saved as a first-cow stays one (an old row: the birth date is what says her age)
                    current == CowLabels.TYPE_FIRST_COW && eventsKnown && age != null -> CowLabels.TYPE_HEIFER
                    else -> null
                }
            }
            //a cow stays a cow; the males change by the user only
            else -> null
        }
    }

    //the positions of the genders in CowLabels (0 male, 1 female)
    private const val MALE = 0
    private const val FEMALE = 1
}
