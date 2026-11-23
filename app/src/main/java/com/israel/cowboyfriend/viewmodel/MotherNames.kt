package com.israel.cowboyfriend.viewmodel

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.CowLabels

/**
 * the links between the mothers and the calves of a list of animals, worked out in one place (it was inside the view model): the name of the mother of
 * every calf, the marks "mom seen, calf not", and the mothers that are raising a calf. no state and no network: it only changes the marks of the
 * animals of the list it gets, so it can be tested alone
 */
object MotherNames {

    /**
     * gives every calf the name of its mother in the format of the mother list of the new cow screen ("12-24", number and the
     * last two digits of the birth year). the mother is found by her id (column mom_id). a calf saved before that column existed
     * has only the mother number: its mother is the cow with that number that was born before the calf, when there is exactly
     * one such cow, otherwise only the number is shown
     */
    fun apply(cows: List<Cow>) {
        val byId = cows.filter { it.id != null }.associateBy { it.id }
        //the marks "mom seen, calf not" are worked out again below (see [Cow.momSeenCalfNot])
        for (cow in cows) { cow.momSeenCalfNot = false; cow.calfNotSeen = false; cow.calfSeenMomNot = false; cow.momNotSeen = false }
        val nowMillis = System.currentTimeMillis()
        for (calf in cows) {
            if (CowLabels.typeIndex(calf.cowType) != CowLabels.TYPE_CALF) {
                calf.momLabel = null
                continue
            }
            var mom = calf.momId?.let { byId[it] }
            if (mom == null && calf.number_mom != null) {
                val calfBorn = calf.created_at
                val candidates = cows.filter {
                    it.number == calf.number_mom &&
                        CowLabels.isFemaleBreeder(CowLabels.typeIndex(it.cowType)) &&
                        (calfBorn == null || it.created_at == null || it.created_at!! <= calfBorn)
                }
                mom = candidates.singleOrNull()
            }
            calf.momLabel = if (mom != null) CowLabels.momLabel(mom.number, mom.created_at) else calf.number_mom?.toString()
            //the mother was seen today and her calf (alive, not weaned) was not: both are marked, so the cards say it
            if (mom != null && !mom.isCorpse && !calf.isCorpse && !((calf as? Calf)?.isWeaned() ?: false) &&
                CowIssues.isSeenToday(mom, nowMillis) && !CowIssues.isSeenToday(calf, nowMillis)
            ) {
                calf.momSeenCalfNot = true
                mom.calfNotSeen = true
            }
            //the opposite: the calf was seen today and its mother was not
            if (mom != null && !mom.isCorpse && !calf.isCorpse && !((calf as? Calf)?.isWeaned() ?: false) &&
                CowIssues.isSeenToday(calf, nowMillis) && !CowIssues.isSeenToday(mom, nowMillis)
            ) {
                calf.calfSeenMomNot = true
                mom.momNotSeen = true
            }
        }
        markNursing(cows)
    }

    //the mothers that are raising a calf (a living calf that is not weaned points to her): marked in the same pass, for the card and the filter
    private fun markNursing(cows: List<Cow>) {
        val nursing = Mom.nursingMotherIds(cows)
        //the calves of every nursing mother, by the id of the mother: the animal the card of the mother links to
        val calvesOfMom = cows.filterIsInstance<Calf>()
            .filter { !it.isCorpse && !it.isWeaned() && it.id != null }
            .groupBy { it.momId }
        for (cow in cows) {
            cow.nursingCalves = if (cow is Mom && !cow.isCorpse && cow.id != null) {
                calvesOfMom[cow.id].orEmpty().sortedBy { it.created_at }.map { calf -> calf.id!! to (CowLabels.momLabel(calf.number, calf.created_at) ?: "-") }
            } else emptyList()
        }
        for (cow in cows) cow.isNursing = cow is Mom && !cow.isCorpse && cow.id != null && cow.id in nursing
    }

    //the mother of a calf in [list]: by the id of her row, or (a calf that has only her number) the one cow of that number that was born before the calf
    fun momOf(calf: Cow, list: List<Cow>): Cow? {
        calf.momId?.let { id -> list.firstOrNull { it.id == id }?.let { return it } }
        val number = calf.number_mom ?: return null
        val born = calf.created_at
        return list.filter { it.number == number && it is Mom && (born == null || it.created_at == null || it.created_at!! <= born) }.singleOrNull()
    }

    /** sort by number, and by the year of birth for animals with the same number */
    fun sortByCalfNumber(cows: List<Cow>?): List<Cow>? = cows?.sortedWith(CowLabels.byNumberThenBirth)
}
