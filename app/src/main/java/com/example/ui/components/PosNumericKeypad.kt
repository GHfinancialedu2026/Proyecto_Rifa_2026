package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ActionCreateGreen
import com.example.ui.theme.CountdownVibrantOrange
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RestrictedPurple
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskRed
import com.example.ui.theme.VoiceSkyBlue

enum class PosKeypadField {
    NUMBER,
    AMOUNT
}

/**
 * Pure reducer for on-screen POS numeric keypad input so number/range and Cordobas amount
 * formatting remains deterministic and unit-testable.
 */
object PosKeypadInputReducer {
    fun appendToNumber(
        current: String,
        token: String,
        rangeModeEnabled: Boolean = true
    ): String {
        if (!rangeModeEnabled) {
            if (token.isEmpty() || !token.all { it.isDigit() }) return current
            val digitsOnly = current.filter { it.isDigit() }
            if (digitsOnly.length >= 2) return digitsOnly.take(2)
            return (digitsOnly + token).take(2)
        }
        if (current.length >= 24) return current
        return when (token) {
            "-", "," -> {
                if (current.isEmpty() || current.last() == '-' || current.last() == ',') current
                else current + token
            }
            "00" -> current + "00"
            else -> if (token.all { it.isDigit() }) current + token else current
        }
    }

    fun sanitizeNumberForMode(current: String, rangeModeEnabled: Boolean): String {
        return if (rangeModeEnabled) current else current.filter { it.isDigit() }.take(2)
    }

    fun shouldAutoSelectAmountAfterNumberEntry(
        previous: String,
        updated: String,
        rangeModeEnabled: Boolean
    ): Boolean {
        return !rangeModeEnabled &&
            updated != previous &&
            updated.length == 2 &&
            updated.all { it.isDigit() }
    }

    fun appendToAmount(current: String, token: String): String {
        if (current.length >= 10) return current
        return when (token) {
            "." -> {
                if (current.contains('.')) current
                else if (current.isEmpty()) "0."
                else "$current."
            }
            "00" -> if (current.isEmpty() || current == "0") "0" else current + "00"
            else -> {
                if (!token.all { it.isDigit() }) return current
                if (current == "0") token else current + token
            }
        }
    }

    fun backspace(current: String): String =
        if (current.isNotEmpty()) current.dropLast(1) else ""
}

/**
 * Integrated tactile POS numeric keypad tailored for high-speed ticket sales in Cordobas (C$).
 * Places quick preset amounts at the top of the keypad and embeds the Voice and Add actions
 * directly into the keypad grid (without comma or '+' keys).
 */
@Composable
fun PosNumericKeypad(
    numberInput: String,
    amountInput: String,
    currencySymbol: String,
    activeField: PosKeypadField,
    enabled: Boolean,
    rangeModeEnabled: Boolean = false,
    presetAmounts: List<String> = listOf("5", "10", "20", "50", "100"),
    onSelectField: (PosKeypadField) -> Unit,
    onNumberChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onPresetAmountSelected: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    fun handleToken(token: String) {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (activeField == PosKeypadField.NUMBER) {
            val nextNumber = PosKeypadInputReducer.appendToNumber(
                current = numberInput,
                token = token,
                rangeModeEnabled = rangeModeEnabled
            )
            onNumberChange(nextNumber)
            if (
                PosKeypadInputReducer.shouldAutoSelectAmountAfterNumberEntry(
                    previous = numberInput,
                    updated = nextNumber,
                    rangeModeEnabled = rangeModeEnabled
                )
            ) {
                onSelectField(PosKeypadField.AMOUNT)
            }
        } else {
            onAmountChange(PosKeypadInputReducer.appendToAmount(amountInput, token))
        }
    }

    fun handleBackspace() {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (activeField == PosKeypadField.NUMBER) {
            onNumberChange(PosKeypadInputReducer.backspace(numberInput))
        } else {
            onAmountChange(PosKeypadInputReducer.backspace(amountInput))
        }
    }

    fun handleClear() {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (activeField == PosKeypadField.NUMBER) {
            onNumberChange("")
        } else {
            onAmountChange("")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pos_numeric_keypad"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Active Target Display Strip (Número / Rango & Monto C$ fields above quick-sale preset buttons)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KeypadTargetBox(
                label = if (rangeModeEnabled) "Rango 00-99" else "Número (2 díg.)",
                value = numberInput.ifBlank { if (rangeModeEnabled) "00-99" else "00" },
                isPlaceholder = numberInput.isBlank(),
                isActive = activeField == PosKeypadField.NUMBER,
                accentColor = ImperialTeal,
                onClick = { onSelectField(PosKeypadField.NUMBER) },
                modifier = Modifier
                    .weight(1.3f)
                    .testTag("pos_keypad_target_number")
            )
            KeypadTargetBox(
                label = "Monto ($currencySymbol)",
                value = if (amountInput.isBlank()) "$currencySymbol 0" else "$currencySymbol $amountInput",
                isPlaceholder = amountInput.isBlank(),
                isActive = activeField == PosKeypadField.AMOUNT,
                accentColor = RiskGreen,
                onClick = { onSelectField(PosKeypadField.AMOUNT) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pos_keypad_target_amount")
            )
        }

        // 2. Quick Preset Amounts Strip (5 distinct colors, positioned between the fields and the keypad)
        val presetButtonColors = listOf(
            InfoBlue,               // C$5  -> Azul
            RiskGreen,              // C$10 -> Verde
            CountdownVibrantOrange, // C$20 -> Naranja
            RestrictedPurple,       // C$50 -> Morado
            RiskRed                 // C$100 -> Rojo
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pos_keypad_preset_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presetAmounts.forEachIndexed { idx, amt ->
                val isSelected = amountInput == amt
                val btnAccent = presetButtonColors[idx % presetButtonColors.size]
                Surface(
                    onClick = {
                        if (!enabled) return@Surface
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPresetAmountSelected(amt)
                    },
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    color = if (enabled) {
                        if (isSelected) btnAccent else btnAccent.copy(alpha = 0.84f)
                    } else {
                        btnAccent.copy(alpha = 0.35f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 2.2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else btnAccent
                    ),
                    shadowElevation = if (isSelected) 4.dp else 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pos_preset_amt_$amt")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                        Text(
                            text = "$currencySymbol$amt",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Row 1: 1 | 2 | 3 | Backspace
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadDigitKey("1", enabled, { handleToken("1") }, Modifier.weight(1f).testTag("pos_key_1"))
            KeypadDigitKey("2", enabled, { handleToken("2") }, Modifier.weight(1f).testTag("pos_key_2"))
            KeypadDigitKey("3", enabled, { handleToken("3") }, Modifier.weight(1f).testTag("pos_key_3"))
            KeypadActionKey(
                enabled = enabled,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = { handleBackspace() },
                modifier = Modifier.weight(1f).testTag("pos_key_backspace")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Borrar último dígito",
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Row 2: 4 | 5 | 6 | Clear
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadDigitKey("4", enabled, { handleToken("4") }, Modifier.weight(1f).testTag("pos_key_4"))
            KeypadDigitKey("5", enabled, { handleToken("5") }, Modifier.weight(1f).testTag("pos_key_5"))
            KeypadDigitKey("6", enabled, { handleToken("6") }, Modifier.weight(1f).testTag("pos_key_6"))
            KeypadActionKey(
                enabled = enabled,
                containerColor = RiskRed.copy(alpha = 0.14f),
                contentColor = RiskRed,
                onClick = { handleClear() },
                modifier = Modifier.weight(1f).testTag("pos_key_clear")
            ) {
                Text(
                    text = "C",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // Row 3: 7 | 8 | 9 | Range "-" (for Number) or Decimal "." (for Amount)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadDigitKey("7", enabled, { handleToken("7") }, Modifier.weight(1f).testTag("pos_key_7"))
            KeypadDigitKey("8", enabled, { handleToken("8") }, Modifier.weight(1f).testTag("pos_key_8"))
            KeypadDigitKey("9", enabled, { handleToken("9") }, Modifier.weight(1f).testTag("pos_key_9"))
            val specialSymbol = if (activeField == PosKeypadField.NUMBER) "-" else "."
            val specialSubtitle = if (activeField == PosKeypadField.NUMBER) "Rango" else "Dec."
            val specialKeyEnabled = enabled && (activeField == PosKeypadField.AMOUNT || rangeModeEnabled)
            KeypadActionKey(
                enabled = specialKeyEnabled,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { handleToken(specialSymbol) },
                modifier = Modifier.weight(1f).testTag("pos_key_special")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = specialSymbol,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 20.sp
                        )
                    )
                    Text(
                        text = specialSubtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)
                    )
                }
            }
        }

        // Row 4: 0 | 00 | Relocated Voz | Relocated Agregar (replaces removed comma & '+' keys)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadDigitKey("0", enabled, { handleToken("0") }, Modifier.weight(0.85f).testTag("pos_key_0"))
            KeypadDigitKey("00", enabled, { handleToken("00") }, Modifier.weight(0.85f).testTag("pos_key_00"))
            KeypadActionKey(
                enabled = enabled,
                containerColor = VoiceSkyBlue,
                contentColor = Color.White,
                onClick = {
                    if (!enabled) return@KeypadActionKey
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onVoiceClick()
                },
                modifier = Modifier.weight(1.0f).testTag("pos_voice_entry_btn")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Ingreso por voz Bluetooth/Micrófono",
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Voz",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }
            }
            KeypadActionKey(
                enabled = enabled,
                containerColor = ActionCreateGreen,
                contentColor = Color.White,
                onClick = {
                    if (!enabled) return@KeypadActionKey
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAddClick()
                },
                modifier = Modifier.weight(1.45f).testTag("pos_add_to_cart_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Agregar al boleto",
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Agregar",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadTargetBox(
    label: String,
    value: String,
    isPlaceholder: Boolean,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = if (isActive) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(accentColor)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f) else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun KeypadDigitKey(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
        }
    }
}

@Composable
private fun KeypadActionKey(
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.35f),
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
        modifier = modifier.height(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}
