package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.RanchStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class RanchStatsTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun born(year: Int) = Calendar.getInstance().apply { set(year, Calendar.JUNE, 15) }.timeInMillis

    private fun cow(type: String, year: Int, dead: Boolean = false, lastSeen: Long? = now, health: List<String> = emptyList()): Cow {
        val c = Cow.create(1, null, null, null, null, null, 1.0, 2.0, null, lastSeen, type, lastSeen, true)
        c.isCorpse = dead
        c.created_at = born(year)
        c.mirroredHealthIssues = health
        return c
    }

    @Test
    fun herdCountsAliveDeadAndTypes() {
        val stats = RanchStats(listOf(cow("עגל", 2026), cow("עגל", 2026), cow("פרה", 2020), cow("שור", 2019, dead = true)), now)
        assertEquals(3, stats.alive)
        assertEquals(1, stats.dead)
        assertEquals(2, stats.aliveByKind[0])
        assertEquals(1, stats.aliveByKind[2])
    }

    @Test
    fun healthProblemsAreCountedPerCode() {
        val stats = RanchStats(
            listOf(
                cow("פרה", 2020, health = listOf("lameness", "swollen_udder")),
                cow("פרה", 2021, health = listOf("lameness", "other:limping")),
                cow("פרה", 2022)
            ), now
        )
        assertEquals(2, stats.cowsWithHealthProblem)
        assertEquals("lameness" to 2, stats.healthByCode.first())
        assertEquals(1, stats.healthByCode.first { it.first == "other" }.second)
    }

    @Test
    fun theProblemsComeFromTheOpenEventsAndAnInjuryAndAnAttackAreCounted() {
        val lame = cow("פרה", 2020).also {
            it.events = listOf(
                MedicalProblem(1, now, healthIssueCode = "lameness").also { e -> e.id = "e-1" },
                //a pregnancy is a state and not a problem; a problem that was closed is not counted
                Pregnancy(1, now - day),
                MedicalProblem(1, now - 5 * day, healthIssueCode = "eye").also { e -> e.id = "e-2"; e.close(now - day) }
            )
        }
        val hurt = cow("פרה", 2021).also {
            it.events = listOf(Injury(1, now), MedicalProblem(1, now, healthIssueCode = "lameness").also { e -> e.id = "e-3" })
        }
        val attacked = cow("פרה", 2022).also { it.events = listOf(Attack(1, now, predator = "wolf")) }
        val healthy = cow("פרה", 2023).also { it.events = listOf(Pregnancy(1, now)) }

        val stats = RanchStats(listOf(lame, hurt, attacked, healthy), now)

        assertEquals(mapOf("lameness" to 2, "injury" to 1, "attack" to 1), stats.healthByCode.toMap())
        //the cows that need attention because of a problem: three (the pregnant one does not)
        assertEquals(3, stats.cowsWithHealthProblem)
    }

    @Test
    fun anOldCowThatHasOnlyTheColumnOfProblemsIsCountedWithoutPregnant() {
        val stats = RanchStats(listOf(cow("פרה", 2020, health = listOf("pregnant", "eye"))), now)
        assertEquals(listOf("eye" to 1), stats.healthByCode)
    }

    @Test
    fun mortalityByYearOfBirth() {
        val stats = RanchStats(
            listOf(cow("עגל", 2025), cow("עגל", 2025, dead = true), cow("עגל", 2025), cow("פרה", 2024)), now
        )
        val y2025 = stats.years.first { it.year == 2025 }
        assertEquals(3, y2025.registered)
        assertEquals(1, y2025.dead)
        assertEquals(33, y2025.mortalityPercent)
        assertEquals(listOf(2025, 2024), stats.years.map { it.year })
    }

    @Test
    fun attentionCountsCowsAndPoints() {
        //a cow not seen for 20 days needs attention; a cow seen now does not
        val stats = RanchStats(listOf(cow("פרה", 2020, lastSeen = now - 20 * day), cow("פרה", 2021)), now)
        assertEquals(1, stats.attentionCows)
        assertEquals(1, stats.attentionByKey["not_seen_14d"])
        assertEquals(2, stats.allPoints.size)
        assertEquals(1, stats.attentionPoints.size)
    }
}
