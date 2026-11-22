package com.israel.cowboyfriend.classes

/**
 * The rules of the pregnancy and of the suspected abortion of an animal, apart from the screens: who may get one, and what a decision about a
 * suspicion changes. they are worked out from the events of the animal (and from the old column of problems, for an animal that has no events yet),
 * so they can be tested without a phone.
 */
object PregnancyEvents {

    //the pregnancy that goes on, or null when there is none
    fun openPregnancy(cow: Cow): Pregnancy? = cow.events.filterIsInstance<Pregnancy>().firstOrNull { it.isOpen() }

    //true while the animal is pregnant: an open pregnancy, or (an animal that has no events yet) the mark "pregnant" of the old column of problems
    fun isPregnant(cow: Cow): Boolean = openPregnancy(cow) != null || HealthEvents.PREGNANT in cow.healthIssues

    //only a mother (a first-cow or a cow) can be pregnant, and not twice at the same time
    fun canAddPregnancy(cow: Cow): Boolean = cow is Mom && !cow.isCorpse && !isPregnant(cow)

    //a suspicion of an abortion is about a pregnancy that goes on, and there is one suspicion at a time
    fun canAddSuspectedAbortion(cow: Cow): Boolean =
        cow is Mom && !cow.isCorpse && isPregnant(cow) && cow.events.none { it is SuspectedAbortion && it.isOpen() }

    /**
     * [cow] calved on [at] with the result [outcome] (a live calf, a dead calf or an abortion): the pregnancy that goes on ends, and a suspicion of an
     * abortion that waits for a check is decided by the result: a live calf rules it out, an abortion confirms it, a dead calf at term decides nothing
     * (the suspicion stays open for a check). gives back the events that changed, to be saved; nothing when the animal had neither
     */
    fun endForCalving(cow: Cow, outcome: CalvingOutcome, at: Long): List<Event> {
        val changed = ArrayList<Event>()
        openPregnancy(cow)?.let {
            it.end(null, at)
            changed.add(it)
        }
        val suspicion = cow.events.filterIsInstance<SuspectedAbortion>().firstOrNull { it.isOpen() }
        if (suspicion != null) {
            when (outcome) {
                CalvingOutcome.ABORTED -> suspicion.confirm(null, at)
                CalvingOutcome.ALIVE -> suspicion.ruleOut(at)
                CalvingOutcome.DEAD -> {}
            }
            if (!suspicion.isOpen()) changed.add(suspicion)
        }
        return changed
    }

    /**
     * the suspicion [event] was decided on [now]: [confirmed] means that the animal aborted, so the suspicion is closed as confirmed and the
     * pregnancy that it is about ends too (the record of the abortion as a calving is made by the calving screen, in a later stage); when the suspicion
     * is ruled out only it is closed and the pregnancy goes on. gives back the events that changed, to be saved
     */
    fun resolveSuspectedAbortion(cow: Cow, event: SuspectedAbortion, confirmed: Boolean, now: Long): List<Event> {
        if (!confirmed) {
            event.ruleOut(now)
            return listOf(event)
        }
        event.confirm(null, now)
        val pregnancy = cow.events.filterIsInstance<Pregnancy>().firstOrNull { it.isOpen() && (event.pregnancyId == null || it.id == event.pregnancyId) }
            ?: openPregnancy(cow)
        if (pregnancy == null) return listOf(event)
        pregnancy.end(null, now)
        return listOf(event, pregnancy)
    }
}
