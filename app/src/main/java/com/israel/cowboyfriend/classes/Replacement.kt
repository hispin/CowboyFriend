package com.israel.cowboyfriend.classes

import com.israel.cowboyfriend.global.CowLabels

/**
 * The replacement heifers: female calves that are not weaned yet and that the farmer chose to keep (Cow.candidate, the column candidate). it is a mark
 * and not a group of the herd, so a calf stays in the group of its mother. a weaned one is not among them; the mark stays, so undoing a weaning brings it back
 */
object Replacement {

    /** true for one that can be chosen: a living female calf that is not weaned */
    fun canBe(cow: Cow): Boolean = !cow.isCorpse && cow is Calf && cow.weanedAt == null &&
        CowLabels.typeIndex(cow.cowType) == CowLabels.TYPE_CALF && CowLabels.genderIndex(cow.gender) == 1

    fun isCandidate(cow: Cow): Boolean = cow.candidate == true && canBe(cow)
}
