package com.israel.cowboyfriend.classes

/**
 * The history of one animal as the rows of the history screen: its open events at the top, and then one timeline (the latest first) of
 * its closed events, its treatments and, for a mother, its calvings. the treatments of an event are shown inside the event, and a treatment
 * that is not for an event of this animal (a vaccine) is a row of its own. it is worked out from the animal and has no texts, so it can be
 * tested without a phone.
 */
object CowHistory {

    //what the screen shows: everything, only events (with their treatments), only treatments (all of them), only calvings
    enum class Filter { ALL, EVENTS, TREATMENTS, CALVINGS }

    sealed class Row {
        //a title above a group of rows: [open] = the events that are open now, otherwise the timeline
        class Header(val open: Boolean) : Row()
        //an event and the treatments that point to it (the latest first)
        class EventRow(val event: Event, val treatments: List<Treatment>) : Row()
        //a treatment on its own
        class TreatmentRow(val treatment: Treatment) : Row()
        class CalvingRow(val calving: Calving) : Row()
    }

    fun build(cow: Cow, filter: Filter): List<Row> = when (filter) {
        Filter.TREATMENTS -> cow.treatments.sortedByDescending { it.date }.map { Row.TreatmentRow(it) }
        Filter.CALVINGS -> calvingsOf(cow).sortedByDescending { it.calvedAt }.map { Row.CalvingRow(it) }
        Filter.EVENTS -> eventRows(cow)
        Filter.ALL -> allRows(cow)
    }

    private fun calvingsOf(cow: Cow): List<Calving> = (cow as? Mom)?.calvings.orEmpty()

    //the treatments that point to [event] (the latest first)
    private fun treatmentsOf(cow: Cow, event: Event): List<Treatment> {
        val id = event.id ?: return emptyList()
        return cow.treatments.filter { it.treats(id) }.sortedByDescending { it.date }
    }

    //a treatment is shown inside an event when it points to an event of this animal; otherwise it is a row of its own
    private fun standaloneTreatments(cow: Cow): List<Treatment> {
        val ids = cow.events.mapNotNull { it.id }.toSet()
        return cow.treatments.filter { treatment -> treatment.eventIds.none { it in ids } }
    }

    //the day of a row, for the order of the timeline
    private fun dayOf(row: Row): Long = when (row) {
        is Row.EventRow -> row.event.openedAt
        is Row.TreatmentRow -> row.treatment.date
        is Row.CalvingRow -> row.calving.calvedAt
        is Row.Header -> Long.MAX_VALUE
    }

    //only the events: the open ones first (under their title), then the closed ones; the treatments are inside their events
    private fun eventRows(cow: Cow): List<Row> {
        val open = cow.events.filter { it.isOpen() }.sortedByDescending { it.openedAt }
        val closed = cow.events.filter { !it.isOpen() }.sortedByDescending { it.openedAt }
        val rows = ArrayList<Row>()
        if (open.isNotEmpty()) {
            rows.add(Row.Header(open = true))
            open.forEach { rows.add(Row.EventRow(it, treatmentsOf(cow, it))) }
            //the title of the closed events is needed only when there are open ones above them
            if (closed.isNotEmpty()) rows.add(Row.Header(open = false))
        }
        closed.forEach { rows.add(Row.EventRow(it, treatmentsOf(cow, it))) }
        return rows
    }

    private fun allRows(cow: Cow): List<Row> {
        val open = cow.events.filter { it.isOpen() }.sortedByDescending { it.openedAt }
        val timeline = ArrayList<Row>()
        cow.events.filter { !it.isOpen() }.forEach { timeline.add(Row.EventRow(it, treatmentsOf(cow, it))) }
        standaloneTreatments(cow).forEach { timeline.add(Row.TreatmentRow(it)) }
        calvingsOf(cow).forEach { timeline.add(Row.CalvingRow(it)) }
        timeline.sortByDescending { dayOf(it) }

        val rows = ArrayList<Row>()
        if (open.isNotEmpty()) {
            rows.add(Row.Header(open = true))
            open.forEach { rows.add(Row.EventRow(it, treatmentsOf(cow, it))) }
            //the title of the timeline is needed only when there is something above it
            if (timeline.isNotEmpty()) rows.add(Row.Header(open = false))
        }
        rows.addAll(timeline)
        return rows
    }
}
