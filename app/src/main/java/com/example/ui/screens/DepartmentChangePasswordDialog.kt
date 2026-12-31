package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.ui.theme.*
import com.example.viewmodel.MainViewModel

/**
 * Self-service password change module for all departments EXCEPT Seller (`UserRole.SELLER`).
 * Strictly prohibits modifying the username: the username field is read-only & disabled
 * with an explicit lock badge, and the backend preserves the username verbatim.
 */
@Composable
fun DepartmentChangePasswordScreen(
    user: UserEntity,
    viewModel: MainViewModel
) {
    if (user.roleEnum == UserRole.SELLER) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "El cambio de contraseña no está habilitado para cuentas de Vendedor.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
            .testTag("department_change_password_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            DepartmentChangePasswordForm(
                user = user,
                viewModel = viewModel,
                isDialogMode = false,
                onDismiss = null
            )
        }
    }
}

@Composable
fun DepartmentChangePasswordDialog(
    user: UserEntity,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    if (user.roleEnum == UserRole.SELLER) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 480.dp)
                .testTag("department_change_password_dialog")
        ) {
            DepartmentChangePasswordForm(
                user = user,
                viewModel = viewModel,
                isDialogMode = true,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun DepartmentChangePasswordForm(
    user: UserEntity,
    viewModel: MainViewModel,
    isDialogMode: Boolean,
    onDismiss: (() -> Unit)?
) {
    var currentPassword by remember(user.id) { mutableStateOf("") }
    var newPassword by remember(user.id) { mutableStateOf("") }
    var confirmPassword by remember(user.id) { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Header
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null)
                    Column {
                        Text(
                            text = "Cambiar Contraseña",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${user.fullName} • ${user.roleEnum.labelEs}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
                if (isDialogMode && onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dept_change_pwd_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar cambio de contraseña",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        // Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isDialogMode) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Strictly locked username field
            OutlinedTextField(
                value = user.username,
                onValueChange = { /* Prohibited: username cannot be changed */ },
                readOnly = true,
                enabled = false,
                singleLine = true,
                label = { Text("Usuario (Bloqueado — No Modificable)") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Usuario bloqueado",
                        tint = RiskAmber
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = "Edición prohibida",
                        tint = RiskRed
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dept_change_pwd_locked_username_field")
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RiskAmber.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Por seguridad y trazabilidad, el nombre de usuario está prohibido de modificar. Solo puede actualizar su contraseña personal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }

            OutlinedTextField(
                value = currentPassword,
                onValueChange = {
                    currentPassword = it
                    localError = null
                    successMessage = null
                },
                singleLine = true,
                label = { Text("Contraseña Actual") },
                visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showCurrent = !showCurrent }) {
                        Icon(
                            imageVector = if (showCurrent) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showCurrent) "Ocultar contraseña actual" else "Mostrar contraseña actual"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dept_change_pwd_current_input")
            )

            OutlinedTextField(
                value = newPassword,
                onValueChange = {
                    newPassword = it
                    localError = null
                    successMessage = null
                },
                singleLine = true,
                label = { Text("Nueva Contraseña (mínimo 6 caracteres)") },
                visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showNew = !showNew }) {
                        Icon(
                            imageVector = if (showNew) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showNew) "Ocultar nueva contraseña" else "Mostrar nueva contraseña"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dept_change_pwd_new_input")
            )

            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    localError = null
                    successMessage = null
                },
                singleLine = true,
                label = { Text("Confirmar Nueva Contraseña") },
                visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showConfirm = !showConfirm }) {
                        Icon(
                            imageVector = if (showConfirm) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showConfirm) "Ocultar confirmación" else "Mostrar confirmación"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dept_change_pwd_confirm_input")
            )

            localError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskRed.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskRed,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            successMessage?.let { ok ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskGreen.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = ok,
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskGreen,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        // Bottom Action Bar
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isDialogMode && onDismiss != null) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
            Button(
                enabled = !isSaving && currentPassword.isNotBlank() && newPassword.length >= 6 && confirmPassword.isNotBlank(),
                onClick = {
                    if (newPassword != confirmPassword) {
                        localError = "La nueva contraseña y su confirmación no coinciden."
                        return@Button
                    }
                    isSaving = true
                    localError = null
                    successMessage = null
                    viewModel.changeOwnAccountPassword(
                        currentPassword = currentPassword,
                        newPassword = newPassword,
                        confirmPassword = confirmPassword,
                        onSuccess = {
                            isSaving = false
                            currentPassword = ""
                            newPassword = ""
                            confirmPassword = ""
                            successMessage = "Contraseña actualizada correctamente. Su usuario @${user.username} permanece intacto."
                            if (isDialogMode) {
                                onDismiss?.invoke()
                            }
                        },
                        onError = { msg ->
                            isSaving = false
                            localError = msg
                        }
                    )
                },
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("dept_change_pwd_save_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isSaving) "Guardando..." else "Actualizar Clave", fontWeight = FontWeight.Bold)
            }
        }
    }
}
