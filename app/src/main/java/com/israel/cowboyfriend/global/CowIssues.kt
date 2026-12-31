package com.israel.cowboyfriend.global

import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom

/**
 * Which cows need attention. the rules are the same as in the database (the view cow_status in supabase/tours_schema.sql),
 * so the list of the app and the summary of a tour agree. a corpse never needs attention.
 */
object CowIssues {

    //a cow that was not seen for this many days needs attention (the same number as in the view cow_status)
    const val NOT_SEEN_DAYS = 14

    //false in an app that does not use the ear tag (R.bool.has_ear_tag, set when the app opens): then a missing tag is not a problem
    var earTagCounts = true

    private const val DAY_MILLIS = 86_400_000L

    /**
     * the problems of a cow, as the keys of the summary of a tour: calf_without_mom, calf_without_tag, health_issue,
     * hard_calving, not_seen_14d, never_seen, no_location (empty = nothing to attend)
     */
    fun of(cow: Cow, now: Long = System.currentTimeMillis()): List<String> {
        if (cow.isCorpse) return emptyList()
        val issues = ArrayList<String>()
        if (CowLabels.typeIndex(cow.cowType) == CowLabels.TYPE_CALF) {
            //the calf was not seen together with its mother at its last visit
            val withMomAt = (cow as? Calf)?.with_mom
            val withMom = withMomAt != null && withMomAt == cow.last_seen_at
            if (!withMom) issues.add("calf_without_mom")
            if (earTagCounts && cow.isMarkedTag != true) issues.add("calf_without_tag")
        }
        //the mother of this calf was seen today and the calf was not (the flag is worked out when the list is loaded)
        if (cow.momSeenCalfNot) issues.add("calf_mom_seen")
        if (cow.hasHealthProblem()) issues.add("health_issue")
        //a hard calving in the last days: the cow is watched for the problems that follow it
        if (isInHardCalvingPeriod(cow, now)) issues.add("hard_calving")
        val lastSeen = cow.last_seen_at
        if (lastSeen == null) issues.add("never_seen")
        else if ((now - lastSeen) / DAY_MILLIS >= NOT_SEEN_DAYS) issues.add("not_seen_14d")
        if (cow.latitude == null || cow.longitude == null) issues.add("no_location")
        return issues
    }

    //true when the last calving of the cow was hard and it was less than CalvingDifficulty.HARD_DAYS days ago
    fun isInHardCalvingPeriod(cow: Cow, now: Long = System.currentTimeMillis()): Boolean {
        //only a mother has a last calving
        val mom = cow as? Mom ?: return false
        val at = mom.lastCalvingAt ?: return false
        val difficulty = mom.lastCalvingDifficulty ?: return false
        return CalvingDifficulty.isHard(difficulty) && (now - at) / DAY_MILLIS < CalvingDifficulty.HARD_DAYS
    }

    //true when the cow has at least one problem
    fun needsAttention(cow: Cow): Boolean = of(cow).isNotEmpty()

    /** true when the animal was seen today (the same day, month and year as [now]) */
    fun isSeenToday(cow: Cow, now: Long = System.currentTimeMillis()): Boolean {
        val seen = cow.last_seen_at ?: return false
        val a = java.util.Calendar.getInstance().apply { timeInMillis = seen }
        val b = java.util.Calendar.getInstance().apply { timeInMillis = now }
        return a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)
    }
}
