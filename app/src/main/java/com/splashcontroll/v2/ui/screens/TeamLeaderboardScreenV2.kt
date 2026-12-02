package com.splashcontroll.v2.ui.screens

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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
fun TeamLeaderboardScreenV2(
    athletes: List<AuthRepository.AthleteProfile>,
    groups: List<AuthRepository.TrainingGroup>,
    initialPoolMeters: Int,
    onOpenAthleteDetails: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedStyle by remember { mutableStateOf("Freestyle") }
    var selectedMeters by remember { mutableIntStateOf(100) }
    var onlyRace by remember { mutableStateOf(false) }
    var genderFilter by remember { mutableStateOf(RelayGenderRule.OPEN) }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var course by remember { mutableStateOf(if (initialPoolMeters == 50) PoolCourse.LCM_50 else PoolCourse.SCM_25) }

    val availableDistances = remember(selectedStyle) {
        when (selectedStyle) {
            "Medley" -> listOf(100, 200, 400)
            "Open Water" -> listOf(750, 1500, 1900, 3200, 5000)
            "Freestyle" -> listOf(25, 50, 100, 200, 400, 800, 1500)
            else -> listOf(25, 50, 100, 200)
        }
    }

    LaunchedEffect(selectedStyle) {
        if (selectedMeters !in availableDistances) {
            selectedMeters = availableDistances.firstOrNull { it == 100 } ?: availableDistances.first()
        }
    }

    val groupMemberIds = remember(selectedGroupId, groups) {
        selectedGroupId?.let { id -> groups.firstOrNull { it.id == id }?.athleteIds?.toSet() }
    }

    val ranked = remember(athletes, selectedStyle, selectedMeters, onlyRace, genderFilter, groupMemberIds, course) {
        buildTeamLeaderboard(
            athletes = athletes,
            style = selectedStyle,
            meters = selectedMeters,
            onlyRace = onlyRace,
            genderFilter = genderFilter,
            groupAthleteIds = groupMemberIds,
            course = course
        )
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Rankings & Pontos AQUA", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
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
            // Event & Filter Controls
            item {
                SplashCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(recordStyles) { st ->
                                FilterChip(
                                    selected = selectedStyle == st,
                                    onClick = { selectedStyle = st },
                                    label = { Text(strokeLabelPt(st), fontSize = 12.sp) }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(availableDistances) { d ->
                                FilterChip(
                                    selected = selectedMeters == d,
                                    onClick = { selectedMeters = d },
                                    label = { Text("${d}m", fontSize = 12.sp) }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = !onlyRace,
                                    onClick = { onlyRace = false },
                                    label = { Text("Todos") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = onlyRace,
                                    onClick = { onlyRace = true },
                                    label = { Text("Só Provas") }
                                )
                            }
                            items(listOf(RelayGenderRule.OPEN, RelayGenderRule.MALE_ONLY, RelayGenderRule.FEMALE_ONLY)) { gr ->
                                FilterChip(
                                    selected = genderFilter == gr,
                                    onClick = { genderFilter = gr },
                                    label = { Text(gr.labelPt) }
                                )
                            }
                            items(PoolCourse.entries) { pc ->
                                FilterChip(
                                    selected = course == pc,
                                    onClick = { course = pc },
                                    label = { Text("AQUA ${pc.shortPt}") }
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

            if (ranked.isEmpty()) {
                item {
                    SplashEmptyState(
                        icon = Icons.Default.EmojiEvents,
                        title = "Sem tempos em ${selectedMeters}m ${strokeLabelPt(selectedStyle)}",
                        subtitle = "Experimenta escolher outra distância, estilo ou desativar o filtro \"Só Provas\"."
                    )
                }
            } else {
                // Olympic Blue Podium Card for Top 3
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
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "PÓDIO · ${selectedMeters}m ${strokeLabelPt(selectedStyle).uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.88f),
                                letterSpacing = 1.2.sp
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                // 2nd Place (Left)
                                ranked.getOrNull(1)?.let { second ->
                                    PodiumColumn(
                                        entry = second,
                                        medalColor = Color(0xFFE2E8F0),
                                        pedestalHeight = 56,
                                        onClick = { onOpenAthleteDetails(second.athlete.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } ?: Spacer(Modifier.weight(1f))

                                // 1st Place (Center)
                                ranked.getOrNull(0)?.let { first ->
                                    PodiumColumn(
                                        entry = first,
                                        medalColor = Color(0xFFFACC15),
                                        pedestalHeight = 76,
                                        onClick = { onOpenAthleteDetails(first.athlete.id) },
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }

                                // 3rd Place (Right)
                                ranked.getOrNull(2)?.let { third ->
                                    PodiumColumn(
                                        entry = third,
                                        medalColor = Color(0xFFF59E0B),
                                        pedestalHeight = 42,
                                        onClick = { onOpenAthleteDetails(third.athlete.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } ?: Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Full Ranked List
                items(ranked, key = { it.athlete.id }) { row ->
                    val medalTint = when (row.rank) {
                        1 -> Color(0xFFD97706)
                        2 -> Color(0xFF64748B)
                        3 -> Color(0xFFB45309)
                        else -> SplashTheme.colors.textMuted
                    }
                    SplashCard(
                        onClick = { onOpenAthleteDetails(row.athlete.id) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(medalTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("#${row.rank}", fontWeight = FontWeight.Black, fontSize = 12.sp, color = medalTint)
                            }
                            SplashAvatar(row.athlete.name, row.athlete.photoBase64, size = 40.dp, accentColor = strokeColor(selectedStyle))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    row.athlete.name,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = SplashTheme.colors.textPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (row.isRace) "Prova" else "Treino",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (row.isRace) SplashTheme.colors.pbGold else SplashTheme.colors.textMuted
                                    )
                                    row.aquaPoints?.let { pts ->
                                        Surface(shape = RoundedCornerShape(6.dp), color = SplashTheme.colors.brandPrimary.copy(alpha = 0.12f)) {
                                            Text(
                                                "$pts pts AQUA",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black,
                                                color = SplashTheme.colors.brandPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TabularTimeText(formatMillisToSwimTime(row.timeMillis), fontSize = 16.sp, color = SplashTheme.colors.textPrimary)
                                if (row.rank == 1) {
                                    formatPacePer100m(row.timeMillis, selectedMeters)?.let {
                                        Text(it, fontSize = 10.sp, color = SplashTheme.colors.success, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text(
                                        formatMillisCompactDelta(row.deltaFromFirstMillis),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SplashTheme.colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    entry: RankedAthleteEntry,
    medalColor: Color,
    pedestalHeight: Int,
    onClick: () -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SplashAvatar(entry.athlete.name, entry.athlete.photoBase64, size = if (entry.rank == 1) 52.dp else 42.dp, accentColor = medalColor)
        Text(
            entry.athlete.name.substringBefore(" "),
            fontWeight = FontWeight.Black,
            fontSize = 12.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        TabularTimeText(formatMillisToSwimTime(entry.timeMillis), fontSize = 13.sp, color = medalColor)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(Color.White.copy(alpha = if (entry.rank == 1) 0.24f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("#${entry.rank}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color.White)
                entry.aquaPoints?.let {
                    Text("$it pts", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}
