package com.splashcontroll.v2.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.AppConfig
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.update.AppReleaseInfo
import com.splashcontroll.v2.update.AppUpdateManager
import com.splashcontroll.v2.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileV2Screen(
    viewModel: SplashViewModel,
    onBack: () -> Unit,
    onNavigateToChangePassword: () -> Unit,
    onNavigateToMfaSetup: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val prefs by AppPreferencesStore.prefs.collectAsState()
    val user = uiState.user

    var photoBase64 by remember(user?.photoBase64) { mutableStateOf(user?.photoBase64.orEmpty()) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var photoStatus by remember { mutableStateOf("") }
    var photoError by remember { mutableStateOf(false) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf("") }
    var updateError by remember { mutableStateOf(false) }
    var pendingRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }

    var secretTapCount by remember { mutableIntStateOf(0) }
    var showHtmlImporter by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = encodeUriToBase64Avatar(context, uri)
                if (encoded != null) {
                    photoBase64 = encoded
                    photoStatus = ""
                    photoError = false
                }
            }
        }
    }

    pendingRelease?.let { release ->
        AppUpdateV2Dialog(release = release, onDismiss = { pendingRelease = null })
    }

    if (showHtmlImporter) {
        HtmlEvolutionImportDialogV2(viewModel = viewModel, onDismiss = { showHtmlImporter = false })
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Perfil & Preferências", fontWeight = FontWeight.Black) },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Avatar & Account Header
            SplashCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        SplashAvatar(
                            name = user?.name.orEmpty(),
                            photoBase64 = photoBase64,
                            size = 88.dp,
                            onClick = { photoPicker.launch("image/*") }
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(SplashTheme.colors.brandPrimary)
                                .clickable { photoPicker.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Alterar foto", tint = SplashTheme.colors.onBrand, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(user?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                    Text(user?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)

                    if (photoBase64 != user?.photoBase64.orEmpty()) {
                        SplashPrimaryButton(
                            text = "Guardar nova foto",
                            isLoading = isSavingPhoto,
                            onClick = {
                                scope.launch {
                                    isSavingPhoto = true
                                    when (val res = viewModel.updateCoachPhoto(photoBase64)) {
                                        is AuthRepository.AuthResult.Success -> {
                                            photoError = false
                                            photoStatus = "Foto atualizada!"
                                        }
                                        is AuthRepository.AuthResult.Error -> {
                                            photoError = true
                                            photoStatus = res.message
                                        }
                                    }
                                    isSavingPhoto = false
                                }
                            }
                        )
                    }
                    SplashStatusBanner(photoStatus, isError = photoError)
                }
            }

            // Theme Mode Selector
            SplashSectionHeader("Aparência & Modo Piscina")
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = prefs.themeMode == mode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) SplashTheme.colors.brandPrimary.copy(alpha = 0.12f) else SplashTheme.colors.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { AppPreferencesStore.update { it.copy(themeMode = mode) } }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mode.labelPt, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                                    Text(mode.subtitlePt, style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                                }
                                RadioButton(selected = selected, onClick = { AppPreferencesStore.update { it.copy(themeMode = mode) } })
                            }
                        }
                    }
                }
            }

            // Poolside Timer Preferences
            SplashSectionHeader("Preferências de Piscina")
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Comprimento da piscina", fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                            Text("Usado nos parciais automáticos e calculadora.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(25, 50).forEach { pool ->
                                FilterChip(
                                    selected = prefs.defaultPoolMeters == pool,
                                    onClick = { AppPreferencesStore.update { it.copy(defaultPoolMeters = pool) } },
                                    label = { Text("${pool}m") }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = SplashTheme.colors.border)
                    PrefToggleRow(
                        title = "Vibração tátil (Haptics)",
                        subtitle = "Confirmação física ao iniciar, marcar parcial e parar.",
                        checked = prefs.hapticsEnabled,
                        onCheckedChange = { v -> AppPreferencesStore.update { it.copy(hapticsEnabled = v) } }
                    )
                    HorizontalDivider(color = SplashTheme.colors.border)
                    PrefToggleRow(
                        title = "Sinais sonoros de piscina",
                        subtitle = "Bipes na contagem em onda, parciais e fim de descanso.",
                        checked = prefs.soundEnabled,
                        onCheckedChange = { v -> AppPreferencesStore.update { it.copy(soundEnabled = v) } }
                    )
                    HorizontalDivider(color = SplashTheme.colors.border)
                    PrefToggleRow(
                        title = "Tocar no cronómetro para Parcial",
                        subtitle = "Enquanto corre, tocar nos números regista um parcial.",
                        checked = prefs.tapCardForLap,
                        onCheckedChange = { v -> AppPreferencesStore.update { it.copy(tapCardForLap = v) } }
                    )
                    HorizontalDivider(color = SplashTheme.colors.border)
                    PrefToggleRow(
                        title = "Manter ecrã ligado no cronómetro",
                        subtitle = "Evita que o telemóvel bloqueie durante séries longas.",
                        checked = prefs.keepScreenOnTimer,
                        onCheckedChange = { v -> AppPreferencesStore.update { it.copy(keepScreenOnTimer = v) } }
                    )
                }
            }

            // App & Updates
            SplashSectionHeader("Aplicação & Atualizações")
            SplashCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                secretTapCount++
                                if (secretTapCount >= 5) {
                                    secretTapCount = 0
                                    showHtmlImporter = true
                                }
                            },
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Versão instalada", color = SplashTheme.colors.textSecondary)
                        Text("v${AppConfig.versionName} (${AppConfig.versionCode})", fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                    }
                    SplashPrimaryButton(
                        text = "Procurar atualizações",
                        icon = Icons.Default.SystemUpdate,
                        isLoading = isCheckingUpdate,
                        onClick = {
                            scope.launch {
                                isCheckingUpdate = true
                                updateStatus = ""
                                updateError = false
                                when (val res = AppUpdateManager.checkForUpdate()) {
                                    is UpdateCheckResult.UpdateAvailable -> pendingRelease = res.release
                                    UpdateCheckResult.UpToDate -> {
                                        updateStatus = "Já tens a versão mais recente (v${AppConfig.versionName})."
                                    }
                                    UpdateCheckResult.NotConfigured -> {
                                        updateError = true
                                        updateStatus = "Configura GITHUB_UPDATE_REPO no ficheiro .env para ativar atualizações automáticas."
                                    }
                                    is UpdateCheckResult.Error -> {
                                        updateError = true
                                        updateStatus = res.message
                                    }
                                }
                                isCheckingUpdate = false
                            }
                        }
                    )
                    SplashStatusBanner(updateStatus, isError = updateError)
                }
            }

            // Security
            SplashSectionHeader("Segurança")
            SplashSecondaryButton(text = "Alterar palavra-passe", icon = Icons.Default.Lock, onClick = onNavigateToChangePassword)
            SplashSecondaryButton(
                text = if (user?.isMfaEnabled == true) "Gerir 2FA (Ativo)" else "Ativar 2FA",
                icon = Icons.Default.Security,
                onClick = onNavigateToMfaSetup
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrefToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamShareV2Screen(
    viewModel: SplashViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    var shareState by remember { mutableStateOf(TeamShareRepository.State()) }
    var isLoading by remember { mutableStateOf(true) }
    var isWorking by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("Tempos da Equipa") }
    var password by remember { mutableStateOf("") }
    var shareModeGroup by remember { mutableStateOf(true) }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var selectedAthleteId by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf("") }
    var statusIsError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isLoading = true
        runCatching { TeamShareRepository.state() }.fold(
            onSuccess = { st ->
                shareState = st
                if (st.title.isNotBlank()) title = st.title
                if (st.groupId != null) {
                    shareModeGroup = true
                    selectedGroupId = st.groupId
                } else if (st.athleteId != null) {
                    shareModeGroup = false
                    selectedAthleteId = st.athleteId
                } else {
                    selectedGroupId = uiState.groups.firstOrNull()?.id
                    selectedAthleteId = uiState.athletes.firstOrNull()?.id
                }
            },
            onFailure = { err ->
                statusIsError = true
                statusMessage = err.localizedMessage ?: "Não foi possível carregar o estado da partilha."
            }
        )
        isLoading = false
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Link da Equipa", fontWeight = FontWeight.Black) },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isLoading) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SplashTheme.colors.brandPrimary)
                }
            } else {
                if (shareState.enabled && shareState.url.isNotBlank()) {
                    SplashCard(borderColor = SplashTheme.colors.success) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Public, contentDescription = null, tint = SplashTheme.colors.success)
                                Text("Partilha ativa", fontWeight = FontWeight.Black, color = SplashTheme.colors.success)
                            }
                            Text(shareState.url, style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Link SplashControll", shareState.url))
                                        statusIsError = false
                                        statusMessage = "Link copiado!"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Copiar link") }
                                Button(
                                    onClick = {
                                        val body = buildString {
                                            append("Consulta os tempos da equipa (${shareState.title}):\n${shareState.url}")
                                            if (password.length >= 10) append("\nPalavra-passe: $password")
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, body)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Partilhar link"))
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Partilhar") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    enabled = !isWorking,
                                    onClick = {
                                        scope.launch {
                                            isWorking = true
                                            runCatching { TeamShareRepository.sync() }.fold(
                                                onSuccess = {
                                                    shareState = it
                                                    statusIsError = false
                                                    statusMessage = "Tempos sincronizados com o portal!"
                                                },
                                                onFailure = {
                                                    statusIsError = true
                                                    statusMessage = it.localizedMessage ?: "Erro ao sincronizar."
                                                }
                                            )
                                            isWorking = false
                                        }
                                    }
                                ) { Text("Sincronizar agora") }
                                TextButton(
                                    enabled = !isWorking,
                                    onClick = {
                                        scope.launch {
                                            isWorking = true
                                            runCatching { TeamShareRepository.disable() }.fold(
                                                onSuccess = {
                                                    shareState = it
                                                    statusIsError = false
                                                    statusMessage = "Link desativado."
                                                },
                                                onFailure = {
                                                    statusIsError = true
                                                    statusMessage = it.localizedMessage ?: "Erro ao desativar."
                                                }
                                            )
                                            isWorking = false
                                        }
                                    }
                                ) { Text("Desativar link", color = SplashTheme.colors.error) }
                            }
                        }
                    }
                }

                SplashCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Configurar partilha protegida", style = MaterialTheme.typography.titleMedium, color = SplashTheme.colors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = shareModeGroup, onClick = { shareModeGroup = true }, label = { Text("Grupo") })
                            FilterChip(selected = !shareModeGroup, onClick = { shareModeGroup = false }, label = { Text("Atleta individual") })
                        }

                        if (shareModeGroup) {
                            if (uiState.groups.isEmpty()) {
                                Text("Cria primeiro um grupo para partilhar por grupo.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textMuted)
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(uiState.groups) { g ->
                                        FilterChip(
                                            selected = selectedGroupId == g.id,
                                            onClick = { selectedGroupId = g.id },
                                            label = { Text(g.name) }
                                        )
                                    }
                                }
                            }
                        } else {
                            if (uiState.athletes.isEmpty()) {
                                Text("Ainda não tens atletas.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textMuted)
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(uiState.athletes) { a ->
                                        FilterChip(
                                            selected = selectedAthleteId == a.id,
                                            onClick = { selectedAthleteId = a.id },
                                            label = { Text(a.name) }
                                        )
                                    }
                                }
                            }
                        }

                        SplashTextField(value = title, onValueChange = { title = it }, label = "Título da página")
                        SplashPasswordField(value = password, onValueChange = { password = it }, label = "Palavra-passe de acesso (mín. 10 caracteres)")
                        SplashStatusBanner(statusMessage, isError = statusIsError)

                        SplashPrimaryButton(
                            text = if (shareState.enabled) "Atualizar link e sincronizar" else "Criar link protegido",
                            isLoading = isWorking,
                            onClick = {
                                scope.launch {
                                    isWorking = true
                                    statusMessage = ""
                                    runCatching {
                                        TeamShareRepository.configure(
                                            title = title.ifBlank { "Tempos partilhados" },
                                            password = password,
                                            athleteId = if (shareModeGroup) null else selectedAthleteId,
                                            groupId = if (shareModeGroup) selectedGroupId else null
                                        )
                                    }.fold(
                                        onSuccess = {
                                            shareState = it
                                            statusIsError = false
                                            statusMessage = "Link criado e tempos publicados!"
                                        },
                                        onFailure = {
                                            statusIsError = true
                                            statusMessage = it.localizedMessage ?: "Não foi possível configurar o link."
                                        }
                                    )
                                    isWorking = false
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HtmlEvolutionImportDialogV2(
    viewModel: SplashViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rawHtml by remember { mutableStateOf("") }
    var cards by remember { mutableStateOf<List<ImportedAthleteCard>>(emptyList()) }
    var createMissing by remember { mutableStateOf(true) }
    var asRaceTimes by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                isWorking = true
                runCatching {
                    withContext(Dispatchers.IO) {
                        val content = checkNotNull(context.contentResolver.openInputStream(uri))
                            .bufferedReader(Charsets.UTF_8).use { it.readText() }
                        content to parseHtmlEvolutionSheet(content)
                    }
                }.fold(
                    onSuccess = { (html, parsed) ->
                        rawHtml = html
                        cards = parsed
                        isError = parsed.isEmpty()
                        status = if (parsed.isEmpty()) "Nenhum atleta detetado." else "${parsed.size} atletas e ${parsed.sumOf { it.times.size }} tempos detetados."
                    },
                    onFailure = {
                        isError = true
                        status = "Erro ao ler ficheiro HTML."
                    }
                )
                isWorking = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = SplashTheme.colors.surface,
        title = { Text("Importar ficha HTML", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SplashSecondaryButton(text = "Escolher ficheiro HTML", icon = Icons.Default.UploadFile, onClick = { picker.launch("text/*") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = createMissing, onCheckedChange = { createMissing = it })
                    Text("Criar atletas em falta", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = asRaceTimes, onCheckedChange = { asRaceTimes = it })
                    Text("Importar como tempos de prova", style = MaterialTheme.typography.bodyMedium)
                }
                SplashStatusBanner(status, isError = isError)
            }
        },
        confirmButton = {
            Button(
                enabled = cards.isNotEmpty() && !isWorking,
                onClick = {
                    scope.launch {
                        isWorking = true
                        viewModel.importHtmlTimes(rawHtml, asRaceTimes = asRaceTimes, createMissingAthletes = createMissing).fold(
                            onSuccess = { summary ->
                                isError = false
                                status = "Importados ${summary.importedTimes} tempos (${summary.matchedAthletes} associados, ${summary.createdAthletes} criados)."
                            },
                            onFailure = {
                                isError = true
                                status = it.localizedMessage ?: "Erro ao importar."
                            }
                        )
                        isWorking = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
            ) { Text("Importar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}
