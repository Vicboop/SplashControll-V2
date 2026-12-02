package com.splashcontroll.v2.data

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class SwimAnalyticsTest {

    @Test
    fun formatMillisToSwimTimeFormatsSecondsAndMinutesCorrectly() {
        assertEquals("00.00", formatMillisToSwimTime(0L))
        assertEquals("28.45", formatMillisToSwimTime(28_450L))
        assertEquals("1:02.09", formatMillisToSwimTime(62_090L))
    }

    @Test
    fun pacePer100mCalculatesAccurately() {
        // 200m in 2:20.00 (140,000 ms) => 1:10.00 /100m
        assertEquals(70_000L, computePacePer100mMillis(140_000L, 200))
        assertEquals("1:10.00 /100m", formatPacePer100m("2:20.00", "200m"))
        assertNull(formatPacePer100m("invalid", "100m"))
    }

    @Test
    fun calculateTargetSplitsGeneratesEvenSplitsFor25mAnd50mPools() {
        val splits25 = calculateTargetSplits(60_000L, 100, 25)
        assertEquals(4, splits25.size)
        assertEquals(25, splits25[0].cumulativeMeters)
        assertEquals(15_000L, splits25[0].cumulativeMillis)
        assertEquals(100, splits25.last().cumulativeMeters)
        assertEquals(60_000L, splits25.last().cumulativeMillis)

        val splits50 = calculateTargetSplits(120_000L, 200, 50)
        assertEquals(4, splits50.size)
        assertEquals(50, splits50[0].cumulativeMeters)
        assertEquals(30_000L, splits50[0].lapMillis)
    }

    @Test
    fun goalProgressDetectsAchievedAndRemainingGap() {
        val achieved = computeGoalProgress(goalTimeMillis = 60_000L, currentBestMillis = 59_200L)
        assertTrue(achieved.achieved)
        assertEquals(1f, achieved.progressFraction, 0.001f)
        assertTrue(achieved.statusLabelPt.contains("Atingido"))

        val pending = computeGoalProgress(goalTimeMillis = 60_000L, currentBestMillis = 61_500L)
        assertFalse(pending.achieved)
        assertEquals(1_500L, pending.deltaMillis)
        assertTrue(pending.progressFraction in 0.1f..0.99f)
        assertTrue(pending.statusLabelPt.contains("1.50s"))
    }

    @Test
    fun athleteComparisonComputesHeadToHeadDeltas() {
        val a = AuthRepository.AthleteProfile(
            id = "a1",
            name = "Ana",
            email = "ana@test.pt",
            raceFreestyle = listOf(AuthRepository.PerformanceEntry(distance = "100m", time = "1:02.00"))
        )
        val b = AuthRepository.AthleteProfile(
            id = "b1",
            name = "Bruno",
            email = "bruno@test.pt",
            trainingFreestyle = listOf(AuthRepository.PerformanceEntry(distance = "100m", time = "1:03.50"))
        )
        val rows = computeAthleteComparison(a, b)
        assertEquals(1, rows.size)
        assertEquals("Freestyle", rows[0].style)
        assertEquals(100, rows[0].meters)
        assertEquals(-1_500L, rows[0].deltaMillis) // Ana is 1.5s faster
    }

    @Test
    fun currentWeekActivityFiltersOnlyCurrentMondayToSunday() {
        // Wednesday, 2026-12-02
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val athlete = AuthRepository.AthleteProfile(
            id = "a1",
            name = "Carla",
            email = "carla@test.pt",
            trainingHistory = listOf(
                AuthRepository.TrainingHistoryEntry(date = "02/12/2026", style = "Freestyle", distance = "200m", time = "2:20.00"),
                AuthRepository.TrainingHistoryEntry(date = "01/11/2026", style = "Freestyle", distance = "400m", time = "5:00.00") // old month!
            )
        )
        val week = computeCurrentWeekActivity(listOf(athlete), nowMillis = cal.timeInMillis)
        assertEquals(7, week.size)
        assertEquals(200, week.sumOf { it.totalMeters }) // Only Dec 2 counted, NOT Nov 1!
        assertTrue(week.first { it.dateKey == "02/12/2026" }.isToday)
    }

    @Test
    fun progressionPointsSortChronologicallyAndPickBestPerDay() {
        val athlete = AuthRepository.AthleteProfile(
            id = "a1",
            name = "Diogo",
            email = "diogo@test.pt",
            trainingHistory = listOf(
                AuthRepository.TrainingHistoryEntry(date = "15/10/2026", style = "Freestyle", distance = "100m", time = "1:05.00"),
                AuthRepository.TrainingHistoryEntry(date = "15/10/2026", style = "Freestyle", distance = "100m", time = "1:04.10"),
                AuthRepository.TrainingHistoryEntry(date = "01/10/2026", style = "Freestyle", distance = "100m", time = "1:06.50")
            )
        )
        val pts = computeProgressionPoints(athlete, "Freestyle", 100)
        assertEquals(2, pts.size)
        assertEquals("01/10/2026", pts[0].dateLabel)
        assertEquals("15/10/2026", pts[1].dateLabel)
        assertEquals(64_100L, pts[1].timeMillis)
    }
}
