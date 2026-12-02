package com.splashcontroll.v2.data

import kotlin.math.pow
import kotlin.math.roundToLong

enum class PoolCourse(val meters: Int, val labelPt: String, val shortPt: String) {
    SCM_25(25, "Piscina Curta (25m)", "25m"),
    LCM_50(50, "Piscina Longa (50m)", "50m")
}

enum class SwimmerSex(val labelPt: String) {
    MALE("Masculino"),
    FEMALE("Feminino")
}

/**
 * World Aquatics (FINA) points engine using modern reference base times (in seconds).
 * Formula: P = floor(1000 * (B / T)^3)
 */
object AquaPointsCalculator {

    private data class EventKey(val style: String, val meters: Int, val course: PoolCourse, val sex: SwimmerSex)

    private val baseTimesSec: Map<EventKey, Double> = buildMap {
        fun add(style: String, meters: Int, scmM: Double, scmF: Double, lcmM: Double, lcmF: Double) {
            put(EventKey(style, meters, PoolCourse.SCM_25, SwimmerSex.MALE), scmM)
            put(EventKey(style, meters, PoolCourse.SCM_25, SwimmerSex.FEMALE), scmF)
            put(EventKey(style, meters, PoolCourse.LCM_50, SwimmerSex.MALE), lcmM)
            put(EventKey(style, meters, PoolCourse.LCM_50, SwimmerSex.FEMALE), lcmF)
        }
        // Freestyle
        add("Freestyle", 50, 20.16, 22.93, 20.91, 23.61)
        add("Freestyle", 100, 44.84, 50.25, 46.40, 51.71)
        add("Freestyle", 200, 99.37, 110.31, 102.00, 112.23)
        add("Freestyle", 400, 212.25, 231.30, 220.07, 235.38)
        add("Freestyle", 800, 440.46, 477.42, 452.12, 484.79)
        add("Freestyle", 1500, 846.88, 908.24, 870.67, 920.48)
        // Backstroke
        add("Backstroke", 50, 22.11, 25.25, 23.55, 26.86)
        add("Backstroke", 100, 48.33, 54.89, 51.60, 57.13)
        add("Backstroke", 200, 105.63, 118.94, 111.92, 123.14)
        // Breaststroke
        add("Breaststroke", 50, 24.95, 28.37, 25.95, 29.16)
        add("Breaststroke", 100, 55.28, 62.36, 56.88, 64.13)
        add("Breaststroke", 200, 120.16, 134.57, 125.48, 137.55)
        // Butterfly
        add("Butterfly", 50, 21.75, 24.38, 22.27, 24.43)
        add("Butterfly", 100, 47.78, 54.05, 49.45, 55.18)
        add("Butterfly", 200, 106.85, 119.61, 110.34, 121.81)
        // Medley
        add("Medley", 100, 49.28, 56.51, 51.80, 58.60)
        add("Medley", 200, 109.63, 121.86, 114.00, 126.12)
        add("Medley", 400, 234.81, 258.94, 242.50, 264.38)
    }

    fun inferSex(genderRaw: String): SwimmerSex {
        val g = normalizeSearchText(genderRaw)
        return if (g.startsWith("f") || g.contains("mulher") || g.contains("wom")) SwimmerSex.FEMALE else SwimmerSex.MALE
    }

    fun computePoints(
        style: String,
        meters: Int,
        timeMillis: Long,
        course: PoolCourse = PoolCourse.SCM_25,
        sex: SwimmerSex = SwimmerSex.MALE
    ): Int? {
        if (timeMillis <= 0L) return null
        val baseSec = baseTimesSec[EventKey(style.trim(), meters, course, sex)] ?: return null
        val swimSec = timeMillis / 1000.0
        val raw = 1000.0 * (baseSec / swimSec).pow(3.0)
        return raw.toInt().coerceIn(1, 1200)
    }

    fun bestAquaScoreForAthlete(
        athlete: AuthRepository.AthleteProfile,
        course: PoolCourse = PoolCourse.SCM_25
    ): Triple<Int, String, Int>? {
        val sex = inferSex(athlete.gender)
        var bestPts = 0
        var bestStyle = ""
        var bestMeters = 0
        for (style in recordStyles) {
            val entries = athlete.swimEntries(style)
            val byDist = entries.mapNotNull { e ->
                val m = e.distanceMeters() ?: return@mapNotNull null
                val ms = parseSwimTimeMillis(e.time)?.takeIf { it > 0L } ?: return@mapNotNull null
                m to ms
            }.groupBy({ it.first }, { it.second }).mapValues { it.value.min() }

            for ((meters, bestMs) in byDist) {
                val pts = computePoints(style, meters, bestMs, course, sex) ?: continue
                if (pts > bestPts) {
                    bestPts = pts
                    bestStyle = style
                    bestMeters = meters
                }
            }
        }
        return if (bestPts > 0) Triple(bestPts, bestStyle, bestMeters) else null
    }
}

data class CssTrainingZone(
    val code: String,
    val namePt: String,
    val descriptionPt: String,
    val pacePer100mMillis: Long,
    val pacePer50mMillis: Long,
    val pacePer25mMillis: Long
)

data class CssAnalysisResult(
    val cssPacePer100mMillis: Long,
    val speedMetersPerSec: Double,
    val zones: List<CssTrainingZone>
)

object CssCalculator {
    fun calculate(t400Millis: Long, t200Millis: Long): CssAnalysisResult? {
        if (t400Millis <= 0L || t200Millis <= 0L) return null
        val diffSec = (t400Millis - t200Millis) / 1000.0
        if (diffSec <= 40.0) return null
        val speedMps = 200.0 / diffSec
        val css100Ms = ((100.0 / speedMps) * 1000.0).roundToLong()

        fun zone(code: String, name: String, desc: String, offsetSecPer100: Double): CssTrainingZone {
            val p100 = (css100Ms + (offsetSecPer100 * 1000.0).roundToLong()).coerceAtLeast(10_000L)
            return CssTrainingZone(
                code = code,
                namePt = name,
                descriptionPt = desc,
                pacePer100mMillis = p100,
                pacePer50mMillis = p100 / 2L,
                pacePer25mMillis = p100 / 4L
            )
        }

        val zones = listOf(
            zone("A1", "Recuperação / Aquecimento", "Nado contínuo leve e técnica", +10.0),
            zone("A2", "Aeróbio Base", "Séries médias (200m–800m), descanso 15–20s", +4.0),
            zone("AT", "Limiar Anaeróbio (CSS)", "Ritmo CSS exato (ex: 10×100m desc. 15s)", 0.0),
            zone("VO2", "VO2 Máximo", "Alta intensidade (ex: 6×100m desc. 30–45s)", -3.5),
            zone("AN", "Velocidade / Anaeróbio", "Sprints curtos (25m–50m) esforço máximo", -7.0)
        )
        return CssAnalysisResult(css100Ms, speedMps, zones)
    }
}

object CourseConverter {
    private fun turnFactorPer50mSec(style: String, sex: SwimmerSex): Double = when (style.trim()) {
        "Freestyle" -> if (sex == SwimmerSex.MALE) 0.80 else 0.72
        "Backstroke" -> if (sex == SwimmerSex.MALE) 1.20 else 1.05
        "Breaststroke" -> if (sex == SwimmerSex.MALE) 1.05 else 0.95
        "Butterfly" -> if (sex == SwimmerSex.MALE) 0.75 else 0.68
        "Medley" -> if (sex == SwimmerSex.MALE) 1.00 else 0.90
        else -> 0.80
    }

    fun convert(
        timeMillis: Long,
        style: String,
        meters: Int,
        from: PoolCourse,
        sex: SwimmerSex = SwimmerSex.MALE
    ): Long? {
        if (timeMillis <= 0L || meters < 50) return null
        val extraTurns = meters / 50.0
        val deltaMs = (extraTurns * turnFactorPer50mSec(style, sex) * 1000.0).roundToLong()
        return when (from) {
            PoolCourse.SCM_25 -> timeMillis + deltaMs
            PoolCourse.LCM_50 -> (timeMillis - deltaMs).coerceAtLeast(10_000L)
        }
    }
}

enum class RelayEventType(
    val titlePt: String,
    val legMeters: Int,
    val legStyles: List<String>
) {
    FREE_4X50("4×50m Livres", 50, listOf("Freestyle", "Freestyle", "Freestyle", "Freestyle")),
    FREE_4X100("4×100m Livres", 100, listOf("Freestyle", "Freestyle", "Freestyle", "Freestyle")),
    FREE_4X200("4×200m Livres", 200, listOf("Freestyle", "Freestyle", "Freestyle", "Freestyle")),
    MEDLEY_4X50("4×50m Estilos", 50, listOf("Backstroke", "Breaststroke", "Butterfly", "Freestyle")),
    MEDLEY_4X100("4×100m Estilos", 100, listOf("Backstroke", "Breaststroke", "Butterfly", "Freestyle"))
}

enum class RelayGenderRule(val labelPt: String) {
    OPEN("Qualquer"),
    MALE_ONLY("Masculino"),
    FEMALE_ONLY("Feminino"),
    MIXED_2M_2F("Misto (2M+2F)")
}

data class RelayLegAssignment(
    val legNumber: Int,
    val style: String,
    val meters: Int,
    val athlete: AuthRepository.AthleteProfile,
    val timeMillis: Long
)

data class RelayLineupResult(
    val eventType: RelayEventType,
    val legs: List<RelayLegAssignment>,
    val totalMillis: Long
)

object RelayOptimizer {
    fun findOptimalLineup(
        athletes: List<AuthRepository.AthleteProfile>,
        eventType: RelayEventType,
        genderRule: RelayGenderRule = RelayGenderRule.OPEN
    ): RelayLineupResult? {
        val eligible = when (genderRule) {
            RelayGenderRule.OPEN, RelayGenderRule.MIXED_2M_2F -> athletes
            RelayGenderRule.MALE_ONLY -> athletes.filter { AquaPointsCalculator.inferSex(it.gender) == SwimmerSex.MALE }
            RelayGenderRule.FEMALE_ONLY -> athletes.filter { AquaPointsCalculator.inferSex(it.gender) == SwimmerSex.FEMALE }
        }
        if (eligible.size < 4) return null

        val meters = eventType.legMeters
        val legStyles = eventType.legStyles

        val candidatesPerLeg: List<List<Pair<AuthRepository.AthleteProfile, Long>>> = legStyles.map { style ->
            eligible.mapNotNull { a ->
                a.personalBestMillis(style, meters)?.let { ms -> a to ms }
            }.sortedBy { it.second }.take(12)
        }
        if (candidatesPerLeg.any { it.isEmpty() }) return null

        var bestTotal = Long.MAX_VALUE
        var bestChosen: List<Pair<AuthRepository.AthleteProfile, Long>>? = null

        val usedIds = HashSet<String>(4)
        val current = ArrayList<Pair<AuthRepository.AthleteProfile, Long>>(4)

        fun dfs(legIdx: Int, runningSum: Long, maleCount: Int, femaleCount: Int) {
            if (runningSum >= bestTotal) return
            if (legIdx == 4) {
                if (genderRule == RelayGenderRule.MIXED_2M_2F && (maleCount != 2 || femaleCount != 2)) return
                bestTotal = runningSum
                bestChosen = current.toList()
                return
            }
            for (cand in candidatesPerLeg[legIdx]) {
                val id = cand.first.id
                if (id in usedIds) continue
                val sex = AquaPointsCalculator.inferSex(cand.first.gender)
                val nextM = maleCount + if (sex == SwimmerSex.MALE) 1 else 0
                val nextF = femaleCount + if (sex == SwimmerSex.FEMALE) 1 else 0
                if (genderRule == RelayGenderRule.MIXED_2M_2F && (nextM > 2 || nextF > 2)) continue

                usedIds.add(id)
                current.add(cand)
                dfs(legIdx + 1, runningSum + cand.second, nextM, nextF)
                current.removeAt(current.lastIndex)
                usedIds.remove(id)
            }
        }

        dfs(0, 0L, 0, 0)
        val winner = bestChosen ?: return null

        // For freestyle relays, place 2nd fastest as lead-off, 3rd, 4th, and fastest as anchor (4th leg)
        val ordered = if (legStyles.distinct().size == 1) {
            val sorted = winner.sortedBy { it.second }
            listOf(sorted[1], sorted[2], sorted[3], sorted[0])
        } else {
            winner
        }

        val legs = ordered.mapIndexed { idx, (athlete, ms) ->
            RelayLegAssignment(
                legNumber = idx + 1,
                style = legStyles[idx],
                meters = meters,
                athlete = athlete,
                timeMillis = ms
            )
        }
        return RelayLineupResult(eventType = eventType, legs = legs, totalMillis = bestTotal)
    }
}

data class RankedAthleteEntry(
    val rank: Int,
    val athlete: AuthRepository.AthleteProfile,
    val timeMillis: Long,
    val deltaFromFirstMillis: Long,
    val aquaPoints: Int?,
    val isRace: Boolean,
    val date: String
)

fun buildTeamLeaderboard(
    athletes: List<AuthRepository.AthleteProfile>,
    style: String,
    meters: Int,
    onlyRace: Boolean = false,
    genderFilter: RelayGenderRule = RelayGenderRule.OPEN,
    groupAthleteIds: Set<String>? = null,
    course: PoolCourse = PoolCourse.SCM_25
): List<RankedAthleteEntry> {
    val filtered = athletes.filter { a ->
        val groupOk = groupAthleteIds == null || a.id in groupAthleteIds
        val sex = AquaPointsCalculator.inferSex(a.gender)
        val genderOk = when (genderFilter) {
            RelayGenderRule.OPEN, RelayGenderRule.MIXED_2M_2F -> true
            RelayGenderRule.MALE_ONLY -> sex == SwimmerSex.MALE
            RelayGenderRule.FEMALE_ONLY -> sex == SwimmerSex.FEMALE
        }
        groupOk && genderOk
    }

    data class RawRow(val athlete: AuthRepository.AthleteProfile, val ms: Long, val isRace: Boolean, val date: String)
    val rows = filtered.mapNotNull { a ->
        val bestRace = bestSwimEntry(a.recordEntries(style, race = true), meters)
        val bestTrain = if (onlyRace) null else bestSwimEntry(a.recordEntries(style, race = false), meters)
        val raceMs = bestRace?.let { parseSwimTimeMillis(it.time) }
        val trainMs = bestTrain?.let { parseSwimTimeMillis(it.time) }
        when {
            raceMs != null && (trainMs == null || raceMs <= trainMs) -> RawRow(a, raceMs, true, bestRace.date)
            trainMs != null -> RawRow(a, trainMs, false, bestTrain.date)
            else -> null
        }
    }.sortedBy { it.ms }

    val leaderMs = rows.firstOrNull()?.ms ?: 0L
    return rows.mapIndexed { idx, row ->
        val sex = AquaPointsCalculator.inferSex(row.athlete.gender)
        RankedAthleteEntry(
            rank = idx + 1,
            athlete = row.athlete,
            timeMillis = row.ms,
            deltaFromFirstMillis = row.ms - leaderMs,
            aquaPoints = AquaPointsCalculator.computePoints(style, meters, row.ms, course, sex),
            isRace = row.isRace,
            date = row.date
        )
    }
}

enum class SplitStrategy(val labelPt: String) {
    NEGATIVE("NEGATIVE SPLIT"),
    EVEN("RITMO UNIFORME"),
    POSITIVE("POSITIVE SPLIT")
}

data class SplitStrategyAnalysis(
    val firstHalfMillis: Long,
    val secondHalfMillis: Long,
    val deltaMillis: Long,
    val strategy: SplitStrategy
)

fun analyzeSplitStrategy(splitMillisList: List<Long>): SplitStrategyAnalysis? {
    if (splitMillisList.size < 2) return null
    val half = splitMillisList.size / 2
    val firstHalf = splitMillisList.take(half).sum()
    val secondHalf = splitMillisList.takeLast(half).sum()
    val delta = secondHalf - firstHalf
    val threshold = (firstHalf * 0.012).roundToLong().coerceAtLeast(150L)
    val strategy = when {
        delta < -threshold -> SplitStrategy.NEGATIVE
        delta > threshold -> SplitStrategy.POSITIVE
        else -> SplitStrategy.EVEN
    }
    return SplitStrategyAnalysis(firstHalf, secondHalf, delta, strategy)
}
