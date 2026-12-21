package com.israel.cowboyfriend.viewmodel

import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.offline.LocalSummary
import org.json.JSONObject

/** The basic details of an animal as they are in a form: what [RecordsRepository.saveDetails] saves. [place] is a new place (latitude, longitude), null: not changed */
data class AnimalDetails(
    val number: Int?, val gender: String?, val breed: String?, val bornAt: Long?, val markedTag: Boolean?, val place: Pair<Double, Double>? = null,
    //the calvings of a mother that have no record (Mom.calvingsWithoutRecord), null: not changed
    val calvingsBefore: Int? = null,
    //the government number (Cow.electronicTag), empty: taken off, null: not changed
    val governmentNumber: String? = null
) {

    /** puts on [cow] what is different, and gives back the columns that changed (and only them, so what another phone changed meanwhile is not written over) */
    fun applyTo(cow: Cow, now: Long): JSONObject = JSONObject().apply {
        //a number is fixed and not taken away
        if (number != null && number != cow.number) {
            cow.number = number
            put("number", number)
        }
        if (gender != cow.gender) {
            cow.gender = gender
            put("gender", gender ?: JSONObject.NULL)
        }
        if (breed != cow.breed) {
            cow.breed = breed
            put("breed", breed ?: JSONObject.NULL)
        }
        val government = governmentNumber?.trim()
        if (government != null && government != cow.electronicTag.orEmpty().trim()) {
            cow.electronicTag = government.ifEmpty { null }
            put("electronic_tag", cow.electronicTag ?: JSONObject.NULL)
        }
        if (bornAt != null && bornAt != cow.created_at) {
            cow.created_at = bornAt
            put("created_at", LocalSummary.isoOf(bornAt))
            //a day that was chosen is not an estimate any more
            if (cow.birthDateEstimated) {
                cow.birthDateEstimated = false
                put("birth_date_estimated", false)
            }
        }
        if (markedTag != cow.isMarkedTag) {
            cow.isMarkedTag = markedTag
            put("marked_tag", markedTag ?: JSONObject.NULL)
        }
        if (place != null) {
            cow.latitude = place.first
            cow.longitude = place.second
            cow.location_updated_at = now
            put("latitude", place.first)
            put("longitude", place.second)
            put("location_updated_at", now)
        }
        if (cow is Mom && calvingsBefore != null && calvingsBefore != cow.calvingsWithoutRecord()) putCalvings(cow, calvingsBefore)
    }

    //the number of all her calvings: the ones with a record and [before]
    private fun JSONObject.putCalvings(cow: Mom, before: Int) {
        val all = before + cow.calvings.count { it.outcome != CalvingOutcome.ABORTED }
        cow.num_of_calvings = all
        put("num_of_calvings", all)
        //a bought animal has the number from before it came too: it is never less than the one that was corrected
        if (cow.calvingsBeforeArrival != null) {
            cow.calvingsBeforeArrival = before
            put("calvings_before_arrival", before)
        }
    }

    companion object {
        /** the details that [cow] has now, without a new place */
        fun of(cow: Cow) = AnimalDetails(cow.number, cow.gender, cow.breed, cow.created_at, cow.isMarkedTag)
    }
}
