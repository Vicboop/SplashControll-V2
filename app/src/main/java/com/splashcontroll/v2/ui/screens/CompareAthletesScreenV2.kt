package com.splashcontroll.v2.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
fun CompareAthletesScreenV2(
    athletes: List<AuthRepository.AthleteProfile>,
    onBack: () -> Unit
) {
    var athleteAId by remember(athletes) { mutableStateOf(athletes.getOrNull(0)?.id) }
    var athleteBId by remember(athletes) { mutableStateOf(athletes.getOrNull(1)?.id) }
    var selectedStyle by remember { mutableStateOf<String?>(null) }

    val athleteA = athletes.firstOrNull { it.id == athleteAId }
    val athleteB = athletes.firstOrNull { it.id == athleteBId }

    val allRows = remember(athleteA, athleteB) {
        if (athleteA != null && athleteB != null && athleteA.id != athleteB.id) {
            computeAthleteComparison(athleteA, athleteB)
        } else emptyList()
    }
    val filteredRows = remember(allRows, selectedStyle) {
        if (selectedStyle == null) allRows else allRows.filter { it.style == selectedStyle }
    }
    val winsA = filteredRows.count { (it.deltaMillis ?: 0L) < 0L }
    val winsB = filteredRows.count { (it.deltaMillis ?: 0L) > 0L }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Comparar Atletas", fontWeight = FontWeight.Black) },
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
        if (athletes.size < 2) {
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(20.dp), contentAlignment = Alignment.Center) {
                SplashEmptyState(
                    icon = Icons.AutoMirrored.Filled.CompareArrows,
                    title = "Precisas de pelo menos 2 atletas",
                    subtitle = "Cria mais atletas para comparar melhores marcas lado a lado por estilo e distância."
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SplashCard {
                    Text("ATLETA A", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.brandPrimary)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(athletes, key = { "a_${it.id}" }) { a ->
                            FilterChip(
                                selected = athleteAId == a.id,
                                onClick = { athleteAId = a.id },
                                label = { Text(a.name.substringBefore(" ")) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("ATLETA B", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.aquatic)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(athletes, key = { "b_${it.id}" }) { b ->
                            FilterChip(
                                selected = athleteBId == b.id,
                                onClick = { athleteBId = b.id },
                                label = { Text(b.name.substringBefore(" ")) }
                            )
                        }
                    }
                }
            }

            if (athleteA != null && athleteB != null && athleteA.id != athleteB.id) {
                item {
                    SplashCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                SplashAvatar(athleteA.name, athleteA.photoBase64, size = 46.dp, accentColor = SplashTheme.colors.brandPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(athleteA.name.substringBefore(" "), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TabularTimeText("$winsA melhor", fontSize = 12.sp, color = SplashTheme.colors.brandPrimary)
                            }
                            Text("VS", fontWeight = FontWeight.Black, fontSize = 16.sp, color = SplashTheme.colors.textMuted)
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                SplashAvatar(athleteB.name, athleteB.photoBase64, size = 46.dp, accentColor = SplashTheme.colors.aquatic)
                                Spacer(Modifier.height(4.dp))
                                Text(athleteB.name.substringBefore(" "), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TabularTimeText("$winsB melhor", fontSize = 12.sp, color = SplashTheme.colors.aquatic)
                            }
                        }
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(selected = selectedStyle == null, onClick = { selectedStyle = null }, label = { Text("Todos") })
                        }
                        items(recordStyles) { style ->
                            FilterChip(
                                selected = selectedStyle == style,
                                onClick = { selectedStyle = style },
                                label = { Text(strokeLabelPt(style)) }
                            )
                        }
                    }
                }

                if (filteredRows.isEmpty()) {
                    item {
                        SplashCard {
                            Text("Nenhum registo encontrado para os estilos selecionados.", color = SplashTheme.colors.textSecondary)
                        }
                    }
                } else {
                    items(filteredRows) { row ->
                        SplashCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${row.meters}m ${strokeLabelPt(row.style)}",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    color = strokeColor(row.style)
                                )
                                row.deltaMillis?.let { delta ->
                                    val winnerLabel = when {
                                        delta < 0L -> "${athleteA.name.substringBefore(" ")} ${formatMillisCompactDelta(delta)}"
                                        delta > 0L -> "${athleteB.name.substringBefore(" ")} ${formatMillisCompactDelta(-delta)}"
                                        else -> "Empate"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SplashTheme.colors.success.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(winnerLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SplashTheme.colors.success)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val aFaster = row.deltaMillis != null && row.deltaMillis < 0L
                                val bFaster = row.deltaMillis != null && row.deltaMillis > 0L
                                Column(modifier = Modifier.weight(1f)) {
                                    TabularTimeText(
                                        text = row.timeAMillis?.let(::formatMillisToSwimTime) ?: "—",
                                        fontSize = 17.sp,
                                        color = if (aFaster) SplashTheme.colors.success else SplashTheme.colors.textPrimary
                                    )
                                    row.timeAMillis?.let { ms ->
                                        formatPacePer100m(ms, row.meters)?.let {
                                            Text(it, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    TabularTimeText(
                                        text = row.timeBMillis?.let(::formatMillisToSwimTime) ?: "—",
                                        fontSize = 17.sp,
                                        color = if (bFaster) SplashTheme.colors.success else SplashTheme.colors.textPrimary
                                    )
                                    row.timeBMillis?.let { ms ->
                                        formatPacePer100m(ms, row.meters)?.let {
                                            Text(it, fontSize = 11.sp, color = SplashTheme.colors.textMuted, textAlign = TextAlign.End)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    SplashCard {
                        Text("Escolhe dois atletas diferentes para comparar os tempos.", color = SplashTheme.colors.textSecondary)
                    }
                }
            }
        }
    }
}
