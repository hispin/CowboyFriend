package com.israel.cowboyfriend.classes

import java.util.UUID

/**
 * The bridge between the health problems of the edit window (a list of codes of [HealthIssues]) and the events of an animal. the events are
 * the truth: an open [MedicalProblem] is a problem the animal has, an open [Pregnancy] is "pregnant". the window still shows and chooses codes,
 * so this object turns the events into codes ([codesOf]) and the codes that were chosen into the changes of the events ([changes], [apply]):
 * a code that was added opens an event, a code that was removed closes its event (the event stays as the history of the animal).
 */
object HealthEvents {

    //the code of HealthIssues that stands for an open pregnancy
    const val PREGNANT = "pregnant"

    //the codes of the events that are open, the oldest first, each once: a medical problem is its health issue code, a pregnancy is "pregnant"
    fun codesOf(events: List<Event>): List<String> =
        events.filter { it.isOpen() }
            .sortedBy { it.openedAt }
            .mapNotNull { event ->
                when (event) {
                    is MedicalProblem -> event.healthIssueCode?.takeIf { it.isNotBlank() }
                    is Pregnancy -> PREGNANT
                    else -> null
                }
            }
            .distinct()

    /**
     * the problems of an animal for the numbers of the ranch dashboard, as codes, each once: the open problem events (a medical problem is its code of
     * [HealthIssues], "other" for a free text; an injury and an attack have the codes [HealthIssues.INJURY_CODE] and [HealthIssues.ATTACK_CODE]). a
     * pregnancy is a state and is not a problem. an animal that has no events yet gives its old column of problems (without "pregnant")
     */
    fun problemCodes(cow: Cow): List<String> {
        if (cow.events.isEmpty()) return HealthIssues.selectedCodes(cow.mirroredHealthIssues).filter { it != PREGNANT }
        val codes = LinkedHashSet<String>()
        for (event in cow.events) {
            if (!event.isOpen()) continue
            when (event) {
                is MedicalProblem -> codes.addAll(HealthIssues.selectedCodes(listOfNotNull(event.healthIssueCode)))
                is Injury -> codes.add(HealthIssues.INJURY_CODE)
                is Attack -> codes.add(HealthIssues.ATTACK_CODE)
                else -> {}
            }
        }
        return codes.toList()
    }

    //what has to be done to the events of an animal: the events that are new (to be saved) and the events that were closed (to be saved again)
    class Changes(val opened: List<Event>, val closed: List<Event>) {
        fun isEmpty(): Boolean = opened.isEmpty() && closed.isEmpty()
        //all the events that have to be sent to the server
        fun all(): List<Event> = opened + closed
    }

    /**
     * the changes of the events of [cow] that make its problems [newCodes]: a code that is not open yet opens an event (a pregnancy for
     * "pregnant", a medical problem for the others), and an open event whose code is not in [newCodes] is closed on [now] (a pregnancy is
     * ended). the closed events are changed in place; the new ones are only given back, [apply] adds them to the animal. an animal that
     * has no events yet has no open code, so every code of [newCodes] opens an event (that is how the problems of the column health_issues
     * move to events the first time the animal is edited). [newId] makes the id of an event (a uuid made on the phone)
     */
    fun changes(
        cow: Cow,
        newCodes: List<String>,
        now: Long,
        recordedBy: String?,
        newId: () -> String = { UUID.randomUUID().toString() }
    ): Changes {
        val wanted = newCodes.filter { it.isNotBlank() }.distinct()
        val open = codesOf(cow.events).toSet()

        val closed = ArrayList<Event>()
        for (event in cow.events) {
            if (!event.isOpen()) continue
            val code = codeOf(event) ?: continue
            if (code in wanted) continue
            if (event is Pregnancy) event.end(null, now) else event.close(now)
            closed.add(event)
        }

        val opened = ArrayList<Event>()
        for (code in wanted) {
            if (code in open) continue
            val event: Event = if (code == PREGNANT) Pregnancy(cow.id, now) else MedicalProblem(cow.id, now, healthIssueCode = code)
            event.id = newId()
            event.recordedBy = recordedBy
            event.recordedAt = now
            opened.add(event)
        }
        return Changes(opened, closed)
    }

    /**
     * puts [changes] into [cow]: the new events are added (the latest first, like the list that is read from the server), and the copy of the
     * problems that the table keeps (the column health_issues) is set to [newCodes], so an animal that has no events left still shows the
     * right problems
     */
    fun apply(cow: Cow, newCodes: List<String>, changes: Changes) {
        cow.events = changes.opened.reversed() + cow.events
        cow.mirroredHealthIssues = newCodes
    }

    //the code that an event stands for in the window, or null for an event that is not a health problem or a pregnancy
    private fun codeOf(event: Event): String? = when (event) {
        is MedicalProblem -> event.healthIssueCode?.takeIf { it.isNotBlank() }
        is Pregnancy -> PREGNANT
        else -> null
    }
}
