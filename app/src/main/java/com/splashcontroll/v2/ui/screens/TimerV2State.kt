package com.splashcontroll.v2.ui.screens

import android.content.Context
import android.os.SystemClock
import com.splashcontroll.v2.data.formatMillisToSwimTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class LanePhase { IDLE, RUNNING, PAUSED, RESTING }

enum class LaneTargetType { ATHLETES, GROUP, SUBGROUP }

data class LaneLap(
    val cumulativeMillis: Long,
    val splitMillis: Long,
    val restMillis: Long = 0L
)

data class StopwatchLane(
    val id: Int,
    val phase: LanePhase = LanePhase.IDLE,
    val baseElapsedMillis: Long = 0L,
    val startedAtRealtimeMs: Long = 0L,
    val baseRestMillis: Long = 0L,
    val restStartedAtRealtimeMs: Long = 0L,
    val waveStartAtRealtimeMs: Long = 0L,
    val lastSavedElapsedMillis: Long = 0L,
    val isCurrentTimeSaved: Boolean = false,
    val laps: List<LaneLap> = emptyList(),
    val style: String = "Freestyle",
    val distanceMeters: Int = 100,
    val targetType: LaneTargetType = LaneTargetType.ATHLETES,
    val athleteIds: List<String> = emptyList(),
    val targetGroupId: String? = null,
    val targetSubGroupId: String? = null,
    val title: String = "",
    val comment: String = ""
) {
    fun currentElapsedMillis(nowRealtimeMs: Long): Long {
        if (waveStartAtRealtimeMs > 0L && nowRealtimeMs < waveStartAtRealtimeMs) return 0L
        return if (phase == LanePhase.RUNNING) {
            baseElapsedMillis + (nowRealtimeMs - startedAtRealtimeMs).coerceAtLeast(0L)
        } else {
            baseElapsedMillis
        }
    }

    fun currentRestMillis(nowRealtimeMs: Long): Long {
        return if (phase == LanePhase.RESTING) {
            baseRestMillis + (nowRealtimeMs - restStartedAtRealtimeMs).coerceAtLeast(0L)
        } else {
            baseRestMillis
        }
    }

    fun isWaitingForWave(nowRealtimeMs: Long): Boolean =
        phase == LanePhase.RUNNING && waveStartAtRealtimeMs > nowRealtimeMs

    fun waveCountdownSec(nowRealtimeMs: Long): Int =
        (((waveStartAtRealtimeMs - nowRealtimeMs) + 999L) / 1000L).toInt().coerceAtLeast(0)

    fun hasAssignedTarget(): Boolean = when (targetType) {
        LaneTargetType.ATHLETES -> athleteIds.isNotEmpty()
        LaneTargetType.GROUP -> !targetGroupId.isNullOrBlank()
        LaneTargetType.SUBGROUP -> !targetGroupId.isNullOrBlank() && !targetSubGroupId.isNullOrBlank()
    }

    fun formatLapsForSave(poolMeters: Int): List<String> {
        return laps.mapIndexed { idx, lap ->
            val estDist = if (poolMeters > 0) "${(idx + 1) * poolMeters}m" else "#${idx + 1}"
            val base = "$estDist: ${formatMillisToSwimTime(lap.cumulativeMillis)} (+${formatMillisToSwimTime(lap.splitMillis)})"
            if (lap.restMillis > 0L) "$base · desc ${formatMillisToSwimTime(lap.restMillis)}" else base
        }
    }
}

/**
 * Remembers the last ordered list of athletes used per training group so importing a team
 * automatically preselects and orders swimmers exactly like the last session.
 */
object TeamLaneMemoryStore {
    private const val PREFS = "splash_v2_team_lane_memory"

    fun saveOrder(context: Context, groupId: String, orderedAthleteIds: List<String>) {
        if (groupId.isBlank() || orderedAthleteIds.isEmpty()) return
        val arr = JSONArray(orderedAthleteIds.distinct())
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("order_$groupId", arr.toString())
            .apply()
    }

    fun getLastOrder(context: Context, groupId: String): List<String> {
        if (groupId.isBlank()) return emptyList()
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("order_$groupId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i)
                    if (id.isNotBlank()) add(id)
                }
            }
        }.getOrDefault(emptyList())
    }
}

object TimerV2Persistence {
    private const val PREFS = "splash_v2_timer_store"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun saveAsync(context: Context, userId: String, lanes: List<StopwatchLane>) {
        if (userId.isBlank()) return
        val appCtx = context.applicationContext
        val snapshot = lanes.toList()
        val nowWall = System.currentTimeMillis()
        val nowMono = SystemClock.elapsedRealtime()
        ioScope.launch {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { l ->
                    val elapsedNow = l.currentElapsedMillis(nowMono)
                    val restNow = l.currentRestMillis(nowMono)
                    val lapsArr = JSONArray()
                    l.laps.forEach { lap ->
                        lapsArr.put(
                            JSONObject()
                                .put("cum", lap.cumulativeMillis)
                                .put("split", lap.splitMillis)
                                .put("rest", lap.restMillis)
                        )
                    }
                    arr.put(
                        JSONObject()
                            .put("id", l.id)
                            .put("phase", l.phase.name)
                            .put("elapsed", elapsedNow)
                            .put("rest", restNow)
                            .put("lastSaved", l.lastSavedElapsedMillis)
                            .put("isSaved", l.isCurrentTimeSaved)
                            .put("savedWall", nowWall)
                            .put("style", l.style)
                            .put("dist", l.distanceMeters)
                            .put("targetType", l.targetType.name)
                            .put("athleteIds", JSONArray(l.athleteIds))
                            .put("groupId", l.targetGroupId ?: "")
                            .put("subGroupId", l.targetSubGroupId ?: "")
                            .put("title", l.title)
                            .put("comment", l.comment)
                            .put("laps", lapsArr)
                    )
                }
                appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString("lanes_$userId", arr.toString())
                    .apply()
            }
        }
    }

    fun restore(context: Context, userId: String): List<StopwatchLane>? {
        if (userId.isBlank()) return null
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("lanes_$userId", null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return@runCatching null
            val nowWall = System.currentTimeMillis()
            val nowMono = SystemClock.elapsedRealtime()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val phase = runCatching { LanePhase.valueOf(o.optString("phase", "IDLE")) }.getOrDefault(LanePhase.IDLE)
                    val savedWall = o.optLong("savedWall", nowWall)
                    val wallDelta = (nowWall - savedWall).coerceAtLeast(0L)
                    val savedElapsed = o.optLong("elapsed", 0L)
                    val savedRest = o.optLong("rest", 0L)
                    val aIds = buildList {
                        val a = o.optJSONArray("athleteIds") ?: JSONArray()
                        for (j in 0 until a.length()) add(a.optString(j))
                    }.filter { it.isNotBlank() }
                    val laps = buildList {
                        val la = o.optJSONArray("laps") ?: JSONArray()
                        for (j in 0 until la.length()) {
                            val lo = la.optJSONObject(j) ?: continue
                            add(LaneLap(lo.optLong("cum"), lo.optLong("split"), lo.optLong("rest")))
                        }
                    }
                    add(
                        StopwatchLane(
                            id = o.optInt("id", i + 1),
                            phase = phase,
                            baseElapsedMillis = if (phase == LanePhase.RUNNING) savedElapsed + wallDelta else savedElapsed,
                            startedAtRealtimeMs = if (phase == LanePhase.RUNNING) nowMono else 0L,
                            baseRestMillis = if (phase == LanePhase.RESTING) savedRest + wallDelta else savedRest,
                            restStartedAtRealtimeMs = if (phase == LanePhase.RESTING) nowMono else 0L,
                            lastSavedElapsedMillis = o.optLong("lastSaved", 0L),
                            isCurrentTimeSaved = o.optBoolean("isSaved", false),
                            laps = laps,
                            style = o.optString("style", "Freestyle"),
                            distanceMeters = o.optInt("dist", 100).coerceAtLeast(25),
                            targetType = runCatching { LaneTargetType.valueOf(o.optString("targetType", "ATHLETES")) }.getOrDefault(LaneTargetType.ATHLETES),
                            athleteIds = aIds,
                            targetGroupId = o.optString("groupId", "").ifBlank { null },
                            targetSubGroupId = o.optString("subGroupId", "").ifBlank { null },
                            title = o.optString("title", ""),
                            comment = o.optString("comment", "")
                        )
                    )
                }
            }.ifEmpty { null }
        }.getOrNull()
    }
}
