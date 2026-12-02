package com.splashcontroll.v2.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.SplashAvatar
import com.splashcontroll.v2.ui.components.SplashCard
import com.splashcontroll.v2.ui.components.SplashEmptyState
import com.splashcontroll.v2.ui.components.TabularTimeText
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelayBuilderScreenV2(
    athletes: List<AuthRepository.AthleteProfile>,
    groups: List<AuthRepository.TrainingGroup>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var eventType by remember { mutableStateOf(RelayEventType.MEDLEY_4X100) }
    var genderRule by remember { mutableStateOf(RelayGenderRule.OPEN) }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var manualOverrides by remember { mutableStateOf<Map<Int, AuthRepository.AthleteProfile>>(emptyMap()) }
    var swapLegNumber by remember { mutableStateOf<Int?>(null) }

    val scopedAthletes = remember(athletes, groups, selectedGroupId) {
        val g = selectedGroupId?.let { id -> groups.firstOrNull { it.id == id } }
        if (g != null) athletes.filter { it.id in g.athleteIds.toSet() } else athletes
    }

    LaunchedEffect(eventType, genderRule, selectedGroupId) {
        manualOverrides = emptyMap()
    }

    val optimal = remember(scopedAthletes, eventType, genderRule) {
        RelayOptimizer.findOptimalLineup(scopedAthletes, eventType, genderRule)
    }

    val effectiveLineup = remember(optimal, manualOverrides) {
        optimal?.let { opt ->
            val legs = opt.legs.map { leg ->
                val override = manualOverrides[leg.legNumber]
                if (override != null) {
                    val ms = override.personalBestMillis(leg.style, leg.meters) ?: leg.timeMillis
                    leg.copy(athlete = override, timeMillis = ms)
                } else leg
            }
            opt.copy(legs = legs, totalMillis = legs.sumOf { it.timeMillis })
        }
    }

    fun shareRelay(lineup: RelayLineupResult) {
        val text = buildString {
            appendLine("SPLASHCONTROLL V2 · ESTAFETA ${lineup.eventType.titlePt.uppercase()}")
            appendLine("Categoria: ${genderRule.labelPt}")
            appendLine("Tempo projetado: ${formatMillisToSwimTime(lineup.totalMillis)}")
            appendLine()
            var cum = 0L
            lineup.legs.forEach { leg ->
                cum += leg.timeMillis
                appendLine("${leg.legNumber}º Percurso (${leg.meters}m ${strokeLabelPt(leg.style)}): ${leg.athlete.name} — ${formatMillisToSwimTime(leg.timeMillis)} (acum. ${formatMillisToSwimTime(cum)})")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Partilhar estafeta"))
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Estafetas Inteligentes", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    if (effectiveLineup != null) {
                        IconButton(onClick = { shareRelay(effectiveLineup) }) {
                            Icon(Icons.Default.Share, contentDescription = "Partilhar estafeta")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SplashTheme.colors.background,
                    titleContentColor = SplashTheme.colors.textPrimary,
                    navigationIconContentColor = SplashTheme.colors.textPrimary,
                    actionIconContentColor = SplashTheme.colors.textPrimary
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
                SplashCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("PROVA DE ESTAFETA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(RelayEventType.entries) { type ->
                                FilterChip(
                                    selected = eventType == type,
                                    onClick = { eventType = type },
                                    label = { Text(type.titlePt, fontSize = 12.sp) }
                                )
                            }
                        }
                        Text("CATEGORIA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(RelayGenderRule.entries) { rule ->
                                FilterChip(
                                    selected = genderRule == rule,
                                    onClick = { genderRule = rule },
                                    label = { Text(rule.labelPt, fontSize = 12.sp) }
                                )
                            }
                        }
                        if (groups.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedGroupId == null,
                                        onClick = { selectedGroupId = null },
                                        label = { Text("Toda a equipa") }
                                    )
                                }
                                items(groups, key = { it.id }) { g ->
                                    FilterChip(
                                        selected = selectedGroupId == g.id,
                                        onClick = { selectedGroupId = g.id },
                                        label = { Text(g.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (effectiveLineup == null) {
                item {
                    SplashEmptyState(
                        icon = Icons.Default.Groups,
                        title = "Atletas insuficientes para ${eventType.titlePt}",
                        subtitle = "Precisas de pelo menos 4 atletas distintos com tempos registados nos estilos desta estafeta (${genderRule.labelPt})."
                    )
                }
            } else {
                // Hero Total Projection Card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(SplashTheme.colors.brandDeep, SplashTheme.colors.brandPrimary, SplashTheme.colors.brandAccent)
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "FORMAÇÃO ÓTIMA · ${effectiveLineup.eventType.titlePt.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                letterSpacing = 1.2.sp
                            )
                            TabularTimeText(
                                text = formatMillisToSwimTime(effectiveLineup.totalMillis),
                                fontSize = 36.sp,
                                color = Color.White
                            )
                            Text(
                                text = if (manualOverrides.isEmpty()) "Combinação matematicamente mais rápida · Toca num percurso para trocar nadador."
                                else "Formação ajustada manualmente (${manualOverrides.size} troca${if (manualOverrides.size > 1) "s" else ""})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                            if (manualOverrides.isNotEmpty()) {
                                TextButton(onClick = { manualOverrides = emptyMap() }) {
                                    Text("Repor formação ótima", color = Color.White, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }

                // 4 Leg Cards
                var runningCum = 0L
                val cumulativeByLeg = effectiveLineup.legs.map { leg ->
                    runningCum += leg.timeMillis
                    leg to runningCum
                }
                items(cumulativeByLeg, key = { it.first.legNumber }) { (leg, cumMs) ->
                    SplashCard(
                        onClick = { swapLegNumber = leg.legNumber },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(strokeColor(leg.style).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${leg.legNumber}º", fontWeight = FontWeight.Black, color = strokeColor(leg.style))
                            }
                            SplashAvatar(leg.athlete.name, leg.athlete.photoBase64, size = 44.dp, accentColor = strokeColor(leg.style))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${leg.meters}m ${strokeLabelPt(leg.style)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = strokeColor(leg.style)
                                )
                                Text(leg.athlete.name, style = MaterialTheme.typography.titleMedium, color = SplashTheme.colors.textPrimary)
                                Text("Acumulado: ${formatMillisToSwimTime(cumMs)}", fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TabularTimeText(formatMillisToSwimTime(leg.timeMillis), fontSize = 17.sp, color = SplashTheme.colors.brandPrimary)
                                Icon(Icons.Default.SwapHoriz, contentDescription = "Trocar", tint = SplashTheme.colors.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Manual Swimmer Swap Sheet
    swapLegNumber?.let { legNum ->
        val leg = effectiveLineup?.legs?.firstOrNull { it.legNumber == legNum }
        if (leg != null) {
            val candidates = scopedAthletes.mapNotNull { a ->
                a.personalBestMillis(leg.style, leg.meters)?.let { ms -> a to ms }
            }.sortedBy { it.second }
            ModalBottomSheet(onDismissRequest = { swapLegNumber = null }, containerColor = SplashTheme.colors.surface) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Escolher nadador · ${leg.legNumber}º (${leg.meters}m ${strokeLabelPt(leg.style)})", style = MaterialTheme.typography.titleLarge)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(candidates, key = { it.first.id }) { (a, ms) ->
                            val isSelected = a.id == leg.athlete.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) SplashTheme.colors.brandPrimary.copy(alpha = 0.14f) else SplashTheme.colors.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        manualOverrides = manualOverrides + (legNum to a)
                                        swapLegNumber = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(a.name, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                                    TabularTimeText(formatMillisToSwimTime(ms), fontSize = 15.sp, color = SplashTheme.colors.brandPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
