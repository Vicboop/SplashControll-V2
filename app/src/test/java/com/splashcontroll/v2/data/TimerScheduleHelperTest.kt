package com.splashcontroll.v2.data

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class TimerScheduleHelperTest {

    @Test
    fun parseClockMinutesHandlesColonAndHFormat() {
        assertEquals(18 * 60 + 30, parseClockMinutesOfDay("18:30"))
        assertEquals(6 * 60 + 15, parseClockMinutesOfDay("6h15"))
        assertNull(parseClockMinutesOfDay("25:00"))
        assertNull(parseClockMinutesOfDay("invalid"))
    }

    @Test
    fun findScheduledGroupNowMatchesWithinTrainingWindow() {
        // Wednesday 18:45
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 18, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val topKids = AuthRepository.TrainingGroup(
            id = "g1",
            name = "TopKids",
            schedule = listOf(AuthRepository.ScheduleSlot("Quarta", "18:30"))
        )
        val morning = AuthRepository.TrainingGroup(
            id = "g2",
            name = "Manhã",
            schedule = listOf(AuthRepository.ScheduleSlot("Quarta", "07:00"))
        )

        val match = findScheduledGroupNow(listOf(morning, topKids), cal)
        assertNotNull(match)
        assertEquals("g1", match!!.group.id)
        assertEquals("18:30", match.slot.time)
    }

    @Test
    fun orderAthletesForTeamImportPreservesLastSessionOrderAndSelection() {
        val a1 = AuthRepository.AthleteProfile("1", "Ana", "")
        val a2 = AuthRepository.AthleteProfile("2", "Bruno", "")
        val a3 = AuthRepository.AthleteProfile("3", "Carla", "")
        val a4 = AuthRepository.AthleteProfile("4", "Diogo", "")

        // Last session used Carla first, then Ana (Bruno & Diogo were absent)
        val ordered = orderAthletesForTeamImport(listOf(a1, a2, a3, a4), listOf("3", "1"))
        assertEquals(listOf("3", "1", "2", "4"), ordered.orderedAthletes.map { it.id })
        assertEquals(listOf("3", "1"), ordered.preselectedIds)

        // First session (empty history): all members preselected alphabetically
        val firstTime = orderAthletesForTeamImport(listOf(a4, a2, a1), emptyList())
        assertEquals(listOf("1", "2", "4"), firstTime.orderedAthletes.map { it.id })
        assertEquals(listOf("1", "2", "4"), firstTime.preselectedIds)
    }

    @Test
    fun moveItemInListReordersSafelyUpAndDown() {
        val base = listOf("P1", "P2", "P3", "P4")
        assertEquals(listOf("P3", "P1", "P2", "P4"), moveItemInList(base, 2, 0))
        assertEquals(listOf("P2", "P3", "P1", "P4"), moveItemInList(base, 0, 2))
        assertEquals(base, moveItemInList(base, 1, 1))
        assertEquals(base, moveItemInList(base, -1, 2))
        assertEquals(base, moveItemInList(base, 1, 10))
    }
}
