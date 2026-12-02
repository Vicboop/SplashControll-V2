package com.splashcontroll.v2.data

// Explicit allowlist: no email, birth date, photo, health fields or credentials.
internal data class SharedTime(val kind: String, val style: String, val distance: String, val time: String, val date: String, val title: String, val comment: String)
internal data class SharedAthlete(val id: String, val name: String, val times: List<SharedTime>)
internal fun sharedAthlete(athlete: AuthRepository.AthleteProfile): SharedAthlete {
    val history = athlete.trainingHistory.map { SharedTime("training", it.style, it.distance, it.time, it.date, it.title, it.comment) }
    val pool = listOf("Freestyle", "Backstroke", "Breaststroke", "Butterfly", "Medley")
    val best = pool.flatMap { style -> athlete.recordEntries(style, false).map { SharedTime("training", style, it.distance, it.time, it.date, it.title, it.comment) } }
    fun key(t: SharedTime) = listOf(t.style, t.distance.lowercase().replace(" ", "").removeSuffix("m"), t.time, t.date)
    val historyKeys = history.map(::key).toSet()
    val races = (pool + "Open Water").flatMap { style -> athlete.recordEntries(style, true).map { SharedTime("race", style, it.distance, it.time, it.date, it.title, it.comment) } }
    return SharedAthlete(athlete.id, athlete.name, history + best.filter { key(it) !in historyKeys } + races)
}

internal fun sharedAthletes(athletes: List<AuthRepository.AthleteProfile>, athleteId: String?, groupMemberIds: Set<String>? = null): List<SharedAthlete> =
    athletes.filter { (athleteId == null || it.id == athleteId) && (groupMemberIds == null || it.id in groupMemberIds) }.map(::sharedAthlete)

