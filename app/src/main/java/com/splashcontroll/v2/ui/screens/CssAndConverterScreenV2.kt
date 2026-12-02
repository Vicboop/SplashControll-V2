package com.splashcontroll.v2.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.SplashCard
import com.splashcontroll.v2.ui.components.SplashTextField
import com.splashcontroll.v2.ui.components.TabularTimeText
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CssAndConverterScreenV2(
    athletes: List<AuthRepository.AthleteProfile>,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Zonas CSS & Conversor", fontWeight = FontWeight.Black) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = SplashTheme.colors.background,
                contentColor = SplashTheme.colors.brandPrimary
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Zonas CSS (400/200)", fontWeight = FontWeight.Bold) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Conversor 25m ↔ 50m", fontWeight = FontWeight.Bold) })
            }

            if (selectedTab == 0) {
                CssZonesTabContent(athletes)
            } else {
                CourseConverterTabContent(athletes)
            }
        }
    }
}

@Composable
private fun CssZonesTabContent(athletes: List<AuthRepository.AthleteProfile>) {
    var t400Input by remember { mutableStateOf("5:20.00") }
    var t200Input by remember { mutableStateOf("2:30.00") }
    var pickedAthleteId by remember { mutableStateOf<String?>(null) }

    val result = remember(t400Input, t200Input) {
        val m400 = parseSwimTimeMillis(t400Input) ?: return@remember null
        val m200 = parseSwimTimeMillis(t200Input) ?: return@remember null
        CssCalculator.calculate(m400, m200)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (athletes.isNotEmpty()) {
            item {
                Text("PREENCHER COM ATLETA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(athletes, key = { it.id }) { a ->
                        val pb400 = a.personalBestMillis("Freestyle", 400)
                        val pb200 = a.personalBestMillis("Freestyle", 200)
                        FilterChip(
                            selected = pickedAthleteId == a.id,
                            onClick = {
                                pickedAthleteId = a.id
                                pb400?.let { t400Input = formatMillisToSwimTime(it) }
                                pb200?.let { t200Input = formatMillisToSwimTime(it) }
                            },
                            label = {
                                Text(
                                    a.name.substringBefore(" ") + if (pb400 != null && pb200 != null) " ✓" else "",
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
            }
        }

        item {
            SplashCard {
                Text("Tempos de teste (Livres)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SplashTextField(
                        value = t400Input,
                        onValueChange = { t400Input = it },
                        label = "400m (ex: 5:20.00)",
                        modifier = Modifier.weight(1f)
                    )
                    SplashTextField(
                        value = t200Input,
                        onValueChange = { t200Input = it },
                        label = "200m (ex: 2:30.00)",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (result == null) {
            item {
                SplashCard {
                    Text(
                        "Introduz tempos válidos para 400m e 200m (o 400m deve ser maior que o 200m em pelo menos 40 segundos).",
                        color = SplashTheme.colors.textSecondary
                    )
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(listOf(SplashTheme.colors.brandDeep, SplashTheme.colors.brandPrimary))
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("CRITICAL SWIM SPEED (CSS)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                            TabularTimeText(
                                "${formatMillisToSwimTime(result.cssPacePer100mMillis)} /100m",
                                fontSize = 26.sp,
                                color = Color.White
                            )
                            Text(
                                String.format(Locale.US, "Velocidade limiar: %.2f m/s", result.speedMetersPerSec),
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            items(result.zones, key = { it.code }) { z ->
                val zoneColor = when (z.code) {
                    "A1" -> Color(0xFF0EA5E9)
                    "A2" -> Color(0xFF0F9D58)
                    "AT" -> Color(0xFF0066CC)
                    "VO2" -> Color(0xFFD97706)
                    else -> Color(0xFFD92D20)
                }
                SplashCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(shape = RoundedCornerShape(10.dp), color = zoneColor.copy(alpha = 0.16f)) {
                                Text(
                                    z.code,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    color = zoneColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Column {
                                Text(z.namePt, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                                Text(z.descriptionPt, fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            TabularTimeText("${formatMillisToSwimTime(z.pacePer100mMillis)}", fontSize = 16.sp, color = zoneColor)
                            Text(
                                "50m: ${formatMillisToSwimTime(z.pacePer50mMillis)} · 25m: ${formatMillisToSwimTime(z.pacePer25mMillis)}",
                                fontSize = 10.sp,
                                color = SplashTheme.colors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseConverterTabContent(athletes: List<AuthRepository.AthleteProfile>) {
    var fromCourse by remember { mutableStateOf(PoolCourse.SCM_25) }
    var style by remember { mutableStateOf("Freestyle") }
    var meters by remember { mutableIntStateOf(100) }
    var sex by remember { mutableStateOf(SwimmerSex.MALE) }
    var timeInput by remember { mutableStateOf("1:00.00") }

    val inputMs = remember(timeInput) { parseSwimTimeMillis(timeInput) }
    val convertedMs = remember(inputMs, style, meters, fromCourse, sex) {
        inputMs?.let { CourseConverter.convert(it, style, meters, fromCourse, sex) }
    }
    val toCourse = if (fromCourse == PoolCourse.SCM_25) PoolCourse.LCM_50 else PoolCourse.SCM_25
    val ptsFrom = remember(inputMs, style, meters, fromCourse, sex) {
        inputMs?.let { AquaPointsCalculator.computePoints(style, meters, it, fromCourse, sex) }
    }
    val ptsTo = remember(convertedMs, style, meters, toCourse, sex) {
        convertedMs?.let { AquaPointsCalculator.computePoints(style, meters, it, toCourse, sex) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = fromCourse == PoolCourse.SCM_25,
                            onClick = { fromCourse = PoolCourse.SCM_25 },
                            label = { Text("25m → 50m") }
                        )
                        FilterChip(
                            selected = fromCourse == PoolCourse.LCM_50,
                            onClick = { fromCourse = PoolCourse.LCM_50 },
                            label = { Text("50m → 25m") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwimmerSex.entries.forEach { s ->
                            FilterChip(selected = sex == s, onClick = { sex = s }, label = { Text(s.labelPt) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Freestyle", "Backstroke", "Breaststroke", "Butterfly", "Medley")) { st ->
                            FilterChip(selected = style == st, onClick = { style = st }, label = { Text(strokeLabelPt(st)) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(50, 100, 200, 400, 800, 1500)) { d ->
                            FilterChip(selected = meters == d, onClick = { meters = d }, label = { Text("${d}m") })
                        }
                    }
                    SplashTextField(
                        value = timeInput,
                        onValueChange = { timeInput = it },
                        label = "Tempo em ${fromCourse.labelPt}"
                    )
                    if (athletes.isNotEmpty()) {
                        Text("USAR PB DE ATLETA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(athletes, key = { it.id }) { a ->
                                val pb = a.personalBestMillis(style, meters)
                                if (pb != null) {
                                    AssistChip(
                                        onClick = {
                                            timeInput = formatMillisToSwimTime(pb)
                                            sex = AquaPointsCalculator.inferSex(a.gender)
                                        },
                                        label = { Text("${a.name.substringBefore(" ")} (${formatMillisToSwimTime(pb)})", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (convertedMs != null && inputMs != null) {
            item {
                val delta = convertedMs - inputMs
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(listOf(SplashTheme.colors.brandDeep, SplashTheme.colors.brandPrimary, SplashTheme.colors.brandAccent))
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "EQUIVALENTE EM ${toCourse.labelPt.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        TabularTimeText(formatMillisToSwimTime(convertedMs), fontSize = 36.sp, color = Color.White)
                        Text(
                            "Ajuste de viragens (${strokeLabelPt(style)} ${meters}m): ${formatMillisCompactDelta(delta)}",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        if (ptsFrom != null && ptsTo != null) {
                            Text(
                                "Pontos AQUA: $ptsFrom pts (${fromCourse.shortPt}) → $ptsTo pts (${toCourse.shortPt})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFACC15)
                            )
                        }
                    }
                }
            }
        }
    }
}
