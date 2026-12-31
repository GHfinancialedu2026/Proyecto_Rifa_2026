package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.security.BiometricAuthHelper
import com.example.security.SecurityConstants
import com.example.ui.components.ClassificationBadge
import com.example.ui.components.RoleChip
import com.example.ui.components.SwipeToConfirmBar
import com.example.ui.components.SystemTitledPanel
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel

@Composable
fun InitialOwnerSetupScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    var bootstrapKey by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("dueno") }
    var fullName by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var twoFactorCode by remember { mutableStateOf("") }
    var facialEnabled by remember { mutableStateOf(true) }
    var showPassword by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_login_hero_1795555643822),
                    contentDescription = "Encabezado de configuración inicial",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x66071626), Color(0xE6071626))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = BurnishedGold.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BurnishedGoldLight)
                    ) {
                        Text(
                            text = "PRIMER ARRANQUE • USO ÚNICO",
                            style = MaterialTheme.typography.labelSmall,
                            color = BurnishedGoldLight,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.setup_wizard_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.setup_wizard_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // Master Bootstrap Key Info Banner (hides the final segment; developer knows the full key)
            val maskedBootstrapPrefix = remember {
                SecurityConstants.MASTER_BOOTSTRAP_KEY.substringBeforeLast("-") + "-"
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.VpnKey, contentDescription = null, tint = BurnishedGold)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Token Maestro de Inicialización (Bootstrap)",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "Clave de despliegue configurada: $maskedBootstrapPrefix",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { bootstrapKey = maskedBootstrapPrefix },
                        modifier = Modifier.testTag("autofill_bootstrap_key_btn")
                    ) {
                        Text("Usar")
                    }
                }
            }

            if (uiState.errorMessage != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = RiskRedContainer,
                    border = BorderStroke(1.dp, RiskRed)
                ) {
                    Text(
                        text = uiState.errorMessage,
                        color = RiskRed,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            ElevatedCard(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = bootstrapKey,
                        onValueChange = { bootstrapKey = it; viewModel.clearMessages() },
                        label = { Text("Clave Maestra Bootstrap *") },
                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_bootstrap_key_input")
                    )
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nombre Completo del Dueño *") },
                        leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_fullname_input")
                    )
                    OutlinedTextField(
                        value = idNumber,
                        onValueChange = { idNumber = it },
                        label = { Text("Número de Cédula / Identificación *") },
                        leadingIcon = { Icon(Icons.Default.CreditCard, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_id_number_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario Maestro *") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_username_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña Maestra (PBKDF2 + Salt, mín. 8) *") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Mostrar contraseña"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_password_input")
                    )
                    OutlinedTextField(
                        value = twoFactorCode,
                        onValueChange = { twoFactorCode = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("PIN / Código 2FA Obligatorio (4-6 dígitos) *") },
                        leadingIcon = { Icon(Icons.Default.Security, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_2fa_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Autenticación Biométrica Facial", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Permite acceso rápido verificado por biometría del dispositivo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = facialEnabled,
                            onCheckedChange = { facialEnabled = it },
                            modifier = Modifier.testTag("setup_biometric_switch")
                        )
                    }

                    HorizontalDivider()

                    Text(
                        text = "Al completar este registro, este asistente quedará deshabilitado y bloqueado permanentemente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    SwipeToConfirmBar(
                        label = "Deslizar para Crear Dueño Maestro",
                        confirmColor = MidnightNavy,
                        onConfirmed = {
                            viewModel.bootstrapOwner(
                                bootstrapKey = bootstrapKey,
                                username = username,
                                fullName = fullName.ifBlank { "Dueño Principal" },
                                idNumber = idNumber,
                                password = password,
                                twoFactorCode = twoFactorCode,
                                enableFacialBiometric = facialEnabled
                            )
                        },
                        testTagPrefix = "setup_owner_swipe"
                    )

                    Button(
                        onClick = {
                            viewModel.bootstrapOwner(
                                bootstrapKey = bootstrapKey,
                                username = username,
                                fullName = fullName.ifBlank { "Dueño Principal" },
                                idNumber = idNumber,
                                password = password,
                                twoFactorCode = twoFactorCode,
                                enableFacialBiometric = facialEnabled
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setup_create_owner_button")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Confirmar y Bloquear Asistente Inicial")
                    }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("123456") }
    var showPassword by remember { mutableStateOf(false) }
    var biometricError by remember { mutableStateOf<String?>(null) }

    val biometricCandidate = remember(uiState.users, username) {
        uiState.users.firstOrNull { it.username.equals(username.trim(), ignoreCase = true) && it.facialBiometricEnabled }
            ?: uiState.users.firstOrNull { it.facialBiometricEnabled }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Dynamic Branded Login Header (customizable from Visual Branding panel!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                if (uiState.systemPrefs.customBackgroundUri.isNotBlank()) {
                    AsyncImage(
                        model = Uri.parse(uiState.systemPrefs.customBackgroundUri),
                        contentDescription = "Fondo personalizado de inicio de sesión",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_login_hero_1795555643822),
                        contentDescription = "Fondo de inicio de sesión",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x44071626), Color(0xE8071626))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MidnightNavy,
                        border = BorderStroke(2.dp, BurnishedGoldLight),
                        modifier = Modifier.size(62.dp)
                    ) {
                        if (uiState.systemPrefs.customLogoUri.isNotBlank()) {
                            AsyncImage(
                                model = Uri.parse(uiState.systemPrefs.customLogoUri),
                                contentDescription = "Logo personalizado",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_app_icon_fg_1795555643954),
                                contentDescription = "Logo Proyecto Rifa",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column {
                        Text(
                            text = uiState.systemPrefs.customBrandName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Cifrado E2EE AES-256 • Multi-Tenant SaaS",
                            style = MaterialTheme.typography.labelMedium,
                            color = BurnishedGoldLight
                        )
                    }
                }
            }

            if (uiState.sessionExpiredNotice) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = RiskAmberContainer,
                    border = BorderStroke(1.dp, RiskAmber)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.TimerOff, contentDescription = null, tint = RiskAmber)
                        Text(
                            text = stringResource(R.string.session_expired_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText
                        )
                    }
                }
            }

            val err = uiState.errorMessage ?: biometricError
            if (err != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = RiskRedContainer,
                    border = BorderStroke(1.dp, RiskRed)
                ) {
                    Text(
                        text = err,
                        color = RiskRed,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            SystemTitledPanel(
                title = stringResource(R.string.login_title),
                icon = Icons.Default.Lock,
                headerColor = MaterialTheme.colorScheme.primary,
                shape = MaterialTheme.shapes.large,
                bodyPadding = PaddingValues(18.dp),
                bodySpacing = 12.dp
            ) {

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it; viewModel.clearMessages(); biometricError = null },
                        label = { Text("Usuario") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        trailingIcon = if (username.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { username = ""; viewModel.clearMessages(); biometricError = null },
                                    modifier = Modifier.testTag("login_clear_username_button")
                                ) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = "Limpiar usuario"
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("login_username_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; viewModel.clearMessages(); biometricError = null },
                        label = { Text("Contraseña") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Mostrar contraseña"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                    )

                    Button(
                        onClick = { viewModel.login(username, password) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("login_submit_button")
                    ) {
                        Icon(Icons.Default.Login, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.login_button))
                    }

                    if (biometricCandidate != null) {
                        OutlinedButton(
                            onClick = {
                                biometricError = null
                                BiometricAuthHelper.promptBiometric(
                                    context = context,
                                    onSuccess = { viewModel.loginBiometric(biometricCandidate.id) },
                                    onError = { biometricError = it }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("login_biometric_button")
                        ) {
                            Icon(Icons.Default.Face, contentDescription = null, tint = ImperialTeal)
                            Spacer(Modifier.width(8.dp))
                            Text("${stringResource(R.string.biometric_login_button)} (${biometricCandidate.username})")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ID Dispositivo: ${uiState.deviceId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Timeout: ${uiState.systemPrefs.inactivityTimeoutMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
            }

            // Directory hint of registered usernames (never showing passwords!) for easy multi-role switching
            if (uiState.users.isNotEmpty()) {
                SystemTitledPanel(
                    title = "Cuentas Registradas",
                    subtitle = "Toque para autocompletar usuario",
                    icon = Icons.Default.People,
                    headerColor = MaterialTheme.colorScheme.primary,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 8.dp
                ) {
                    uiState.users.take(12).forEach { u ->
                        Surface(
                            onClick = { username = u.username },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "@${u.username}${if (u.isOfflineMode) " • Offline" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ClassificationBadge(isExternal = u.isExternalRental)
                                    RoleChip(role = u.roleEnum, isExternal = u.isExternalRental)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
