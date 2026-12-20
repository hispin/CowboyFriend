package com.israel.cowboyfriend.classes

/**
 * Takes back what a pregnancy check changed about the pregnancy ([PregnancyChecks.effects]), for a check that was entered by mistake: it is deleted, or its
 * result is fixed. the check itself stays in the events of the animal, the caller removes or changes it
 */
object PregnancyCheckUndo {

    /** [changed] are events that have to be saved again, [removed] are events that only the check made and that have to be deleted */
    class Result(val changed: List<Event> = emptyList(), val removed: List<Event> = emptyList())

    fun undo(cow: Cow, check: PregnancyCheck): Result = when (check.result) {
        CheckResult.PREGNANT -> undoPregnant(cow, check)
        CheckResult.EMPTY -> undoEmpty(cow, check)
        CheckResult.UNCLEAR -> Result()
    }

    //a pregnancy that the check opened (the same moment, and nothing was added to it) goes away; one that was there before is only not confirmed any more
    private fun undoPregnant(cow: Cow, check: PregnancyCheck): Result {
        val pregnancy = PregnancyEvents.openPregnancy(cow)?.takeIf { it.confirmedAt == check.openedAt } ?: return Result()
        if (pregnancy.openedAt == check.openedAt && pregnancy.matingDate == null && pregnancy.expectedCalvingDate == null) return Result(removed = listOf(pregnancy))
        pregnancy.confirmedAt = null
        return Result(changed = listOf(pregnancy))
    }

    //the pregnancy that the check ended goes on again, unless she lambed or aborted since it began, or is pregnant again
    private fun undoEmpty(cow: Cow, check: PregnancyCheck): Result {
        if (PregnancyEvents.openPregnancy(cow) != null) return Result()
        val pregnancy = cow.events.filterIsInstance<Pregnancy>().firstOrNull { !it.isOpen() && it.closedAt == check.openedAt } ?: return Result()
        if ((cow as? Mom)?.calvings.orEmpty().any { it.calvedAt >= pregnancy.openedAt }) return Result()
        pregnancy.status = EventStatus.OPEN
        pregnancy.closedAt = null
        return Result(changed = listOf(pregnancy))
    }
}
