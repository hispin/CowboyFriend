package com.israel.cowboyfriend.UI

import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyChecks
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.CowLabels

/** the segments of the bar of the filters of the list of the cows (the main bar: all, groups, calves, cows, bulls) */
enum class FilterGroup { ALL, GROUPS, CALVES, COWS, BULLS }

/**
 * what the list of the cows can show. [group] is the segment of the bar that the filter belongs to (null: no segment, for example the cows that need
 * attention, opened from the summary of a tour); [labelRes] is its name in the menu of its segment. the stage of an animal is compared by its position
 * in the array of the types (the type is saved as Hebrew text whatever the language of the app is)
 */
enum class CowFilter(val group: FilterGroup?, val labelRes: Int) {
    ALL(FilterGroup.ALL, R.string.filter_all),
    //every animal without a number, of all the kinds (only in an app that has unmarked animals, see Unmarked)
    UNMARKED(FilterGroup.ALL, R.string.filter_unmarked),
    ATTENTION(null, R.string.filter_bar_attention),
    CALVES_NOT_SEEN_TODAY(null, R.string.filter_calves_not_seen),
    HEALTH(null, R.string.filter_all),

    //a whole segment, the first row of its menu (only in an app that asks for it, see values/filters.xml)
    ALL_CALVES(FilterGroup.CALVES, R.string.filter_all_calves),
    ALL_COWS(FilterGroup.COWS, R.string.filter_all_cows),
    ALL_BULLS(FilterGroup.BULLS, R.string.filter_all_bulls),

    //calves: a calf that is not weaned, and a male that was weaned and stayed in the herd
    CALF(FilterGroup.CALVES, R.string.filter_calves),
    BREEDING_CALF(FilterGroup.CALVES, R.string.filter_breeding_calves),

    //the calves apart by their sex, in place of CALF (only in an app that asks for it, see values/filters.xml)
    CALF_MALE(FilterGroup.CALVES, R.string.filter_male_calves),
    CALF_FEMALE(FilterGroup.CALVES, R.string.filter_female_calves),

    //cows: nursing (a living calf of hers is not weaned), pregnant (an open pregnancy: also a heifer), heifers, first-cows, and cows that are neither
    NURSING(FilterGroup.COWS, R.string.filter_nursing),
    PREGNANT(FilterGroup.COWS, R.string.filter_pregnant),
    HEIFER(FilterGroup.COWS, R.string.filter_heifers),
    FIRST_COW(FilterGroup.COWS, R.string.filter_first_cows),
    EMPTY_COW(FilterGroup.COWS, R.string.filter_empty_cows),

    //by the pregnancy check of the present round (see PregnancyChecks.current): its result, or no check yet
    CHECK_PREGNANT(FilterGroup.COWS, R.string.filter_check_pregnant),
    CHECK_EMPTY(FilterGroup.COWS, R.string.filter_check_empty),
    CHECK_UNCLEAR(FilterGroup.COWS, R.string.filter_check_unclear),
    NOT_CHECKED(FilterGroup.COWS, R.string.filter_not_checked),

    //bulls: a bull (breeding), and a steer (castrated)
    BULL(FilterGroup.BULLS, R.string.filter_breeding_bulls),
    STEER(FilterGroup.BULLS, R.string.filter_steers),

    //the animals of the group that was chosen in the menu of the groups (see GroupChoice; the menu is made of the groups, not of this entry)
    GROUP(FilterGroup.GROUPS, R.string.filter_groups);

    /** true when [cow] is shown by this filter */
    fun matches(cow: Cow): Boolean {
        val stage = CowLabels.typeIndex(cow.cowType)
        return when (this) {
            ALL -> true
            UNMARKED -> cow.number == null && !cow.isCorpse
            GROUP -> GroupChoice.matches(cow)
            //the cows that need attention (see CowIssues: the same rules as the tour summary)
            ATTENTION -> CowIssues.needsAttention(cow)
            //the young animals: a calf, a breeding calf and a heifer
            CALVES_NOT_SEEN_TODAY ->
                (stage == CowLabels.TYPE_CALF || stage == CowLabels.TYPE_BREEDING_CALF || stage == CowLabels.TYPE_HEIFER) && !CowIssues.isSeenToday(cow)
            //the cows with a health problem (a corpse is not shown)
            HEALTH -> cow.hasHealthProblem() && !cow.isCorpse
            ALL_CALVES -> stage == CowLabels.TYPE_CALF || stage == CowLabels.TYPE_BREEDING_CALF
            ALL_COWS -> stage == CowLabels.TYPE_HEIFER || stage == CowLabels.TYPE_FIRST_COW || stage == CowLabels.TYPE_COW
            ALL_BULLS -> stage == CowLabels.TYPE_BULL || stage == CowLabels.TYPE_STEER
            CALF -> stage == CowLabels.TYPE_CALF
            //a calf without a known sex is only in the whole segment
            CALF_MALE -> stage == CowLabels.TYPE_CALF && CowLabels.genderIndex(cow.gender) == 0
            CALF_FEMALE -> stage == CowLabels.TYPE_CALF && CowLabels.genderIndex(cow.gender) == 1
            BREEDING_CALF -> stage == CowLabels.TYPE_BREEDING_CALF
            //the mark is worked out for the whole list when it is loaded
            NURSING -> cow.isNursing
            //an open pregnancy event (a corpse is not shown)
            PREGNANT -> PregnancyEvents.isPregnant(cow) && cow is Mom && !cow.isCorpse
            HEIFER -> stage == CowLabels.TYPE_HEIFER
            FIRST_COW -> stage == CowLabels.TYPE_FIRST_COW
            EMPTY_COW -> stage == CowLabels.TYPE_COW && !cow.isCorpse && !cow.isNursing && !PregnancyEvents.isPregnant(cow)
            CHECK_PREGNANT -> !cow.isCorpse && PregnancyChecks.current(cow)?.result == CheckResult.PREGNANT
            CHECK_EMPTY -> !cow.isCorpse && PregnancyChecks.current(cow)?.result == CheckResult.EMPTY
            CHECK_UNCLEAR -> !cow.isCorpse && PregnancyChecks.current(cow)?.result == CheckResult.UNCLEAR
            //every living mother (also a young one) that has no check in the present round
            NOT_CHECKED -> PregnancyChecks.canCheck(cow) && PregnancyChecks.current(cow) == null
            BULL -> stage == CowLabels.TYPE_BULL
            STEER -> stage == CowLabels.TYPE_STEER
        }
    }

    companion object {
        /** the filters by the pregnancy check: they have a menu of their own inside the menu of the cows, in this order (who still needs a check first) */
        val PREGNANCY_CHECKS: List<CowFilter> = listOf(NOT_CHECKED, CHECK_PREGNANT, CHECK_EMPTY, CHECK_UNCLEAR)

        /** the filters that show a whole segment ("all the cows") */
        val WHOLE_SEGMENTS: List<CowFilter> = listOf(ALL_CALVES, ALL_COWS, ALL_BULLS)

        /** the calves apart by their sex */
        val CALVES_BY_SEX: List<CowFilter> = listOf(CALF_MALE, CALF_FEMALE)

        /** the kinds in the menu that a segment opens (empty for a segment without a menu), without the filter of the whole segment */
        fun optionsOf(group: FilterGroup): List<CowFilter> = entries.filter { it.group == group && it != GROUP && it !in WHOLE_SEGMENTS && it !in CALVES_BY_SEX }

        /**
         * the rows of the menu of a segment in this app: [calvesBySex] puts the male and the female calves in place of the calves, and
         * [steersOnlyIfAny] leaves the steers out while there are none ([steers]), unless they are what is shown now
         */
        fun menuOf(group: FilterGroup, calvesBySex: Boolean, steersOnlyIfAny: Boolean, steers: Int, current: CowFilter): List<CowFilter> =
            optionsOf(group)
                .flatMap { if (it == CALF && calvesBySex) CALVES_BY_SEX else listOf(it) }
                .filterNot { it == STEER && steersOnlyIfAny && steers == 0 && current != STEER }
    }
}
