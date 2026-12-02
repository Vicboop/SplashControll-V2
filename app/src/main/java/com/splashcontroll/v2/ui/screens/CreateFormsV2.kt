package com.splashcontroll.v2.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAthleteScreenV2(
    viewModel: SplashViewModel,
    onBack: () -> Unit,
    onCreated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    var name by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("Masculino") }
    var assignGroupId by remember { mutableStateOf<String?>(null) }
    var photoBase64 by remember { mutableStateOf("") }

    // Progressive disclosure: account & biometrics
    var showAdvanced by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var tempPassword by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var bpm by remember { mutableStateOf("") }

    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var createdCredentials by remember { mutableStateOf<Pair<String, String>?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                encodeUriToBase64Avatar(context, uri)?.let { photoBase64 = it }
            }
        }
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Novo Atleta", fontWeight = FontWeight.Black) },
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Criação rápida em segundos. Podes preencher biometria e conta de acesso agora ou mais tarde.",
                style = MaterialTheme.typography.bodyMedium,
                color = SplashTheme.colors.textSecondary
            )

            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        SplashAvatar(name.ifBlank { "A" }, photoBase64, size = 60.dp, onClick = { photoPicker.launch("image/*") })
                        OutlinedButton(onClick = { photoPicker.launch("image/*") }) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (photoBase64.isBlank()) "Adicionar foto" else "Alterar foto")
                        }
                    }

                    SplashTextField(
                        value = name,
                        onValueChange = { name = it; errorMessage = "" },
                        label = "Nome do atleta *",
                        leadingIcon = Icons.Default.Person
                    )

                    Text("Género", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Masculino", "Feminino").forEach { g ->
                            FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g) })
                        }
                    }

                    if (uiState.groups.isNotEmpty()) {
                        Text("Adicionar a um grupo (opcional)", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(selected = assignGroupId == null, onClick = { assignGroupId = null }, label = { Text("Nenhum") })
                            }
                            items(uiState.groups, key = { it.id }) { g ->
                                FilterChip(selected = assignGroupId == g.id, onClick = { assignGroupId = g.id }, label = { Text(g.name) })
                            }
                        }
                    }
                }
            }

            // Expandable advanced details
            SplashCard(onClick = { showAdvanced = !showAdvanced }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Detalhes adicionais (opcional)", style = MaterialTheme.typography.titleMedium, color = SplashTheme.colors.textPrimary)
                        Text("Conta de login do atleta, data de nascimento, altura, peso, BPM", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                    }
                    Icon(if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                }
                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SplashTextField(
                            value = email,
                            onValueChange = { email = it; errorMessage = "" },
                            label = "Email do atleta (para acesso à app)",
                            leadingIcon = Icons.Default.Email,
                            keyboardType = KeyboardType.Email
                        )
                        if (email.isNotBlank()) {
                            SplashTextField(
                                value = tempPassword,
                                onValueChange = { tempPassword = it; errorMessage = "" },
                                label = "Palavra-passe temporária (mín. 6 car.)",
                                leadingIcon = Icons.Default.Lock
                            )
                            TextButton(onClick = {
                                tempPassword = "Swim${(1000..9999).random()}!"
                            }) { Text("Gerar palavra-passe segura") }
                        }
                        HorizontalDivider(color = SplashTheme.colors.border)
                        SplashDateField(value = birthDate, onValueChange = { birthDate = it }, label = "Data de nascimento")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SplashTextField(value = height, onValueChange = { height = it.filter(Char::isDigit).take(3) }, label = "Altura (cm)", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                            SplashTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' }.take(5) }, label = "Peso (kg)", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        }
                        SplashTextField(value = bpm, onValueChange = { bpm = it.filter(Char::isDigit).take(3) }, label = "BPM máximo", keyboardType = KeyboardType.Number)
                    }
                }
            }

            SplashStatusBanner(errorMessage, isError = true)

            SplashPrimaryButton(
                text = "Criar atleta",
                icon = Icons.Default.PersonAdd,
                isLoading = isSaving,
                onClick = {
                    if (name.isBlank()) {
                        errorMessage = "Indica o nome do atleta."
                        return@SplashPrimaryButton
                    }
                    if (email.isNotBlank() && tempPassword.length < 6) {
                        errorMessage = "Se indicares email, define uma palavra-passe temporária com pelo menos 6 caracteres."
                        return@SplashPrimaryButton
                    }
                    scope.launch {
                        isSaving = true
                        errorMessage = ""
                        val res = viewModel.createAthlete(
                            name = name.trim(),
                            email = email.trim(),
                            temporaryPassword = tempPassword,
                            birthDate = birthDate.trim(),
                            height = height.trim(),
                            weight = weight.trim(),
                            bpm = bpm.trim(),
                            gender = gender,
                            photoBase64 = photoBase64,
                            assignToGroupId = assignGroupId
                        )
                        isSaving = false
                        if (res.isSuccess) {
                            if (email.isNotBlank() && tempPassword.isNotBlank()) {
                                createdCredentials = email.trim() to tempPassword
                            } else {
                                onCreated()
                            }
                        } else {
                            errorMessage = res.error ?: "Não foi possível criar o atleta."
                        }
                    }
                }
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    // Persistent Credentials Dialog so temporary password is never lost!
    createdCredentials?.let { (em, pw) ->
        AlertDialog(
            onDismissRequest = { createdCredentials = null; onCreated() },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Atleta criado com sucesso!", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Guarda ou envia estas credenciais ao atleta:")
                    Surface(shape = RoundedCornerShape(12.dp), color = SplashTheme.colors.surfaceVariant) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text("Email: $em", fontWeight = FontWeight.Bold)
                            Text("Palavra-passe: $pw", fontWeight = FontWeight.Bold, color = SplashTheme.colors.brandPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Credenciais SplashControll", "Email: $em\nPalavra-passe: $pw"))
                        createdCredentials = null
                        onCreated()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                ) { Text("Copiar e concluir") }
            },
            dismissButton = {
                TextButton(onClick = { createdCredentials = null; onCreated() }) { Text("Concluir") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOrEditGroupScreenV2(
    groupIdToEdit: String?,
    viewModel: SplashViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val existing = remember(uiState.groups, groupIdToEdit) {
        groupIdToEdit?.let { id -> uiState.groups.firstOrNull { it.id == id } }
    }

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var selectedAthletes by remember(existing) { mutableStateOf(existing?.athleteIds?.toSet().orEmpty()) }
    var schedule by remember(existing) { mutableStateOf(existing?.schedule.orEmpty()) }
    var subGroups by remember(existing) { mutableStateOf(existing?.subGroups.orEmpty()) }

    // Multi-day quick schedule adder
    val weekDays = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
    var pickedDays by remember { mutableStateOf(setOf<String>()) }
    var pickedTime by remember { mutableStateOf("18:30") }

    // Sub-group quick adder
    var subName by remember { mutableStateOf("") }
    var subLevel by remember { mutableStateOf("Intermédio") }

    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing != null) "Editar Grupo" else "Novo Grupo", fontWeight = FontWeight.Black) },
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SplashTextField(
                        value = name,
                        onValueChange = { name = it; errorMessage = "" },
                        label = "Nome do grupo * (ex: Cadetes A)",
                        leadingIcon = Icons.Default.Diversity3
                    )
                }
            }

            // Multi-day Schedule Card
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Horários de treino (opcional)", style = MaterialTheme.typography.titleMedium)
                    Text("Seleciona um ou vários dias e a hora para adicionar em simultâneo.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(weekDays) { day ->
                            val sel = day in pickedDays
                            FilterChip(
                                selected = sel,
                                onClick = { pickedDays = if (sel) pickedDays - day else pickedDays + day },
                                label = { Text(day.take(3)) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SplashClockField(
                            value = pickedTime,
                            onValueChange = { pickedTime = it },
                            label = "Hora (HH:MM)",
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = pickedDays.isNotEmpty() && pickedTime.isNotBlank(),
                            onClick = {
                                val additions = pickedDays.map { AuthRepository.ScheduleSlot(it, pickedTime.trim()) }
                                schedule = (schedule + additions).distinct()
                                pickedDays = emptySet()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.aquatic)
                        ) { Text("Adicionar") }
                    }
                    if (schedule.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(schedule) { slot ->
                                InputChip(
                                    selected = true,
                                    onClick = { schedule = schedule - slot },
                                    label = { Text("${slot.day.take(3)} ${slot.time}") },
                                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remover", modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            // Athletes Selection
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Atletas do grupo (${selectedAthletes.size})", style = MaterialTheme.typography.titleMedium)
                    if (uiState.athletes.isEmpty()) {
                        Text("Podes criar o grupo vazio e adicionar atletas mais tarde.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textMuted)
                    } else {
                        uiState.athletes.forEach { athlete ->
                            val checked = athlete.id in selectedAthletes
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedAthletes = if (checked) selectedAthletes - athlete.id else selectedAthletes + athlete.id
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SplashAvatar(athlete.name, athlete.photoBase64, size = 34.dp)
                                    Column {
                                        Text(athlete.name, fontWeight = FontWeight.SemiBold)
                                        if (athlete.mainStyle.isNotBlank()) {
                                            Text(strokeLabelPt(athlete.mainStyle), fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                        }
                                    }
                                }
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedAthletes = if (it) selectedAthletes + athlete.id else selectedAthletes - athlete.id
                                })
                            }
                        }
                    }
                }
            }

            // Sub-groups
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sub-grupos / Pistas (opcional)", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SplashTextField(value = subName, onValueChange = { subName = it }, label = "Nome (ex: Pista 1)", modifier = Modifier.weight(1f))
                        Button(
                            enabled = subName.isNotBlank(),
                            onClick = {
                                subGroups = subGroups + AuthRepository.TrainingSubGroup(
                                    id = UUID.randomUUID().toString(),
                                    name = subName.trim(),
                                    skillLevel = subLevel,
                                    athleteIds = emptyList()
                                )
                                subName = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.aquatic)
                        ) { Text("Criar") }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Iniciação", "Intermédio", "Avançado", "Competição")) { lvl ->
                            FilterChip(selected = subLevel == lvl, onClick = { subLevel = lvl }, label = { Text(lvl, fontSize = 11.sp) })
                        }
                    }
                    subGroups.forEach { sg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("• ${sg.name} (${sg.skillLevel})", fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = { subGroups = subGroups.filterNot { it.id == sg.id } }) {
                                Icon(Icons.Default.Close, contentDescription = "Remover", tint = SplashTheme.colors.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            SplashStatusBanner(errorMessage, isError = true)

            SplashPrimaryButton(
                text = if (existing != null) "Guardar alterações" else "Criar grupo",
                isLoading = isSaving,
                onClick = {
                    if (name.isBlank()) {
                        errorMessage = "Indica o nome do grupo."
                        return@SplashPrimaryButton
                    }
                    scope.launch {
                        isSaving = true
                        errorMessage = ""
                        val res = if (existing != null) {
                            viewModel.updateTrainingGroup(
                                groupId = existing.id,
                                name = name.trim(),
                                schedule = schedule,
                                athleteIds = selectedAthletes.toList(),
                                subGroups = subGroups
                            )
                        } else {
                            viewModel.createTrainingGroup(
                                AuthRepository.TrainingGroup(
                                    name = name.trim(),
                                    coachId = viewModel.currentUser?.id.orEmpty(),
                                    schedule = schedule,
                                    athleteIds = selectedAthletes.toList(),
                                    subGroups = subGroups
                                )
                            )
                        }
                        isSaving = false
                        when (res) {
                            is AuthRepository.AuthResult.Success -> onSaved()
                            is AuthRepository.AuthResult.Error -> errorMessage = res.message
                        }
                    }
                }
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
