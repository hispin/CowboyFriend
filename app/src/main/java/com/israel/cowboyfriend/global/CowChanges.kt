package com.israel.cowboyfriend.global

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom

/**
 * what the server holds about a cow (the columns of the table) as one text. two cows with the same text are the same for the
 * list, so a change that comes from the server (for example the echo of a save that this phone made itself) is shown only when
 * it really changes something. (the equals of Cow counts only the 13 fields of the constructor, like the data class it was before)
 */
fun Cow.serverKey(): String = listOf(
    id, number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at, last_seen_at,
    cowType, (this as? Calf)?.with_mom, isMarkedTag, isCorpse, (this as? Mom)?.num_of_calvings, created_at,
    healthIssues.joinToString(","), momId, pastureId, groupId
).joinToString("|")

/**
 * everything that the card of a cow shows: what the server holds and what the phone adds to it (the mark of a waiting change,
 * the name of the mother, the last calving). two texts that differ mean that the card has to be drawn again
 */
fun Cow.displayKey(): String {
    val mom = this as? Mom
    //the list of calvings is counted by its size and its last calving: a card that shows it is drawn again when it changes
    return serverKey() + "||" + listOf(
        pendingSync, momLabel, isNursing, momSeenCalfNot, calfNotSeen, calfSeenMomNot, momNotSeen, nursingCalves.joinToString(",") { it.first.toString() + it.second }, mom?.lastCalvingAt, mom?.lastCalvingDifficulty, mom?.hardCalvings ?: 0,
        mom?.calvings?.size ?: 0, mom?.lastCalving()?.calvedAt,
        //the events (and whether each one is open) and the treatments are on the card as chips: a new or a closed event, or a new treatment, draws it again
        events.joinToString(",") { (it.id ?: "") + it.status.stored }, treatments.joinToString(",") { it.id ?: "" },
        //the last weight is a chip of the card
        weighings.joinToString(",") { it.id ?: "" }
    ).joinToString("|")
}

/**
 * how a change of a cow that was made on the server (and arrived while the screen is open) is put into the list of the phone.
 * the list that is given is never changed: a new list is given back, or null when the change does not change the list
 */
object CowListMerge {

    /**
     * a cow was added or changed on the server. nothing changes when a change of this cow waits on the phone to be sent (the phone
     * is the truth, the server is read again after it was sent) or when the list already shows the same cow. what the table does
     * not hold (the last calving, read from the table calvings) stays as it was
     */
    fun upsert(current: List<Cow>, incoming: Cow): List<Cow>? {
        val id = incoming.id ?: return null
        val index = current.indexOfFirst { it.id == id }
        val existing = current.getOrNull(index)
        if (existing != null) {
            if (existing.pendingSync) return null
            if (existing.serverKey() == incoming.serverKey()) return null
            //the events are in another table too, so the row of the cow does not hold them
            incoming.events = existing.events
            incoming.treatments = existing.treatments
            //and so are the weighings
            incoming.weighings = existing.weighings
            //the day before a "seen today" (for the undo) is kept on the phone: it stays while the day of the sighting is the same
            if (existing.last_seen_at == incoming.last_seen_at) {
                incoming.prevSeenKnown = existing.prevSeenKnown
                incoming.prevSeenAt = existing.prevSeenAt
            }
            if (existing is Mom && incoming is Mom) {
                incoming.lastCalvingAt = existing.lastCalvingAt
                incoming.lastCalvingDifficulty = existing.lastCalvingDifficulty
                incoming.hardCalvings = existing.hardCalvings
                //the calvings are in another table too, so the row of the cow does not hold them
                incoming.calvings = existing.calvings
            }
        }
        val result = ArrayList(current)
        if (index >= 0) result[index] = incoming else result.add(incoming)
        //the list is sorted by the number of the cow, and by the year of birth for the same number (see CowLabels.byNumberThenBirth)
        return result.sortedWith(CowLabels.byNumberThenBirth)
    }

    //a cow was deleted on the server: null when it is not in the list (or a change of it waits to be sent)
    fun delete(current: List<Cow>, id: Int): List<Cow>? {
        val existing = current.firstOrNull { it.id == id } ?: return null
        if (existing.pendingSync) return null
        return current.filter { it.id != id }
    }
}
