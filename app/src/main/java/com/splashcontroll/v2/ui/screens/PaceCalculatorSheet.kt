package com.splashcontroll.v2.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.calculateTargetSplits
import com.splashcontroll.v2.data.computePacePer100mMillis
import com.splashcontroll.v2.data.formatMillisToSwimTime
import com.splashcontroll.v2.data.parseSwimTimeMillis
import com.splashcontroll.v2.ui.components.SplashCard
import com.splashcontroll.v2.ui.components.SplashTextField
import com.splashcontroll.v2.ui.components.TabularTimeText
import com.splashcontroll.v2.ui.theme.SplashTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaceCalculatorSheet(
    initialPoolMeters: Int = 25,
    onDismiss: () -> Unit
) {
    val distances = listOf(50, 100, 200, 400, 800, 1500)
    var selectedDistance by remember { mutableIntStateOf(200) }
    var poolMeters by remember { mutableIntStateOf(if (initialPoolMeters == 50) 50 else 25) }
    var targetTimeInput by remember { mutableStateOf("2:10.00") }

    val targetMillis = remember(targetTimeInput) { parseSwimTimeMillis(targetTimeInput) }
    val pace100 = remember(targetMillis, selectedDistance) {
        targetMillis?.let { computePacePer100mMillis(it, selectedDistance) }
    }
    val splits = remember(targetMillis, selectedDistance, poolMeters) {
        if (targetMillis != null && targetMillis > 0L) calculateTargetSplits(targetMillis, selectedDistance, poolMeters)
        else emptyList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SplashTheme.colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null, tint = SplashTheme.colors.aquatic)
                Column {
                    Text("Calculadora de Ritmo & Parciais", style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                    Text("Planeia tempos parciais por piscina e zonas de treino.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(25, 50).forEach { pool ->
                    FilterChip(
                        selected = poolMeters == pool,
                        onClick = { poolMeters = pool },
                        label = { Text("Piscina ${pool}m") }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(distances) { dist ->
                    FilterChip(
                        selected = selectedDistance == dist,
                        onClick = { selectedDistance = dist },
                        label = { Text("${dist}m") }
                    )
                }
            }

            SplashTextField(
                value = targetTimeInput,
                onValueChange = { targetTimeInput = it },
                label = "Tempo objetivo (ex: 1:02.50 ou 28.40)",
                keyboardType = KeyboardType.Text
            )

            if (pace100 != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PaceMetricBox("Ritmo /100m", formatMillisToSwimTime(pace100), SplashTheme.colors.brandPrimary, Modifier.weight(1f))
                    PaceMetricBox("Por 50m", formatMillisToSwimTime(pace100 / 2), SplashTheme.colors.aquatic, Modifier.weight(1f))
                    PaceMetricBox("Por 25m", formatMillisToSwimTime(pace100 / 4), SplashTheme.colors.success, Modifier.weight(1f))
                }

                SplashCard(containerColor = SplashTheme.colors.surfaceVariant) {
                    Text(
                        "PARCIAIS IDEAIS (RITMO UNIFORME)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SplashTheme.colors.textMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    splits.take(16).forEachIndexed { idx, split ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${split.cumulativeMeters}m",
                                fontWeight = FontWeight.Bold,
                                color = SplashTheme.colors.textPrimary,
                                fontSize = 13.sp
                            )
                            TabularTimeText(
                                text = "+${formatMillisToSwimTime(split.lapMillis)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SplashTheme.colors.textSecondary
                            )
                            TabularTimeText(
                                text = formatMillisToSwimTime(split.cumulativeMillis),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = SplashTheme.colors.brandPrimary
                            )
                        }
                        if (idx < minOf(splits.size, 16) - 1) {
                            HorizontalDivider(color = SplashTheme.colors.border.copy(alpha = 0.5f))
                        }
                    }
                    if (splits.size > 16) {
                        Text(
                            "+ ${splits.size - 16} parciais seguintes ao mesmo ritmo.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SplashTheme.colors.textMuted,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            } else {
                Text(
                    "Formato esperado: MM:SS.cc (ex: 2:15.40) ou SS.cc (ex: 29.85).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SplashTheme.colors.textMuted
                )
            }
        }
    }
}

@Composable
private fun PaceMetricBox(label: String, value: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.1f))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = accent)
        Spacer(Modifier.height(2.dp))
        TabularTimeText(value, fontSize = 15.sp, color = SplashTheme.colors.textPrimary)
    }
}
