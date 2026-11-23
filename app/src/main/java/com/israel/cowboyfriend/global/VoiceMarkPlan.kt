package com.israel.cowboyfriend.global

import com.israel.cowboyfriend.classes.Cow
import java.util.Calendar

/**
 * What the voice marking of the grid does with the animals that were said ("12 26 פסיק 7 24"): for every spoken animal one row that says what happens to it,
 * and the animals that will be marked as seen. nothing is guessed: a number that several animals have, with no year said, is not marked (the user says the
 * year), and a dead animal or one that was already seen today is left as it is. the same animal said twice is marked once.
 */
class VoiceMarkPlan private constructor(val rows: List<Row>, val toMark: List<Cow>) {

    enum class Kind { WILL_MARK, ALREADY_SEEN, DEAD, MISSING, AMBIGUOUS }

    /** one spoken animal: its name for the screen ("12 ’26", or what was said when there is no such animal) and what happens to it */
    data class Row(val name: String, val kind: Kind)

    companion object {
        /** the last two digits of the year of birth, null when the birth date is not known */
        fun birthYearTwoDigits(cow: Cow): Int? {
            val created = cow.created_at ?: return null
            return Calendar.getInstance().apply { timeInMillis = created }.get(Calendar.YEAR) % 100
        }

        fun of(queries: List<CowQuery>, cows: List<Cow>, now: Long = System.currentTimeMillis()): VoiceMarkPlan {
            val rows = ArrayList<Row>()
            val toMark = LinkedHashMap<Int, Cow>()
            for (query in queries) {
                val matches = cows.filter { cow -> cow.number == query.number && (query.year == null || birthYearTwoDigits(cow) == query.year) }
                when {
                    matches.isEmpty() -> rows.add(Row(query.label(), Kind.MISSING))
                    matches.size > 1 -> rows.add(Row(query.label(), Kind.AMBIGUOUS))
                    else -> {
                        val cow = matches.first()
                        val name = CowLabels.momLabel(cow.number, cow.created_at) ?: query.label()
                        val id = cow.id
                        when {
                            cow.isCorpse -> rows.add(Row(name, Kind.DEAD))
                            CowIssues.isSeenToday(cow, now) -> rows.add(Row(name, Kind.ALREADY_SEEN))
                            //an animal without an id (added now and not sent yet) cannot be marked from here
                            id == null -> rows.add(Row(name, Kind.MISSING))
                            //said twice: one row, marked once
                            toMark.containsKey(id) -> Unit
                            else -> {
                                toMark[id] = cow
                                rows.add(Row(name, Kind.WILL_MARK))
                            }
                        }
                    }
                }
            }
            return VoiceMarkPlan(rows, toMark.values.toList())
        }
    }
}
