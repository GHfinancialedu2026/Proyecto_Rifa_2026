package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.UserEntity
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.notificationBodyTintColor
import com.example.ui.components.notificationHeaderColor
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.RiskRed

/**
 * Self-service password change dialog exclusively for authenticated Seller and Rotator accounts.
 * Strictly preserves the existing username so only the legitimate account holder can authenticate
 * and sell from authorized terminals.
 */
@Composable
fun SellerChangePasswordDialog(
    user: UserEntity,
    onDismiss: () -> Unit,
    onSubmit: (
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onError: (String) -> Unit
    ) -> Unit
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val canSubmit = !isSubmitting &&
        currentPassword.isNotBlank() &&
        newPassword.length >= 6 &&
        confirmPassword.isNotBlank()

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        modifier = Modifier.testTag("seller_change_password_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = ImperialTeal,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Cambiar Mi Contraseña",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Proteja sus credenciales para ventas exclusivas del titular",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ImperialTeal.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = ImperialTeal,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Usuario (se mantiene igual): @${user.username}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                            Text(
                                text = "${user.fullName} • ${user.roleEnum.labelEs}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "Al cambiar su contraseña, nadie más podrá iniciar sesión con sus credenciales anteriores ni registrar ventas desde otras terminales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (errorMessage != null) {
                    SystemTitledPanel(
                        title = "Verificación de Seguridad",
                        headerColor = notificationHeaderColor(SystemNotificationKind.ALERT),
                        bodyContainerColor = notificationBodyTintColor(SystemNotificationKind.ALERT),
                        icon = Icons.Default.Lock
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed,
                            modifier = Modifier.testTag("seller_change_pw_error_text")
                        )
                    }
                }

                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        errorMessage = null
                    },
                    label = { Text("Contraseña Actual *") },
                    singleLine = true,
                    visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showCurrent = !showCurrent },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("seller_change_pw_toggle_current")
                        ) {
                            Icon(
                                imageVector = if (showCurrent) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showCurrent) "Ocultar contraseña actual" else "Mostrar contraseña actual"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_change_pw_current_input")
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        errorMessage = null
                    },
                    label = { Text("Nueva Contraseña (mín. 6 caracteres) *") },
                    supportingText = {
                        Text("Debe ser diferente a su contraseña actual")
                    },
                    singleLine = true,
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showNew = !showNew },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("seller_change_pw_toggle_new")
                        ) {
                            Icon(
                                imageVector = if (showNew) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showNew) "Ocultar nueva contraseña" else "Mostrar nueva contraseña"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_change_pw_new_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMessage = null
                    },
                    label = { Text("Confirmar Nueva Contraseña *") },
                    isError = confirmPassword.isNotBlank() && confirmPassword != newPassword,
                    supportingText = {
                        if (confirmPassword.isNotBlank() && confirmPassword != newPassword) {
                            Text("Las contraseñas no coinciden", color = RiskRed)
                        } else {
                            Text("Repita la nueva contraseña para confirmar")
                        }
                    },
                    singleLine = true,
                    visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showConfirm = !showConfirm },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("seller_change_pw_toggle_confirm")
                        ) {
                            Icon(
                                imageVector = if (showConfirm) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showConfirm) "Ocultar confirmación" else "Mostrar confirmación"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_change_pw_confirm_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = {
                    when {
                        currentPassword.isBlank() -> {
                            errorMessage = "Ingrese su contraseña actual."
                        }
                        newPassword.length < 6 -> {
                            errorMessage = "La nueva contraseña debe tener al menos 6 caracteres."
                        }
                        newPassword != confirmPassword -> {
                            errorMessage = "La confirmación no coincide con la nueva contraseña."
                        }
                        newPassword == currentPassword -> {
                            errorMessage = "La nueva contraseña debe ser diferente a la contraseña actual."
                        }
                        else -> {
                            isSubmitting = true
                            errorMessage = null
                            onSubmit(currentPassword, newPassword, confirmPassword) { err ->
                                isSubmitting = false
                                errorMessage = err
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("seller_change_pw_confirm_btn")
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Actualizar Contraseña")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss,
                modifier = Modifier.testTag("seller_change_pw_cancel_btn")
            ) {
                Text("Cancelar")
            }
        }
    )
}
