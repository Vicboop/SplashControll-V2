package com.splashcontroll.v2.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.AppConfig
import com.splashcontroll.v2.data.AuthRepository
import com.splashcontroll.v2.data.athleteRecordsText
import com.splashcontroll.v2.data.teamRecordsBackupText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.splashcontroll.v2.ui.components.SplashStatusBanner
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.update.AppReleaseInfo
import com.splashcontroll.v2.update.AppUpdateManager
import com.splashcontroll.v2.update.InstallEventBus
import com.splashcontroll.v2.update.InstallSessionEvent
import com.splashcontroll.v2.update.UpdateCheckResult
import com.splashcontroll.v2.update.formatApkSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun AppUpdateAutoCheckerV2(suppressPopup: Boolean = false) {
    val context = LocalContext.current
    var availableRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }

    LaunchedEffect(Unit) {
        AppUpdateManager.cleanupCachedUpdates(context)
        if (AppConfig.githubUpdateRepo.isBlank()) return@LaunchedEffect
        val result = AppUpdateManager.checkForUpdate()
        if (result is UpdateCheckResult.UpdateAvailable) {
            availableRelease = result.release
        }
    }

    if (!suppressPopup) {
        availableRelease?.let { release ->
            AppUpdateV2Dialog(release = release, onDismiss = { availableRelease = null })
        }
    }
}

@Composable
fun AppUpdateV2Dialog(
    release: AppReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var isInstalling by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        InstallEventBus.events.collect { event ->
            when (event) {
                is InstallSessionEvent.PendingUserAction -> {
                    isInstalling = false
                    val intent = event.confirmIntent
                    if (context !is Activity) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }.fold(
                        onSuccess = { onDismiss() },
                        onFailure = {
                            val apk = downloadedApk
                            if (apk != null && apk.exists()) {
                                AppUpdateManager.launchApkInstall(context, apk).fold(
                                    onSuccess = { onDismiss() },
                                    onFailure = { err -> errorMessage = err.localizedMessage ?: "Não foi possível abrir o instalador." }
                                )
                            } else {
                                errorMessage = "Não foi possível abrir a confirmação de instalação."
                            }
                        }
                    )
                }
                InstallSessionEvent.Success -> {
                    isInstalling = false
                    onDismiss()
                }
                InstallSessionEvent.Aborted -> {
                    isInstalling = false
                    errorMessage = "Instalação cancelada."
                }
                is InstallSessionEvent.Failure -> {
                    isInstalling = false
                    errorMessage = event.message
                }
            }
        }
    }

    fun triggerInstall(apkFile: File) {
        if (!AppUpdateManager.canInstallPackages(context)) {
            needsInstallPermission = true
            return
        }
        needsInstallPermission = false
        errorMessage = ""
        isInstalling = true
        scope.launch {
            AppUpdateManager.installApkWithPackageInstaller(context, apkFile).onFailure {
                // Graceful fallback to classic installer intent if PackageInstaller session fails
                isInstalling = false
                AppUpdateManager.launchApkInstall(context, apkFile).fold(
                    onSuccess = { onDismiss() },
                    onFailure = { err -> errorMessage = err.localizedMessage ?: "Não foi possível abrir o instalador." }
                )
            }
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val apk = downloadedApk
        if (apk != null && apk.exists()) {
            if (AppUpdateManager.canInstallPackages(context)) {
                triggerInstall(apk)
            } else {
                errorMessage = "Ativa a permissão \"Permitir desta fonte\" para instalar a atualização."
            }
        }
    }

    fun startDownload() {
        errorMessage = ""
        needsInstallPermission = false
        isDownloading = true
        progress = 0f
        downloadJob = scope.launch {
            try {
                val result = AppUpdateManager.downloadApk(context, release) { p -> progress = p }
                isDownloading = false
                result.fold(
                    onSuccess = { apkFile ->
                        downloadedApk = apkFile
                        triggerInstall(apkFile)
                    },
                    onFailure = { err ->
                        if (err !is CancellationException) {
                            errorMessage = err.localizedMessage ?: "Erro ao transferir a atualização."
                        }
                    }
                )
            } catch (_: CancellationException) {
                isDownloading = false
            }
        }
    }

    val sizeLabel = remember(release.apkSizeBytes) { formatApkSize(release.apkSizeBytes) }

    AlertDialog(
        onDismissRequest = { if (!isDownloading && !isInstalling) onDismiss() },
        containerColor = SplashTheme.colors.surface,
        title = {
            Text(
                "Nova atualização disponível",
                fontWeight = FontWeight.Black,
                color = SplashTheme.colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = buildString {
                        append("Versão ${release.versionName} (atual: ${AppConfig.versionName})")
                        if (sizeLabel.isNotEmpty()) append(" · $sizeLabel")
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SplashTheme.colors.brandPrimary
                )

                if (!isDownloading && !isInstalling && !needsInstallPermission) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = release.releaseNotes.ifBlank {
                                "Está pronta uma nova versão do ${AppConfig.appName}. A atualização será transferida e instalada automaticamente."
                            },
                            fontSize = 13.sp,
                            color = SplashTheme.colors.textSecondary
                        )
                    }
                }

                if (isDownloading) {
                    val p = progress
                    Text(
                        text = if (p != null) "A transferir… ${(p * 100).toInt()}%" else "A transferir…",
                        fontWeight = FontWeight.SemiBold,
                        color = SplashTheme.colors.textPrimary
                    )
                    if (p != null) {
                        LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier.fillMaxWidth(),
                            color = SplashTheme.colors.brandPrimary
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = SplashTheme.colors.brandPrimary
                        )
                    }
                }

                if (isInstalling) {
                    Text(
                        text = "A preparar instalação…",
                        fontWeight = FontWeight.SemiBold,
                        color = SplashTheme.colors.textPrimary
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = SplashTheme.colors.brandPrimary
                    )
                }

                if (needsInstallPermission) {
                    Text(
                        "Ativa \"Permitir desta fonte\" para o ${AppConfig.appName} nas definições e volta atrás. Depois disso a atualização arranca automaticamente.",
                        fontSize = 13.sp,
                        color = SplashTheme.colors.textSecondary
                    )
                }

                SplashStatusBanner(errorMessage, isError = true)
            }
        },
        confirmButton = {
            when {
                isDownloading || isInstalling -> {}
                needsInstallPermission -> {
                    Button(
                        onClick = { installPermissionLauncher.launch(AppUpdateManager.createInstallPermissionIntent(context)) },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                    ) { Text("Permitir") }
                }
                else -> {
                    Button(
                        onClick = {
                            val existing = downloadedApk
                            if (existing != null && existing.exists()) triggerInstall(existing) else startDownload()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                    ) { Text(if (errorMessage.isNotBlank()) "Tentar novamente" else "Atualizar agora") }
                }
            }
        },
        dismissButton = {
            if (!isInstalling) {
                TextButton(onClick = {
                    if (isDownloading) {
                        downloadJob?.cancel()
                        isDownloading = false
                    } else onDismiss()
                }) {
                    Text(if (isDownloading) "Cancelar" else "Agora não", color = SplashTheme.colors.textSecondary)
                }
            }
        }
    )
}

@Composable
fun RecordsExportV2Dialog(
    athletes: List<AuthRepository.AthleteProfile>,
    athleteId: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val selected = remember(athletes, athleteId) {
        if (athleteId != null) athletes.filter { it.id == athleteId } else athletes
    }
    val text = remember(selected, athleteId) {
        val exportedAt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        if (athleteId != null && selected.isNotEmpty()) {
            athleteRecordsText(selected.first(), exportedAt)
        } else {
            teamRecordsBackupText(selected, exportedAt)
        }
    }
    var feedback by remember { mutableStateOf("") }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            }.fold(
                onSuccess = { feedback = "Ficheiro guardado com sucesso!" },
                onFailure = { feedback = "Não foi possível guardar o ficheiro." }
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SplashTheme.colors.surface,
        title = {
            Text(
                if (athleteId != null) "Exportar recordes" else "Backup de recordes da equipa",
                fontWeight = FontWeight.Black,
                color = SplashTheme.colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = SplashTheme.colors.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        color = SplashTheme.colors.textPrimary,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
                if (feedback.isNotBlank()) {
                    SplashStatusBanner(feedback, isError = feedback.contains("Não"))
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Recordes SplashControll", text))
                    feedback = "Copiado para a área de transferência!"
                }) { Text("Copiar") }
                TextButton(onClick = {
                    val fileName = if (athleteId != null) "recordes_${selected.firstOrNull()?.name.orEmpty().replace(" ", "_")}.txt" else "splashcontroll_recordes.txt"
                    saveLauncher.launch(fileName)
                }) { Text("Guardar .txt") }
                Button(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(send, "Partilhar recordes"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                ) { Text("Partilhar") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fechar", color = SplashTheme.colors.textSecondary) }
        }
    )
}
