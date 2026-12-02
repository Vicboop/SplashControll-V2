package com.splashcontroll.v2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class WorkoutCategory(val labelPt: String) {
    WARMUP("Aquecimento"),
    DRILLS("Técnica"),
    KICK("Pernas"),
    MAIN_SET("Série Principal"),
    COOLDOWN("Retorno à Calma")
}

enum class WorkoutZone(val code: String, val labelPt: String, val secPer100mEstimate: Int) {
    A1("A1", "Recuperação", 105),
    A2("A2", "Aeróbio Base", 95),
    AT("AT", "Limiar / CSS", 88),
    VO2("VO2", "VO2 Máx", 82),
    AN("AN", "Velocidade", 75)
}

data class WorkoutBlock(
    val id: String = UUID.randomUUID().toString(),
    val category: WorkoutCategory = WorkoutCategory.MAIN_SET,
    val reps: Int = 4,
    val distanceMeters: Int = 100,
    val style: String = "Freestyle",
    val restSeconds: Int = 20,
    val zone: WorkoutZone = WorkoutZone.A2,
    val notes: String = ""
) {
    val totalMeters: Int get() = (reps.coerceAtLeast(1)) * (distanceMeters.coerceAtLeast(25))
    val estimatedSeconds: Int
        get() {
            val swimSec = ((distanceMeters / 100.0) * zone.secPer100mEstimate).toInt().coerceAtLeast(15)
            return reps.coerceAtLeast(1) * (swimSec + restSeconds.coerceAtLeast(0))
        }
}

data class WorkoutPlan(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val focus: String = "",
    val blocks: List<WorkoutBlock> = emptyList(),
    val isTemplate: Boolean = false
) {
    val totalMeters: Int get() = blocks.sumOf { it.totalMeters }
    val estimatedMinutes: Int get() = ((blocks.sumOf { it.estimatedSeconds } + 59) / 60).coerceAtLeast(1)

    fun formatShareText(): String = buildString {
        appendLine("SPLASHCONTROLL V2 · PLANO DE TREINO")
        appendLine(title)
        if (focus.isNotBlank()) appendLine("Foco: $focus")
        appendLine("Volume total: ${totalMeters}m · ~${estimatedMinutes} min")
        appendLine()
        blocks.forEachIndexed { idx, b ->
            val restPart = if (b.restSeconds > 0) " · desc ${b.restSeconds}s" else ""
            appendLine("${idx + 1}. [${b.category.labelPt}] ${b.reps}×${b.distanceMeters}m ${b.style} (${b.zone.code})$restPart")
            if (b.notes.isNotBlank()) appendLine("   Nota: ${b.notes}")
        }
    }.trimEnd()
}

data class ActiveWorkoutRun(
    val plan: WorkoutPlan,
    val currentBlockIndex: Int = 0
) {
    val currentBlock: WorkoutBlock? get() = plan.blocks.getOrNull(currentBlockIndex)
    val hasNext: Boolean get() = currentBlockIndex < plan.blocks.lastIndex
    val hasPrevious: Boolean get() = currentBlockIndex > 0
}

fun defaultWorkoutTemplates(): List<WorkoutPlan> = listOf(
    WorkoutPlan(
        id = "tpl_sprint_speed",
        title = "Velocidade & Sprints 50/100m",
        focus = "Explosão, viragens rápidas e ritmo de prova curta",
        isTemplate = true,
        blocks = listOf(
            WorkoutBlock("b1", WorkoutCategory.WARMUP, 1, 400, "Freestyle", 30, WorkoutZone.A1, "Respiração bilateral 3/5"),
            WorkoutBlock("b2", WorkoutCategory.DRILLS, 4, 50, "Freestyle", 15, WorkoutZone.A1, "Deslize + 6 batimentos de lado"),
            WorkoutBlock("b3", WorkoutCategory.KICK, 4, 50, "Freestyle", 20, WorkoutZone.A2, "25m rápido / 25m solto"),
            WorkoutBlock("b4", WorkoutCategory.MAIN_SET, 8, 50, "Freestyle", 45, WorkoutZone.AN, "Máximo desde o bloco/parede"),
            WorkoutBlock("b5", WorkoutCategory.MAIN_SET, 4, 100, "Freestyle", 60, WorkoutZone.VO2, "Negative split (2º 50m mais rápido)"),
            WorkoutBlock("b6", WorkoutCategory.COOLDOWN, 1, 200, "Backstroke", 0, WorkoutZone.A1, "Soltar ombros")
        )
    ),
    WorkoutPlan(
        id = "tpl_aerobic_css",
        title = "Base Aeróbia & Limiar CSS",
        focus = "Resistência específica e consistência de parciais",
        isTemplate = true,
        blocks = listOf(
            WorkoutBlock("c1", WorkoutCategory.WARMUP, 1, 400, "Freestyle", 20, WorkoutZone.A1, "Progressivo por cada 100m"),
            WorkoutBlock("c2", WorkoutCategory.DRILLS, 4, 100, "Medley", 20, WorkoutZone.A1, "50m técnica / 50m completo"),
            WorkoutBlock("c3", WorkoutCategory.MAIN_SET, 10, 100, "Freestyle", 15, WorkoutZone.AT, "Manter exatamente o ritmo CSS"),
            WorkoutBlock("c4", WorkoutCategory.MAIN_SET, 4, 200, "Freestyle", 25, WorkoutZone.A2, "Ritmo uniforme com boa amplitude"),
            WorkoutBlock("c5", WorkoutCategory.COOLDOWN, 1, 200, "Freestyle", 0, WorkoutZone.A1, "Nado suave")
        )
    ),
    WorkoutPlan(
        id = "tpl_medley_tech",
        title = "Técnica & 4 Estilos (Medley)",
        focus = "Eficiência de braçada e transições nos 4 estilos",
        isTemplate = true,
        blocks = listOf(
            WorkoutBlock("m1", WorkoutCategory.WARMUP, 1, 300, "Freestyle", 20, WorkoutZone.A1, "Foco no deslize"),
            WorkoutBlock("m2", WorkoutCategory.DRILLS, 4, 50, "Butterfly", 20, WorkoutZone.A2, "Um braço de cada vez"),
            WorkoutBlock("m3", WorkoutCategory.DRILLS, 4, 50, "Backstroke", 15, WorkoutZone.A2, "Saída subaquática 10m"),
            WorkoutBlock("m4", WorkoutCategory.DRILLS, 4, 50, "Breaststroke", 20, WorkoutZone.A2, "2 pernadas por 1 braçada"),
            WorkoutBlock("m5", WorkoutCategory.MAIN_SET, 6, 100, "Medley", 30, WorkoutZone.AT, "Viragens limpas em cada transição"),
            WorkoutBlock("m6", WorkoutCategory.COOLDOWN, 1, 200, "Freestyle", 0, WorkoutZone.A1, "Relaxar")
        )
    ),
    WorkoutPlan(
        id = "tpl_race_taper",
        title = "Ativação Pré-Competição",
        focus = "Sensibilidade na água, partidas e ritmo de prova sem fadiga",
        isTemplate = true,
        blocks = listOf(
            WorkoutBlock("r1", WorkoutCategory.WARMUP, 1, 300, "Freestyle", 30, WorkoutZone.A1, "Muito solto"),
            WorkoutBlock("r2", WorkoutCategory.DRILLS, 4, 50, "Freestyle", 20, WorkoutZone.A1, "Contar braçadas por piscina"),
            WorkoutBlock("r3", WorkoutCategory.MAIN_SET, 4, 50, "Freestyle", 45, WorkoutZone.VO2, "Ritmo exato de prova de 100m"),
            WorkoutBlock("r4", WorkoutCategory.MAIN_SET, 4, 25, "Freestyle", 45, WorkoutZone.AN, "Arranque explosivo + chegada forte"),
            WorkoutBlock("r5", WorkoutCategory.COOLDOWN, 1, 200, "Backstroke", 0, WorkoutZone.A1, "Recuperação ativa")
        )
    )
)

fun serializeWorkoutPlansJson(plans: List<WorkoutPlan>): String {
    val arr = JSONArray()
    plans.forEach { p ->
        val bArr = JSONArray()
        p.blocks.forEach { b ->
            bArr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("category", b.category.name)
                    .put("reps", b.reps)
                    .put("dist", b.distanceMeters)
                    .put("style", b.style)
                    .put("rest", b.restSeconds)
                    .put("zone", b.zone.name)
                    .put("notes", b.notes)
            )
        }
        arr.put(
            JSONObject()
                .put("id", p.id)
                .put("title", p.title)
                .put("focus", p.focus)
                .put("isTemplate", p.isTemplate)
                .put("blocks", bArr)
        )
    }
    return arr.toString()
}

fun deserializeWorkoutPlansJson(raw: String): List<WorkoutPlan> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val bArr = o.optJSONArray("blocks") ?: JSONArray()
                val blocks = buildList {
                    for (j in 0 until bArr.length()) {
                        val bo = bArr.optJSONObject(j) ?: continue
                        add(
                            WorkoutBlock(
                                id = bo.optString("id", UUID.randomUUID().toString()),
                                category = runCatching { WorkoutCategory.valueOf(bo.optString("category")) }.getOrDefault(WorkoutCategory.MAIN_SET),
                                reps = bo.optInt("reps", 4).coerceAtLeast(1),
                                distanceMeters = bo.optInt("dist", 100).coerceAtLeast(25),
                                style = bo.optString("style", "Freestyle"),
                                restSeconds = bo.optInt("rest", 20).coerceAtLeast(0),
                                zone = runCatching { WorkoutZone.valueOf(bo.optString("zone")) }.getOrDefault(WorkoutZone.A2),
                                notes = bo.optString("notes", "")
                            )
                        )
                    }
                }
                add(
                    WorkoutPlan(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title", "Plano sem título"),
                        focus = o.optString("focus", ""),
                        blocks = blocks,
                        isTemplate = o.optBoolean("isTemplate", false)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

object WorkoutPlanStore {
    private const val PREFS = "splash_v2_workouts"
    private const val KEY_PLANS = "custom_plans_json"

    private val _customPlans = MutableStateFlow<List<WorkoutPlan>>(emptyList())
    val customPlans: StateFlow<List<WorkoutPlan>> = _customPlans.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PLANS, "").orEmpty()
        _customPlans.value = deserializeWorkoutPlansJson(raw)
    }

    fun savePlan(plan: WorkoutPlan) {
        val next = _customPlans.value.filterNot { it.id == plan.id } + plan.copy(isTemplate = false)
        _customPlans.value = next
        persist(next)
    }

    fun deletePlan(planId: String) {
        val next = _customPlans.value.filterNot { it.id == planId }
        _customPlans.value = next
        persist(next)
    }

    private fun persist(plans: List<WorkoutPlan>) {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_PLANS, serializeWorkoutPlansJson(plans))
            ?.apply()
    }
}
