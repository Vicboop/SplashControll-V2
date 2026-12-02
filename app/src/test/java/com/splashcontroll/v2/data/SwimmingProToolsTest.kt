package com.splashcontroll.v2.data

import org.junit.Assert.*
import org.junit.Test

class SwimmingProToolsTest {

    @Test
    fun aquaPointsEquals1000AtBaseTimeAndDropsMonotonically() {
        // 100m Freestyle SCM Male base is 44.84s
        val wrPts = AquaPointsCalculator.computePoints("Freestyle", 100, 44_840L, PoolCourse.SCM_25, SwimmerSex.MALE)
        assertEquals(1000, wrPts)

        val solidPts = AquaPointsCalculator.computePoints("Freestyle", 100, 56_000L, PoolCourse.SCM_25, SwimmerSex.MALE)!!
        val slowerPts = AquaPointsCalculator.computePoints("Freestyle", 100, 62_000L, PoolCourse.SCM_25, SwimmerSex.MALE)!!
        assertTrue(solidPts in 450..600)
        assertTrue(solidPts > slowerPts)
    }

    @Test
    fun cssCalculatorProducesOrderedTrainingZones() {
        // 400m in 5:20.00 (320s), 200m in 2:30.00 (150s) -> diff 170s -> 85.0s / 100m (1:25.00)
        val res = CssCalculator.calculate(320_000L, 150_000L)
        assertNotNull(res)
        assertEquals(85_000L, res!!.cssPacePer100mMillis)
        assertEquals(5, res.zones.size)
        // A1 slowest (highest ms) -> AN fastest (lowest ms)
        for (i in 0 until res.zones.lastIndex) {
            assertTrue(res.zones[i].pacePer100mMillis > res.zones[i + 1].pacePer100mMillis)
        }
    }

    @Test
    fun courseConverterIsReversibleBetween25mAnd50m() {
        val scmMs = 60_000L
        val lcmMs = CourseConverter.convert(scmMs, "Freestyle", 100, PoolCourse.SCM_25, SwimmerSex.MALE)!!
        assertTrue(lcmMs > scmMs) // 50m pool is slower than 25m due to fewer turns
        val roundTrip = CourseConverter.convert(lcmMs, "Freestyle", 100, PoolCourse.LCM_50, SwimmerSex.MALE)!!
        assertEquals(scmMs, roundTrip)
    }

    @Test
    fun relayOptimizerSolvesMedleyConflictGlobally() {
        // Athlete 1 is fast in Back (58s) AND Fly (56s)
        // Athlete 2 is decent in Back (60s) only -> optimal assigns A2=Back, A1=Fly!
        val a1 = AuthRepository.AthleteProfile(
            id = "1", name = "A1", email = "", gender = "Masculino",
            raceBackstroke = listOf(AuthRepository.PerformanceEntry("100m", "58.00")),
            raceButterfly = listOf(AuthRepository.PerformanceEntry("100m", "56.00"))
        )
        val a2 = AuthRepository.AthleteProfile(
            id = "2", name = "A2", email = "", gender = "Masculino",
            raceBackstroke = listOf(AuthRepository.PerformanceEntry("100m", "1:00.00")),
            raceButterfly = listOf(AuthRepository.PerformanceEntry("100m", "1:15.00"))
        )
        val a3 = AuthRepository.AthleteProfile(
            id = "3", name = "A3", email = "", gender = "Feminino",
            raceBreaststroke = listOf(AuthRepository.PerformanceEntry("100m", "1:08.00"))
        )
        val a4 = AuthRepository.AthleteProfile(
            id = "4", name = "A4", email = "", gender = "Feminino",
            raceFreestyle = listOf(AuthRepository.PerformanceEntry("100m", "55.00"))
        )

        val lineup = RelayOptimizer.findOptimalLineup(listOf(a1, a2, a3, a4), RelayEventType.MEDLEY_4X100, RelayGenderRule.MIXED_2M_2F)
        assertNotNull(lineup)
        assertEquals("2", lineup!!.legs[0].athlete.id) // Backstroke -> A2 (60s)
        assertEquals("3", lineup.legs[1].athlete.id)   // Breaststroke -> A3 (68s)
        assertEquals("1", lineup.legs[2].athlete.id)   // Butterfly -> A1 (56s)
        assertEquals("4", lineup.legs[3].athlete.id)   // Freestyle -> A4 (55s)
        assertEquals(239_000L, lineup.totalMillis)     // 60+68+56+55 = 239s (vs greedy 58+68+75+55 = 256s!)
    }

    @Test
    fun splitStrategyDetectsNegativeEvenAndPositiveSplits() {
        val neg = analyzeSplitStrategy(listOf(31_000L, 29_500L))!!
        assertEquals(SplitStrategy.NEGATIVE, neg.strategy)
        assertEquals(-1_500L, neg.deltaMillis)

        val even = analyzeSplitStrategy(listOf(30_000L, 30_100L))!!
        assertEquals(SplitStrategy.EVEN, even.strategy)

        val pos = analyzeSplitStrategy(listOf(28_500L, 32_000L))!!
        assertEquals(SplitStrategy.POSITIVE, pos.strategy)
    }

    @Test
    fun workoutTemplatesComputePositiveVolumeAndDuration() {
        val templates = defaultWorkoutTemplates()
        assertEquals(4, templates.size)
        templates.forEach { plan ->
            assertTrue(plan.totalMeters >= 1000)
            assertTrue(plan.estimatedMinutes >= 10)
            assertTrue(plan.formatShareText().contains(plan.title))
        }
    }
}
