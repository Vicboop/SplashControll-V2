package com.splashcontroll.v2.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.AppConfig
import com.splashcontroll.v2.data.AuthRepository
import com.splashcontroll.v2.data.SplashViewModel
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SplashV2Screen(onFinished: () -> Unit) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.86f) }
    val waveTransition = rememberInfiniteTransition(label = "waves")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase"
    )

    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
        launch { scale.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
        delay(800)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF001D3D), Color(0xFF004E98), Color(0xFF0096C7))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Animated aquatic pool waves
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun drawWave(baseY: Float, amp: Float, phaseShift: Float, color: Color) {
                val p = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, baseY)
                    val steps = 36
                    for (i in 0..steps) {
                        val x = (w * i) / steps
                        val rad = (i.toFloat() / steps) * (2f * PI.toFloat()) + wavePhase + phaseShift
                        val y = baseY + sin(rad) * amp
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(p, color = color)
            }
            drawWave(h * 0.72f, 26f, 0f, Color.White.copy(alpha = 0.08f))
            drawWave(h * 0.78f, 22f, 1.8f, Color(0xFF38BDF8).copy(alpha = 0.16f))
            drawWave(h * 0.85f, 18f, 3.4f, Color.White.copy(alpha = 0.14f))
        }

        Column(
            modifier = Modifier
                .alpha(alpha.value)
                .scale(scale.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Pool, contentDescription = null, tint = Color.White, modifier = Modifier.size(50.dp))
            }
            Text(
                text = "SPLASHCONTROLL",
                fontWeight = FontWeight.Black,
                fontSize = 28.sp,
                letterSpacing = 2.sp,
                color = Color.White
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF38BDF8).copy(alpha = 0.28f)
            ) {
                Text(
                    text = "AQUATIC PRO · V2",
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    letterSpacing = 2.2.sp,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AuthScaffoldV2(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    val logo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("media/logo_splash.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }

    Scaffold(
        containerColor = SplashTheme.colors.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.offset(x = (-12).dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = SplashTheme.colors.textPrimary)
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (logo != null) {
                    Image(
                        bitmap = logo!!,
                        contentDescription = AppConfig.appName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(48.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SplashTheme.colors.brandPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Pool, contentDescription = null, tint = Color.White)
                    }
                }
                Column {
                    Text(
                        text = "SPLASHCONTROLL V2",
                        style = MaterialTheme.typography.labelMedium,
                        color = SplashTheme.colors.brandPrimary,
                        letterSpacing = 1.4.sp
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = SplashTheme.colors.textPrimary
                    )
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = SplashTheme.colors.textSecondary
            )

            SplashCard(contentPadding = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun LoginV2Screen(
    viewModel: SplashViewModel,
    onNavigateToRegister: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToEmailVerification: (String) -> Unit,
    onNavigateToMfaVerify: (String) -> Unit,
    onNavigateToForgotPassword: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    fun submit() {
        if (email.isBlank() || password.isBlank()) {
            errorMessage = "Preenche o email e a palavra-passe."
            return
        }
        scope.launch {
            isLoading = true
            errorMessage = ""
            when (val res = viewModel.login(email.trim(), password)) {
                is AuthRepository.LoginResult.Success -> onNavigateToHome()
                is AuthRepository.LoginResult.NeedsEmailVerification -> onNavigateToEmailVerification(res.email)
                is AuthRepository.LoginResult.NeedsMfa -> onNavigateToMfaVerify(res.email)
                is AuthRepository.LoginResult.Error -> errorMessage = res.message
            }
            isLoading = false
        }
    }

    AuthScaffoldV2(
        title = "Iniciar sessão",
        subtitle = "Entra na tua conta de treinador ou atleta. Todos os teus dados sincronizam automaticamente."
    ) {
        SplashTextField(
            value = email,
            onValueChange = { email = it; errorMessage = "" },
            label = "Email",
            leadingIcon = Icons.Default.Email,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next
        )
        SplashPasswordField(
            value = password,
            onValueChange = { password = it; errorMessage = "" },
            label = "Palavra-passe",
            imeAction = ImeAction.Done,
            onImeAction = ::submit
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = "Esqueceste-te da palavra-passe?",
                style = MaterialTheme.typography.labelLarge,
                color = SplashTheme.colors.brandPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onNavigateToForgotPassword)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        SplashStatusBanner(errorMessage, isError = true)
        SplashPrimaryButton(
            text = "Entrar",
            isLoading = isLoading,
            onClick = ::submit
        )
        HorizontalDivider(color = SplashTheme.colors.border)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ainda não tens conta? ", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
            Text(
                text = "Criar conta",
                style = MaterialTheme.typography.labelLarge,
                color = SplashTheme.colors.brandPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onNavigateToRegister)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun RegisterV2Screen(
    viewModel: SplashViewModel,
    onNavigateToEmailVerification: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    fun submit() {
        when {
            name.isBlank() || email.isBlank() || password.isBlank() -> {
                errorMessage = "Preenche todos os campos."
                return
            }
            password.length < 6 -> {
                errorMessage = "A palavra-passe deve ter pelo menos 6 caracteres."
                return
            }
            password != confirmPassword -> {
                errorMessage = "As palavras-passe não coincidem."
                return
            }
        }
        scope.launch {
            isLoading = true
            errorMessage = ""
            val res = viewModel.register(name.trim(), email.trim(), password)
            if (res.isSuccess) {
                onNavigateToEmailVerification(res.email)
            } else {
                errorMessage = res.error ?: "Não foi possível criar a conta."
            }
            isLoading = false
        }
    }

    AuthScaffoldV2(
        title = "Criar conta",
        subtitle = "Cria a tua conta de treinador para gerir atletas, grupos e cronometragens.",
        onBack = onBack
    ) {
        SplashTextField(value = name, onValueChange = { name = it; errorMessage = "" }, label = "Nome completo", leadingIcon = Icons.Default.Person)
        SplashTextField(value = email, onValueChange = { email = it; errorMessage = "" }, label = "Email", leadingIcon = Icons.Default.Email, keyboardType = KeyboardType.Email)
        SplashPasswordField(value = password, onValueChange = { password = it; errorMessage = "" }, label = "Palavra-passe", imeAction = ImeAction.Next)
        PasswordStrengthIndicator(password)
        SplashPasswordField(value = confirmPassword, onValueChange = { confirmPassword = it; errorMessage = "" }, label = "Confirmar palavra-passe", onImeAction = ::submit)
        SplashStatusBanner(errorMessage, isError = true)
        SplashPrimaryButton(text = "Criar conta", isLoading = isLoading, onClick = ::submit)
    }
}

@Composable
fun EmailVerificationV2Screen(
    email: String,
    viewModel: SplashViewModel,
    onNavigateToLogin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    AuthScaffoldV2(
        title = "Verificar email",
        subtitle = "Enviámos uma ligação de verificação para $email. Abre o teu email, confirma a conta e toca abaixo."
    ) {
        SplashStatusBanner(status, isError = isError)
        SplashPrimaryButton(
            text = "Já verifiquei o meu email",
            isLoading = isLoading,
            onClick = {
                scope.launch {
                    isLoading = true
                    when (val res = viewModel.verifyEmail(email)) {
                        is AuthRepository.AuthResult.Success -> onNavigateToLogin()
                        is AuthRepository.AuthResult.Error -> {
                            isError = true
                            status = res.message
                        }
                    }
                    isLoading = false
                }
            }
        )
        SplashSecondaryButton(
            text = "Reenviar email de verificação",
            onClick = {
                scope.launch {
                    isLoading = true
                    when (val res = viewModel.resendEmailVerification()) {
                        is AuthRepository.AuthResult.Success -> {
                            isError = false
                            status = "Email de verificação reenviado."
                        }
                        is AuthRepository.AuthResult.Error -> {
                            isError = true
                            status = res.message
                        }
                    }
                    isLoading = false
                }
            }
        )
        TextButton(onClick = onNavigateToLogin, modifier = Modifier.fillMaxWidth()) {
            Text("Voltar ao início de sessão", color = SplashTheme.colors.textSecondary)
        }
    }
}

@Composable
fun ForgotPasswordV2Screen(
    viewModel: SplashViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    AuthScaffoldV2(
        title = "Recuperar palavra-passe",
        subtitle = "Indica o teu email para receberes uma ligação de redefinição.",
        onBack = onBack
    ) {
        SplashTextField(
            value = email,
            onValueChange = { email = it; message = "" },
            label = "Email",
            leadingIcon = Icons.Default.Email,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done
        )
        SplashStatusBanner(message, isError = isError)
        SplashPrimaryButton(
            text = "Enviar ligação",
            isLoading = isLoading,
            onClick = {
                if (email.isBlank()) {
                    isError = true
                    message = "Indica o teu endereço de email."
                    return@SplashPrimaryButton
                }
                scope.launch {
                    isLoading = true
                    val res = viewModel.requestPasswordReset(email.trim())
                    if (res.isSuccess) {
                        isError = false
                        message = "Ligação enviada! Verifica a tua caixa de entrada."
                    } else {
                        isError = true
                        message = res.error ?: "Erro ao enviar email."
                    }
                    isLoading = false
                }
            }
        )
    }
}

@Composable
fun MfaVerifyV2Screen(
    email: String,
    viewModel: SplashViewModel,
    onNavigateToHome: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun verify() {
        val clean = code.filter { it.isDigit() }
        if (clean.length != 6) {
            error = "Introduz o código de 6 dígitos da tua app autenticadora."
            return
        }
        scope.launch {
            isLoading = true
            error = ""
            when (val res = viewModel.verifyMfaLogin(clean)) {
                is AuthRepository.AuthResult.Success -> onNavigateToHome()
                is AuthRepository.AuthResult.Error -> error = res.message
            }
            isLoading = false
        }
    }

    AuthScaffoldV2(
        title = "Verificação 2FA",
        subtitle = "Introduz o código de 6 dígitos gerado para $email.",
        onBack = onBack
    ) {
        SplashTextField(
            value = code,
            onValueChange = { code = it.filter(Char::isDigit).take(6); error = "" },
            label = "Código de 6 dígitos",
            leadingIcon = Icons.Default.Security,
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
            onImeAction = ::verify
        )
        SplashStatusBanner(error, isError = true)
        SplashPrimaryButton(text = "Verificar e entrar", isLoading = isLoading, onClick = ::verify)
    }
}

@Composable
fun MfaSetupV2Screen(
    viewModel: SplashViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val isEnabled = uiState.user?.isMfaEnabled == true

    var secret by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(isEnabled) {
        if (!isEnabled) {
            secret = viewModel.initMfaSetup().orEmpty()
        }
    }

    AuthScaffoldV2(
        title = "Autenticação 2FA",
        subtitle = if (isEnabled) "A proteção em dois passos está ativa na tua conta."
        else "Adiciona esta chave secreta à tua app autenticadora (Google Authenticator, Authy, etc.) e confirma com o código de 6 dígitos.",
        onBack = onBack
    ) {
        if (isEnabled) {
            SplashStatusBanner(status.ifBlank { "2FA ativo e a proteger a tua conta." }, isError = isError)
            SplashPrimaryButton(
                text = "Desativar 2FA",
                isLoading = isLoading,
                containerColor = SplashTheme.colors.error,
                onClick = {
                    scope.launch {
                        isLoading = true
                        when (val res = viewModel.disableMfa()) {
                            is AuthRepository.AuthResult.Success -> {
                                isError = false
                                status = "2FA desativado."
                            }
                            is AuthRepository.AuthResult.Error -> {
                                isError = true
                                status = res.message
                            }
                        }
                        isLoading = false
                    }
                }
            )
        } else {
            if (secret.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SplashTheme.colors.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CHAVE SECRETA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                            Text(secret, fontWeight = FontWeight.Black, fontSize = 15.sp, color = SplashTheme.colors.textPrimary)
                        }
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Chave 2FA", secret))
                            isError = false
                            status = "Chave secreta copiada!"
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copiar", tint = SplashTheme.colors.brandPrimary)
                        }
                    }
                }
            }
            SplashTextField(
                value = code,
                onValueChange = { code = it.filter(Char::isDigit).take(6); status = "" },
                label = "Código de 6 dígitos",
                leadingIcon = Icons.Default.Security,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            )
            SplashStatusBanner(status, isError = isError)
            SplashPrimaryButton(
                text = "Ativar 2FA",
                isLoading = isLoading,
                onClick = {
                    scope.launch {
                        isLoading = true
                        when (val res = viewModel.enableMfa(code)) {
                            is AuthRepository.AuthResult.Success -> {
                                isError = false
                                status = "2FA ativado com sucesso!"
                                code = ""
                            }
                            is AuthRepository.AuthResult.Error -> {
                                isError = true
                                status = res.message
                            }
                        }
                        isLoading = false
                    }
                }
            )
        }
    }
}

@Composable
fun ChangePasswordV2Screen(
    viewModel: SplashViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var nextPass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    AuthScaffoldV2(
        title = "Alterar palavra-passe",
        subtitle = "Escolhe uma palavra-passe segura para proteger a tua conta.",
        onBack = onBack
    ) {
        SplashPasswordField(value = current, onValueChange = { current = it; status = "" }, label = "Palavra-passe atual", imeAction = ImeAction.Next)
        SplashPasswordField(value = nextPass, onValueChange = { nextPass = it; status = "" }, label = "Nova palavra-passe", imeAction = ImeAction.Next)
        PasswordStrengthIndicator(nextPass)
        SplashPasswordField(value = confirm, onValueChange = { confirm = it; status = "" }, label = "Confirmar nova palavra-passe")
        SplashStatusBanner(status, isError = isError)
        SplashPrimaryButton(
            text = "Guardar nova palavra-passe",
            icon = Icons.Default.Lock,
            isLoading = isLoading,
            onClick = {
                when {
                    current.isBlank() || nextPass.isBlank() -> {
                        isError = true; status = "Preenche todos os campos."
                        return@SplashPrimaryButton
                    }
                    nextPass.length < 6 -> {
                        isError = true; status = "A nova palavra-passe deve ter pelo menos 6 caracteres."
                        return@SplashPrimaryButton
                    }
                    nextPass != confirm -> {
                        isError = true; status = "As palavras-passe não coincidem."
                        return@SplashPrimaryButton
                    }
                }
                scope.launch {
                    isLoading = true
                    when (val res = viewModel.changePassword(current, nextPass)) {
                        is AuthRepository.AuthResult.Success -> {
                            isError = false
                            status = "Palavra-passe atualizada com sucesso!"
                            current = ""; nextPass = ""; confirm = ""
                        }
                        is AuthRepository.AuthResult.Error -> {
                            isError = true
                            status = res.message
                        }
                    }
                    isLoading = false
                }
            }
        )
    }
}
