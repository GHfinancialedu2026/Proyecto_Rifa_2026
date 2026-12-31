package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.HrManagementEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskRed
import java.util.TimeZone

/**
 * Reusable system-wide Material 3 Calendar Date Picker field.
 * Always opens a visual Material 3 Calendar [DatePickerDialog] (UTC-safe) instead of requiring
 * manual YYYY-MM-DD keyboard typing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemCalendarDateButton(
    label: String,
    dateKey: String,
    onDateSelected: (String) -> Unit,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
    placeholderText: String = "Seleccionar",
    dialogTitle: String = "Seleccionar $label",
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    clearable: Boolean = false,
    testTag: String = ""
) {
    val utcTz = remember { TimeZone.getTimeZone("UTC") }
    var showPicker by remember { mutableStateOf(false) }

    val formattedDate = remember(dateKey, timeZone) {
        if (dateKey.isBlank()) {
            placeholderText
        } else {
            HrManagementEngine.formatDisplayDateKey(dateKey.trim(), timeZone)
        }
    }

    val borderColor = when {
        !enabled -> MaterialTheme.colorScheme.outlineVariant
        isError -> RiskRed
        dateKey.isNotBlank() -> MaterialTheme.colorScheme.primary.copy(alpha = 0.70f)
        else -> MaterialTheme.colorScheme.outline
    }
    val containerColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        isError -> RiskRed.copy(alpha = 0.06f)
        else -> MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Surface(
            onClick = { if (enabled) showPicker = true },
            enabled = enabled,
            shape = RoundedCornerShape(9.dp),
            color = containerColor,
            border = BorderStroke(if (isError) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 9.dp, end = if (clearable && dateKey.isNotBlank() && enabled) 0.dp else 9.dp, top = 5.dp, bottom = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                            isError -> RiskRed
                            else -> MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = if (dateKey.isNotBlank()) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (dateKey.isNotBlank() && enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (clearable && dateKey.isNotBlank() && enabled) {
                    IconButton(
                        onClick = { onDateSelected("") }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpiar $label",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (enabled) Icons.Default.CalendarMonth else Icons.Default.Lock,
                        contentDescription = if (enabled) "Abrir calendario $label" else "$label bloqueado",
                        tint = when {
                            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                            isError -> RiskRed
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    if (showPicker) {
        val initialUtcMillis = remember(dateKey) {
            HrManagementEngine.parseDateKeyToStartMillis(dateKey.trim(), utcTz)
                ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            onDateSelected(HrManagementEngine.dayKeyOf(utcMs, utcTz))
                        }
                        showPicker = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Aceptar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancelar") }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = dialogTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    )
                }
            )
        }
    }
}

/**
 * Reusable system-wide Date Range Calendar Picker Row ("Desde" and "Hasta").
 * Guarantees both fields open a Material 3 Calendar [DatePickerDialog] and automatically keeps
 * `startDateKey <= endDateKey` when both dates are set.
 */
@Composable
fun SystemDateRangeCalendarRow(
    startDateKey: String,
    endDateKey: String,
    onStartDateSelected: (String) -> Unit,
    onEndDateSelected: (String) -> Unit,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
    startLabel: String = "Desde",
    endLabel: String = "Hasta",
    clearable: Boolean = false,
    startTestTag: String = "date_range_start_picker_btn",
    endTestTag: String = "date_range_end_picker_btn"
) {
    val parsedStart = if (startDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToStartMillis(startDateKey.trim(), timeZone)
    val parsedEnd = if (endDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToEndMillis(endDateKey.trim(), timeZone)
    val invalidOrder = parsedStart != null && parsedEnd != null && parsedStart > parsedEnd
    val hasStartError = (startDateKey.isNotBlank() && parsedStart == null) || invalidOrder
    val hasEndError = (endDateKey.isNotBlank() && parsedEnd == null) || invalidOrder

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SystemCalendarDateButton(
            label = startLabel,
            dateKey = startDateKey,
            onDateSelected = { pickedKey ->
                onStartDateSelected(pickedKey)
                if (pickedKey.isNotBlank() && endDateKey.isNotBlank() && pickedKey > endDateKey) {
                    onEndDateSelected(pickedKey)
                }
            },
            timeZone = timeZone,
            placeholderText = "Todas",
            dialogTitle = "Seleccionar Fecha Desde",
            isError = hasStartError,
            clearable = clearable,
            testTag = startTestTag,
            modifier = Modifier.weight(1f)
        )
        SystemCalendarDateButton(
            label = endLabel,
            dateKey = endDateKey,
            onDateSelected = { pickedKey ->
                onEndDateSelected(pickedKey)
                if (pickedKey.isNotBlank() && startDateKey.isNotBlank() && pickedKey < startDateKey) {
                    onStartDateSelected(pickedKey)
                }
            },
            timeZone = timeZone,
            placeholderText = "Todas",
            dialogTitle = "Seleccionar Fecha Hasta",
            isError = hasEndError,
            clearable = clearable,
            testTag = endTestTag,
            modifier = Modifier.weight(1f)
        )
    }
}
