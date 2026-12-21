package com.israel.cowboyfriend.global

import com.israel.cowboyfriend.DB.CalvingRowDto
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome

/**
 * a row of the table calvings as a [Calving] of the list of a mother (Mom.calvings). the calves are the rows of calving_calves that were read
 * with it, and the calf of the older column calf_id (the two are kept in step by the database, so each calf is counted once): a calving with twins
 * is one row with two calves. the size of the litter is the one the row says, but never less than the calves that are known. a day that cannot be
 * read is 0 (the table does not allow it empty)
 */
fun CalvingRowDto.toCalving(): Calving {
    val calves = (calving_calves.map { it.calf_id } + listOfNotNull(calf_id)).distinct()
    return Calving(
        id = id,
        motherId = mother_id,
        calvedAt = parseTimestampMillis(calved_at) ?: 0L,
        sireId = sire_id,
        litterSize = maxOf(litter_size ?: 1, calves.size, 1),
        difficulty = difficulty,
        outcome = CalvingOutcome.fromStored(calf_outcome),
        calfIds = calves,
        latitude = latitude,
        longitude = longitude,
        notes = notes,
        milkScore = milk_score,
        recordedBy = recorded_by,
        recordedAt = parseTimestampMillis(created_at)
    )
}
