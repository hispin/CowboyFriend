package com.israel.cowboyfriend.classes

/**
 * What the card of an animal shows about its events and treatments, worked out from the animal alone (nothing is saved for it): the events
 * that are open, the events that were closed lately, and the last treatment. the card shows a few chips and the history screen shows all of
 * them, so this class decides which events are on the card and in which order. it has no texts and no colors (the card gives them), so it
 * can be tested without a phone.
 */
object EventSummary {

    //how long an event that was closed is still shown on the card: 14 days by default. older ones are only in the history. the user changes it in the
    //settings tab (see AppSettings.closedEventsMillis, which the card passes in); this is the default
    const val RECENT_CLOSED_MILLIS = 14L * 24 * 60 * 60 * 1000

    //the most event chips on one card; the rest are counted in one more chip ("+2")
    const val MAX_EVENT_CHIPS = 2

    private const val DAY_MILLIS = 86_400_000L

    //a pregnancy is "near" when the expected calving is this many days away or less (or late): the card warns before the calving
    const val NEAR_CALVING_DAYS = 14

    /**
     * how an event looks on the card:
     * [PROBLEM] an event that needs attention: a problem that is open and not treated, or a suspected abortion that waits for a check (rust),
     * [TREATED] a problem that is open and treated (amber), [NEAR] a pregnancy whose calving is near (amber),
     * [STATE] an event that is open and is not a problem, like a pregnancy (quiet), [CLOSED] an event that was closed lately (faded)
     */
    enum class Tone { PROBLEM, TREATED, NEAR, STATE, CLOSED }

    //one event of the card with its tone and whether a treatment points to it
    class Item(val event: Event, val tone: Tone, val treated: Boolean)

    //the tone of an event, given the treatments of its animal: closed, a problem that needs attention, a problem that is treated, or another open event
    fun toneOf(event: Event, treatments: List<Treatment>, now: Long = System.currentTimeMillis()): Tone = when {
        !event.isOpen() -> Tone.CLOSED
        event.needsAttention(treatments) -> Tone.PROBLEM
        event.isProblem() -> Tone.TREATED
        event is Pregnancy && event.isCalvingNear(NEAR_CALVING_DAYS, now) -> Tone.NEAR
        else -> Tone.STATE
    }

    /**
     * the events of [cow] that the card shows, the most important first: an open problem that is not treated, an open problem that is treated,
     * another open event, and then the events that were closed within [recentClosedMillis] (the latest first). a death is not here: the
     * card shows it with the corpse stamp
     */
    fun shownEvents(cow: Cow, now: Long, recentClosedMillis: Long = RECENT_CLOSED_MILLIS): List<Item> {
        val items = ArrayList<Item>()
        for (event in cow.events) {
            if (event is Death) continue
            val treated = event.isTreated(cow.treatments)
            val tone = toneOf(event, cow.treatments, now)
            //a closed event is shown only while it is recent (an event closed without a day is not shown)
            if (tone == Tone.CLOSED) {
                val closedAt = event.closedAt ?: continue
                if (now - closedAt > recentClosedMillis) continue
            }
            items.add(Item(event, tone, treated))
        }
        //the order of the tones is the order of the enum; inside a tone the latest is first (a closed event by the day it was closed)
        return items.sortedWith(
            compareBy<Item> { it.tone.ordinal }.thenByDescending { if (it.tone == Tone.CLOSED) it.event.closedAt ?: 0L else it.event.openedAt }
        )
    }

    //one row of the short list of the edit window: an event or a treatment
    sealed class Recent {
        class OfEvent(val item: Item) : Recent()
        class OfTreatment(val treatment: Treatment) : Recent()
    }

    /**
     * the latest [limit] things that happened to [cow], for the edit window: its open events first (the latest first), and after them the rest, closed
     * events (by the day they were closed) and treatments (every one, also the ones of an event) together, the latest first. any age counts: this is not
     * the short list of the card, which has a window of days
     */
    fun recentItems(cow: Cow, now: Long, limit: Int): List<Recent> {
        val open = cow.events.filter { it.isOpen() }.sortedByDescending { it.openedAt }
            .map { Recent.OfEvent(Item(it, toneOf(it, cow.treatments, now), it.isTreated(cow.treatments))) }
        val rest = ArrayList<Pair<Long, Recent>>()
        for (event in cow.events) {
            if (event.isOpen()) continue
            rest.add((event.closedAt ?: event.openedAt) to Recent.OfEvent(Item(event, Tone.CLOSED, event.isTreated(cow.treatments))))
        }
        for (treatment in cow.treatments) rest.add(treatment.date to Recent.OfTreatment(treatment))
        return (open + rest.sortedByDescending { it.first }.map { it.second }).take(limit)
    }

    //the last treatment of the animal (the latest day), or null when it had none: any treatment counts, also one that is not for an event
    fun lastTreatment(cow: Cow): Treatment? = cow.treatments.maxByOrNull { it.date }

    //the treatment that makes the milk or the meat of the animal unusable at [now] and lasts the longest, or null when there is none
    fun activeWithdrawal(cow: Cow, now: Long): Treatment? =
        cow.treatments.filter { it.isInWithdrawal(now) }.maxByOrNull { maxOf(it.milkWithdrawalUntil ?: 0L, it.meatWithdrawalUntil ?: 0L) }

    //the day the withdrawal of [treatment] ends (the later of the milk and the meat), or null when it has none
    fun withdrawalEnd(treatment: Treatment): Long? = listOfNotNull(treatment.milkWithdrawalUntil, treatment.meatWithdrawalUntil).maxOrNull()

    //whole days from [since] to [now] (0 for today and for a day that is not past yet)
    fun daysSince(since: Long, now: Long): Int = ((now - since) / DAY_MILLIS).toInt().coerceAtLeast(0)
}
