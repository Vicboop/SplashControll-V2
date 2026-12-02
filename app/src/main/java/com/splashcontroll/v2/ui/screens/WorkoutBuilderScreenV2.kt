package com.splashcontroll.v2.ui.screens

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.SplashCard
import com.splashcontroll.v2.ui.components.SplashPrimaryButton
import com.splashcontroll.v2.ui.components.SplashTextField
import com.splashcontroll.v2.ui.components.TabularTimeText
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutBuilderScreenV2(
    onLaunchInTimer: (plan: WorkoutPlan, blockIndex: Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val customPlans by WorkoutPlanStore.customPlans.collectAsState()
    val templates = remember { defaultWorkoutTemplates() }
    val allPlans = remember(customPlans, templates) { customPlans + templates }

    var editingPlan by remember { mutableStateOf<WorkoutPlan?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var expandedPlanId by remember { mutableStateOf<String?>(allPlans.firstOrNull()?.id) }

    fun sharePlan(plan: WorkoutPlan) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, plan.formatShareText())
        }
        context.startActivity(Intent.createChooser(intent, "Partilhar plano de treino"))
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Planos de Treino", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { editingPlan = null; showCreateSheet = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Novo Plano", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SplashTheme.colors.background,
                    titleContentColor = SplashTheme.colors.textPrimary,
                    navigationIconContentColor = SplashTheme.colors.textPrimary
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Seleciona um modelo ou cria o teu plano de treino. Podes lançar qualquer série diretamente no Cronómetro Pro.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SplashTheme.colors.textSecondary
                )
            }

            items(allPlans, key = { it.id }) { plan ->
                val expanded = expandedPlanId == plan.id
                SplashCard(
                    modifier = Modifier.animateContentSize(),
                    onClick = { expandedPlanId = if (expanded) null else plan.id }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = (if (plan.isTemplate) SplashTheme.colors.aquatic else SplashTheme.colors.brandPrimary).copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        if (plan.isTemplate) "MODELO PRO" else "MEU PLANO",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (plan.isTemplate) SplashTheme.colors.aquatic else SplashTheme.colors.brandPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    "${plan.blocks.size} blocos",
                                    fontSize = 11.sp,
                                    color = SplashTheme.colors.textMuted
                                )
                            }
                            Text(plan.title, style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                            if (plan.focus.isNotBlank()) {
                                Text(plan.focus, style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            TabularTimeText("${plan.totalMeters}m", fontSize = 18.sp, color = SplashTheme.colors.brandPrimary)
                            Text("~${plan.estimatedMinutes} min", fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                        }
                    }

                    // Zone volume bar
                    if (plan.totalMeters > 0) {
                        Spacer(Modifier.height(10.dp))
                        val byZone = plan.blocks.groupBy { it.zone }.mapValues { it.value.sumOf { b -> b.totalMeters } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                        ) {
                            WorkoutZone.entries.forEach { z ->
                                val m = byZone[z] ?: 0
                                if (m > 0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(m.toFloat())
                                            .fillMaxHeight()
                                            .background(zoneColor(z))
                                    )
                                }
                            }
                        }
                    }

                    if (expanded) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = SplashTheme.colors.border)
                        Spacer(Modifier.height(10.dp))

                        plan.blocks.forEachIndexed { idx, block ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = zoneColor(block.zone).copy(alpha = 0.16f)) {
                                    Text(
                                        block.zone.code,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = zoneColor(block.zone),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${block.reps}×${block.distanceMeters}m ${strokeLabelPt(block.style)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = strokeColor(block.style)
                                    )
                                    val sub = buildString {
                                        append(block.category.labelPt)
                                        if (block.restSeconds > 0) append(" · desc ${block.restSeconds}s")
                                        if (block.notes.isNotBlank()) append(" · ${block.notes}")
                                    }
                                    Text(sub, fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                                }
                                FilledTonalIconButton(
                                    onClick = { onLaunchInTimer(plan, idx) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Executar bloco", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onLaunchInTimer(plan, 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                                modifier = Modifier.weight(1.3f)
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Executar no Cronómetro", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { sharePlan(plan) }) {
                                Icon(Icons.Default.Share, contentDescription = "Partilhar", tint = SplashTheme.colors.textPrimary)
                            }
                            if (!plan.isTemplate) {
                                IconButton(onClick = { editingPlan = plan; showCreateSheet = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editar", tint = SplashTheme.colors.textPrimary)
                                }
                                IconButton(onClick = { WorkoutPlanStore.deletePlan(plan.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar", tint = SplashTheme.colors.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        CreateOrEditWorkoutSheet(
            initial = editingPlan,
            onSave = { plan ->
                WorkoutPlanStore.savePlan(plan)
                expandedPlanId = plan.id
                showCreateSheet = false
            },
            onDismiss = { showCreateSheet = false }
        )
    }
}

private fun zoneColor(zone: WorkoutZone): Color = when (zone) {
    WorkoutZone.A1 -> Color(0xFF0EA5E9)
    WorkoutZone.A2 -> Color(0xFF0F9D58)
    WorkoutZone.AT -> Color(0xFF0066CC)
    WorkoutZone.VO2 -> Color(0xFFD97706)
    WorkoutZone.AN -> Color(0xFFD92D20)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateOrEditWorkoutSheet(
    initial: WorkoutPlan?,
    onSave: (WorkoutPlan) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var focus by remember(initial) { mutableStateOf(initial?.focus.orEmpty()) }
    var blocks by remember(initial) {
        mutableStateOf(
            initial?.blocks ?: listOf(
                WorkoutBlock(category = WorkoutCategory.WARMUP, reps = 1, distanceMeters = 300, style = "Freestyle", restSeconds = 20, zone = WorkoutZone.A1),
                WorkoutBlock(category = WorkoutCategory.MAIN_SET, reps = 8, distanceMeters = 100, style = "Freestyle", restSeconds = 20, zone = WorkoutZone.AT)
            )
        )
    }

    // Quick block builder fields
    var bCat by remember { mutableStateOf(WorkoutCategory.MAIN_SET) }
    var bReps by remember { mutableStateOf("4") }
    var bDist by remember { mutableStateOf("100") }
    var bStyle by remember { mutableStateOf("Freestyle") }
    var bRest by remember { mutableStateOf("20") }
    var bZone by remember { mutableStateOf(WorkoutZone.AT) }
    var bNotes by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SplashTheme.colors.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial != null) "Editar plano de treino" else "Novo plano de treino", style = MaterialTheme.typography.titleLarge)
            SplashTextField(value = title, onValueChange = { title = it }, label = "Nome do plano * (ex: Treino Terça Velocidade)")
            SplashTextField(value = focus, onValueChange = { focus = it }, label = "Objetivo / foco (opcional)")

            Text("BLOCOS DO PLANO (${blocks.sumOf { it.totalMeters }}m)", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.brandPrimary)
            blocks.forEachIndexed { idx, b ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${idx + 1}. ${b.category.labelPt}: ${b.reps}×${b.distanceMeters}m ${strokeLabelPt(b.style)} (${b.zone.code}, ${b.restSeconds}s)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { blocks = blocks.filterNot { it.id == b.id } }) {
                        Icon(Icons.Default.Close, contentDescription = "Remover", tint = SplashTheme.colors.error, modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = SplashTheme.colors.border)
            Text("ADICIONAR BLOCO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(WorkoutCategory.entries) { cat ->
                    FilterChip(selected = bCat == cat, onClick = { bCat = cat }, label = { Text(cat.labelPt, fontSize = 11.sp) })
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("Freestyle", "Backstroke", "Breaststroke", "Butterfly", "Medley")) { st ->
                    FilterChip(selected = bStyle == st, onClick = { bStyle = st }, label = { Text(strokeLabelPt(st), fontSize = 11.sp) })
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(WorkoutZone.entries) { z ->
                    FilterChip(selected = bZone == z, onClick = { bZone = z }, label = { Text(z.code, fontSize = 11.sp) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SplashTextField(value = bReps, onValueChange = { bReps = it.filter(Char::isDigit) }, label = "Reps", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                SplashTextField(value = bDist, onValueChange = { bDist = it.filter(Char::isDigit) }, label = "Dist (m)", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                SplashTextField(value = bRest, onValueChange = { bRest = it.filter(Char::isDigit) }, label = "Desc (s)", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
            }
            SplashTextField(value = bNotes, onValueChange = { bNotes = it }, label = "Nota técnica (opcional)")
            OutlinedButton(
                onClick = {
                    blocks = blocks + WorkoutBlock(
                        category = bCat,
                        reps = bReps.toIntOrNull()?.coerceAtLeast(1) ?: 4,
                        distanceMeters = bDist.toIntOrNull()?.coerceAtLeast(25) ?: 100,
                        style = bStyle,
                        restSeconds = bRest.toIntOrNull()?.coerceAtLeast(0) ?: 20,
                        zone = bZone,
                        notes = bNotes.trim()
                    )
                    bNotes = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Adicionar bloco ao plano")
            }

            SplashPrimaryButton(
                text = "Guardar plano de treino",
                enabled = title.isNotBlank() && blocks.isNotEmpty(),
                onClick = {
                    onSave(
                        WorkoutPlan(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            title = title.trim(),
                            focus = focus.trim(),
                            blocks = blocks,
                            isTemplate = false
                        )
                    )
                }
            )
        }
    }
}
