package com.example.ui.screens

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.data.local.BoothEntity
import com.example.data.local.DrawEntity
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.TimeZone

internal data class VerifiedShiftMatrixLaunch(
    val draw: DrawEntity,
    val booth: BoothEntity?,
    val dayStartMillis: Long,
    val verifiedServerMillis: Long,
    val timeZone: TimeZone
)

/**
 * Global authenticated monitor for sellers & rotators (`UserRole.SELLER`, `UserRole.ROTATOR`).
 *
 * Mounted at the root of `Prueba2RootApp` so that whenever a permitted draw finishes
 * (strictly verified against internet server time, never the local device clock),
 * `ShiftFinishedSalesMatrixDialog` automatically pops up on top of ANY screen, sub-tab,
 * or open dialog — not just the POS "Vender" tab — so the seller can immediately capture
 * and share the matrix screenshot via WhatsApp.
 */
@Composable
fun GlobalSellerShiftFinishedMatrixHost(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val user = uiState.currentUser ?: return
    if (!user.roleEnum.isStandardSeller) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val validationScope = rememberCoroutineScope()

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }

    var verifiedOnlineServerMillis by remember(uiState.serverClock) {
        mutableStateOf(uiState.serverClock.strictOnlineServerMillis())
    }
    var serverNowMillis by remember(uiState.serverClock) {
        mutableStateOf(uiState.serverClock.strictOnlineServerMillis() ?: uiState.serverClock.currentServerMillis())
    }

    // Live 1-second server clock ticker across all screens/tabs for the logged-in seller.
    LaunchedEffect(uiState.serverClock) {
        var unsyncedSeconds = 0
        while (true) {
            val strictOnline = uiState.serverClock.strictOnlineServerMillis()
            verifiedOnlineServerMillis = strictOnline
            serverNowMillis = strictOnline ?: uiState.serverClock.currentServerMillis()
            if (strictOnline == null) {
                unsyncedSeconds++
                if (unsyncedSeconds % 15 == 0) {
                    viewModel.refreshServerTime()
                }
            } else {
                unsyncedSeconds = 0
            }
            delay(1_000L)
        }
    }

    val drawsById = remember(uiState.scopedDraws) { uiState.scopedDraws.associateBy { it.id } }
    val todayDateKey = remember(serverNowMillis / 30_000L, effectiveTimeZone.id) {
        RotatorAssignmentEngine.dayKeyOf(serverNowMillis, effectiveTimeZone)
    }

    val resolvedBoothAndAssignment = remember(
        user,
        uiState.scopedBooths,
        uiState.rotatorBoothAssignments,
        drawsById,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        RotatorAssignmentEngine.resolveActiveBoothForUser(
            user = user,
            tenantBooths = uiState.scopedBooths,
            assignments = uiState.rotatorBoothAssignments,
            drawsById = drawsById,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }
    val myBooth = resolvedBoothAndAssignment.first

    val permittedDraws = remember(uiState.scopedDraws, myBooth) {
        val filtered = when {
            myBooth == null -> emptyList()
            myBooth.permittedDrawIds.isNotEmpty() -> uiState.scopedDraws.filter { it.id in myBooth.permittedDrawIds }
            else -> uiState.scopedDraws
        }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(filtered)
    }

    // Retain the latest active booth and permitted draws for the day so even if a rotator's
    // single-draw assignment expires at the exact second the draw ends, the shift-end matrix
    // still launches cleanly with the correct booth branding.
    var lastKnownBooth by remember(user.id, todayDateKey) { mutableStateOf<BoothEntity?>(null) }
    var lastKnownPermittedDraws by remember(user.id, todayDateKey) { mutableStateOf<List<DrawEntity>>(emptyList()) }

    LaunchedEffect(myBooth, permittedDraws) {
        if (myBooth != null) {
            lastKnownBooth = myBooth
        }
        if (permittedDraws.isNotEmpty()) {
            lastKnownPermittedDraws = permittedDraws
        }
    }

    // Use the freshest draw entities from uiState.scopedDraws so manual closes / winning numbers
    // are detected even if a rotator assignment just expired.
    val activeDrawsPool = remember(permittedDraws, lastKnownPermittedDraws, drawsById) {
        if (permittedDraws.isNotEmpty()) {
            permittedDraws
        } else {
            lastKnownPermittedDraws.map { cached -> drawsById[cached.id] ?: cached }
        }
    }
    val activeBoothForLaunch = myBooth ?: lastKnownBooth

    var trackedPendingMatrixIds by remember(user.id, todayDateKey) {
        mutableStateOf<Set<String>?>(null)
    }
    var trackedOpenForFinalSyncIds by remember(user.id, todayDateKey) {
        mutableStateOf<Set<String>?>(null)
    }
    var shownFinishedMatrixKeys by remember(user.id, todayDateKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var pendingMatrixQueue by remember(user.id, todayDateKey) {
        mutableStateOf<List<VerifiedShiftMatrixLaunch>>(emptyList())
    }
    var pendingRetryUnverifiedIds by remember(user.id, todayDateKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var notifiedUnverifiedDrawIds by remember(user.id, todayDateKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var inFlightValidationIds by remember(user.id, todayDateKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var lastRetryElapsedMs by remember(user.id, todayDateKey) {
        mutableLongStateOf(0L)
    }

    // Detect transitions into the 1-minute pre-finish matrix loading window across ALL screens & tabs
    // without gating on POS tab 0. Also keep syncing finished draw records at exact draw cutoff.
    // Network server-time validation runs in `validationScope` so 1-second ticks never cancel it.
    LaunchedEffect(activeDrawsPool, verifiedOnlineServerMillis?.div(1_000L), effectiveTimeZone.id) {
        if (activeDrawsPool.isEmpty()) return@LaunchedEffect
        val onlineNow = verifiedOnlineServerMillis ?: return@LaunchedEffect

        // Keep syncing finished draw snapshots & rotator lifecycle when a draw reaches its actual cutoff.
        val currentlyOpenIds = activeDrawsPool
            .filter { draw ->
                !draw.isClosed &&
                    !draw.isAutoBlocked &&
                    draw.winningNumber.isNullOrBlank() &&
                    RestrictedNumberValidator.isDrawSellingOpen(draw, onlineNow, effectiveTimeZone)
            }
            .map { it.id }
            .toSet()

        val previousOpen = trackedOpenForFinalSyncIds
        val newlyClosedForSync = if (previousOpen == null) {
            trackedOpenForFinalSyncIds = currentlyOpenIds
            emptySet()
        } else {
            trackedOpenForFinalSyncIds = currentlyOpenIds
            previousOpen - currentlyOpenIds
        }
        if (newlyClosedForSync.isNotEmpty()) {
            viewModel.syncFinishedDrawRecords()
            viewModel.syncRotatorAssignmentsLifecycle()
        }

        // Rule: Load the numbering matrix 1 minute before each draw finishes (strictly by server time).
        val currentlyPendingMatrixIds = activeDrawsPool
            .filter { draw ->
                !RestrictedNumberValidator.isDrawReadyForShiftMatrixLoad(
                    draw = draw,
                    serverNowMillis = onlineNow,
                    timeZone = effectiveTimeZone
                )
            }
            .map { it.id }
            .toSet()

        val previousPending = trackedPendingMatrixIds
        val newlyReadyForMatrixIds = if (previousPending == null) {
            trackedPendingMatrixIds = currentlyPendingMatrixIds
            // If opening the app while a draw is already inside its final 1-minute window, load immediately
            // without retroactively popping up draws that already finished earlier in the day.
            activeDrawsPool
                .filter { draw ->
                    RestrictedNumberValidator.isDrawInShiftMatrixPreloadWindow(
                        draw = draw,
                        serverNowMillis = onlineNow,
                        timeZone = effectiveTimeZone
                    )
                }
                .map { it.id }
                .toSet()
        } else {
            trackedPendingMatrixIds = currentlyPendingMatrixIds
            previousPending - currentlyPendingMatrixIds
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val retryIdsDue = if (pendingRetryUnverifiedIds.isNotEmpty() && nowElapsed - lastRetryElapsedMs >= 10_000L) {
            lastRetryElapsedMs = nowElapsed
            pendingRetryUnverifiedIds
        } else {
            emptySet()
        }

        val candidateIds = (newlyReadyForMatrixIds + retryIdsDue) - inFlightValidationIds
        if (candidateIds.isEmpty()) return@LaunchedEffect

        val targetDraws = activeDrawsPool.filter { it.id in candidateIds }
        if (targetDraws.isEmpty()) return@LaunchedEffect

        val boothSnapshot = activeBoothForLaunch
        inFlightValidationIds = inFlightValidationIds + targetDraws.map { it.id }

        validationScope.launch {
            var anyVerifiedFinalized = false
            for (targetDraw in targetDraws) {
                try {
                    val validation = viewModel.validateOnlineServerTimeForShiftMatrix(
                        draw = targetDraw,
                        forceFreshFetch = true
                    )
                    val verifiedNow = validation.verifiedServerMillis
                    if (validation.isVerifiedOnline && validation.isReadyForMatrixLoad && verifiedNow != null) {
                        if (validation.isFinalized) {
                            anyVerifiedFinalized = true
                        }
                        pendingRetryUnverifiedIds = pendingRetryUnverifiedIds - targetDraw.id
                        notifiedUnverifiedDrawIds = notifiedUnverifiedDrawIds - targetDraw.id

                        val verifiedDayKey = DailyDrawRegistryBuilder.dayKeyOf(verifiedNow, validation.timeZone)
                        val popupKey = "${targetDraw.id}|$verifiedDayKey"
                        if (popupKey !in shownFinishedMatrixKeys) {
                            shownFinishedMatrixKeys = shownFinishedMatrixKeys + popupKey
                            val dayStart = DailyDrawRegistryBuilder.startOfDayMillis(verifiedNow, validation.timeZone)
                            pendingMatrixQueue = pendingMatrixQueue + VerifiedShiftMatrixLaunch(
                                draw = targetDraw,
                                booth = boothSnapshot,
                                dayStartMillis = dayStart,
                                verifiedServerMillis = verifiedNow,
                                timeZone = validation.timeZone
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    } else if (validation.isVerifiedOnline && !validation.isReadyForMatrixLoad) {
                        // Fresh internet server time confirms more than 1 minute remains; keep watching it.
                        pendingRetryUnverifiedIds = pendingRetryUnverifiedIds - targetDraw.id
                        trackedPendingMatrixIds = (trackedPendingMatrixIds ?: emptySet()) + targetDraw.id
                    } else {
                        pendingRetryUnverifiedIds = pendingRetryUnverifiedIds + targetDraw.id
                        if (targetDraw.id !in notifiedUnverifiedDrawIds) {
                            notifiedUnverifiedDrawIds = notifiedUnverifiedDrawIds + targetDraw.id
                            Toast.makeText(
                                context,
                                validation.message
                                    ?: "Se requiere hora del servidor de internet para cargar la matriz de numeración.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } finally {
                    inFlightValidationIds = inFlightValidationIds - targetDraw.id
                }
            }
            if (anyVerifiedFinalized) {
                viewModel.syncFinishedDrawRecords()
                viewModel.syncRotatorAssignmentsLifecycle()
            }
        }
    }

    val activeLaunch = pendingMatrixQueue.firstOrNull()
    if (activeLaunch != null) {
        key(activeLaunch.draw.id, activeLaunch.dayStartMillis, activeLaunch.verifiedServerMillis) {
            ShiftFinishedSalesMatrixDialog(
                seller = user,
                booth = activeLaunch.booth ?: activeBoothForLaunch,
                brandName = uiState.systemPrefs.customBrandName,
                finishedDraw = activeLaunch.draw,
                targetDateMillis = activeLaunch.dayStartMillis,
                allScopedTickets = uiState.scopedTickets,
                allScopedNumberRules = uiState.scopedNumberRules,
                allFinishedDrawRecords = uiState.scopedFinishedDrawRecords,
                serverNowMillis = activeLaunch.verifiedServerMillis,
                timeZone = activeLaunch.timeZone,
                onDismiss = {
                    pendingMatrixQueue = pendingMatrixQueue.drop(1)
                }
            )
        }
    }
}
