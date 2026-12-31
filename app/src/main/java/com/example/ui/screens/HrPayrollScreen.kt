package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrLiquidationPreview
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrRotatorDetailEngine
import com.example.data.repository.RotatorAssignmentEngine
import com.example.data.repository.formatNetCurrency
import com.example.security.BiometricAuthHelper
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun HrPayrollScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    forcedSubTab: Int? = null,
    onRequestSubTabSwitch: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val actor = uiState.currentUser ?: return
    val isExecutive = actor.roleEnum.isExecutive

    // 0=Usuarios, 1=Nómina, 2=Ingresos/Prestaciones, 3=Liquidación, 4=Análisis,
    // 5=Feriados, 6=Historial, 7=Suplentes, 8=Asist./Eval., 9=Préstamos
    var internalSubTab by remember(actor.id) { mutableIntStateOf(0) }
    val subTab = forcedSubTab ?: internalSubTab
    val switchSubTab: (Int) -> Unit = { target ->
        if (onRequestSubTabSwitch != null) {
            onRequestSubTabSwitch(target)
        } else {
            internalSubTab = target
        }
    }
    var showGeneratePayrollDialog by remember { mutableStateOf(false) }
    var showRequestLoanDialog by remember { mutableStateOf(false) }
    var editingLoanTarget by remember { mutableStateOf<InternalLoanEntity?>(null) }
    var repayLoanTarget by remember { mutableStateOf<InternalLoanEntity?>(null) }
    var showEvalDialog by remember { mutableStateOf(false) }

    val hrTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val hrNowMillis = remember(uiState.serverClock, subTab, uiState.tickets.size) {
        uiState.serverClock.currentServerMillis()
    }
    val currentYear = remember(hrNowMillis, hrTimeZone) {
        HrManagementEngine.yearOf(hrNowMillis, hrTimeZone)
    }
    val todayKey = remember(hrNowMillis, hrTimeZone) {
        HrManagementEngine.dateKeyOf(hrNowMillis, hrTimeZone)
    }
    val drawsById = remember(uiState.scopedDraws) { uiState.scopedDraws.associateBy { it.id } }
    val boothsById = remember(uiState.booths) { uiState.booths.associateBy { it.id } }

    // --- New HR Department Shared States ---
    // Gestión de Usuarios filters & modals
    var hrUserSearch by remember { mutableStateOf("") }
    var hrUserCompFilter by remember { mutableStateOf<CompensationType?>(CompensationType.FIXED) }
    var hrUserRoleFilter by remember { mutableStateOf<UserRole?>(UserRole.SELLER) }
    var hrUserMonthFilter by remember { mutableStateOf<Int?>(null) }
    var hrUserYearFilter by remember { mutableStateOf<Int?>(null) }
    var showAdminsDeclaredScreen by remember { mutableStateOf(false) }
    var selectedHrUserIdForDetail by remember { mutableStateOf<String?>(null) }
    var editingHrUser by remember { mutableStateOf<UserEntity?>(null) }
    var editingDailyWageUser by remember { mutableStateOf<UserEntity?>(null) }
    var editingBenefitsUser by remember { mutableStateOf<UserEntity?>(null) }

    // Ingresos / Prestaciones states
    var incomeSelectedUserId by remember { mutableStateOf("") }
    var incomeSelectedYear by remember { mutableIntStateOf(currentYear) }

    // Feriados states
    var holidaySelectedYear by remember { mutableIntStateOf(currentYear) }
    var showHolidayFormDialog by remember { mutableStateOf(false) }
    var editingHoliday by remember { mutableStateOf<HrHolidayEntity?>(null) }

    // Liquidación + Ventana de Proceso + Acceso Independiente de Liquidados + Reporte Recibido
    var liquidationSubView by remember { mutableIntStateOf(0) } // 0 = Liquidar Colaborador, 1 = Usuarios Liquidados
    var liqActiveSearchQuery by remember { mutableStateOf("") }
    var liqActiveRoleFilter by remember { mutableStateOf<UserRole?>(null) }
    var liqSearchQuery by remember { mutableStateOf("") }
    var liqRoleFilter by remember { mutableStateOf<UserRole?>(null) }
    var processingLiquidationUserId by remember { mutableStateOf<String?>(null) }
    var viewingLiquidationInvoice by remember { mutableStateOf<HrContractLiquidationEntity?>(null) }

    // Análisis de Usuarios states
    var analyticsStartDate by remember {
        mutableStateOf(HrManagementEngine.dateKeyOf(hrNowMillis - 29L * 86_400_000L, hrTimeZone))
    }
    var analyticsEndDate by remember { mutableStateOf(todayKey) }
    var analyticsSearch by remember { mutableStateOf("") }
    var analyticsRoleFilter by remember { mutableStateOf<UserRole?>(null) }

    // Nómina Semanal / Quincenal / Mensual + Categoría + Fondo Liquidaciones states
    var payrollSubView by remember { mutableIntStateOf(0) } // 0=Planilla, 1=Fondo Liquidaciones
    var batchPayrollCategory by remember { mutableStateOf(HrPayrollCategory.OPERATIONAL) }
    var historyPayrollCategoryFilter by remember { mutableStateOf<HrPayrollCategory?>(null) }
    var liqFundFilterMode by remember { mutableIntStateOf(0) }
    var batchPayrollFrequency by remember { mutableStateOf(HrPayrollFrequency.BIWEEKLY) }
    var batchPayrollStart by remember {
        mutableStateOf(HrManagementEngine.dateKeyOf(hrNowMillis - 14L * 86_400_000L, hrTimeZone))
    }
    var batchPayrollEnd by remember { mutableStateOf(todayKey) }
    var editingPayrollRun by remember { mutableStateOf<HrPayrollRunEntity?>(null) }
    var deletingPayrollRun by remember { mutableStateOf<HrPayrollRunEntity?>(null) }
    var selectedPayrollDetailUserId by remember { mutableStateOf<String?>(null) }

    // Bitácora de Modificaciones y Eliminaciones states
    var historySearch by remember { mutableStateOf("") }
    var historyTypeFilter by remember { mutableStateOf<HrChangeType?>(null) }
    var historyStartDateKey by remember { mutableStateOf("") }
    var historyEndDateKey by remember { mutableStateOf("") }

    // Préstamos Internos + Caja Chica de Préstamos states
    var loanSubView by remember { mutableStateOf(HrLoanSubView.DASHBOARD) }
    var loanCobranzaFilter by remember { mutableStateOf(HrCobranzaStatusFilter.ALL) }
    var loanStatusFilter by remember { mutableStateOf(HrLoanStatusFilter.ACTIVE) }
    var loanSearchQuery by remember { mutableStateOf("") }
    var loanLedgerStartDate by remember { mutableStateOf("") }
    var loanLedgerEndDate by remember { mutableStateOf("") }
    var loanLedgerTypeFilter by remember { mutableStateOf(HrLedgerTypeFilter.ALL) }
    var loanStatementSelectedId by remember { mutableStateOf("") }
    var showFundFromCajaDialog by remember { mutableStateOf(false) }
    var viewingCajaDebitReport by remember { mutableStateOf<com.example.data.repository.CajaToLoanFundDebitReport?>(null) }
    var viewingLoanStatementTarget by remember { mutableStateOf<InternalLoanEntity?>(null) }
    var viewingLoanDisbursementReceipt by remember { mutableStateOf<com.example.data.repository.LoanCreationResult?>(null) }
    var viewingLoanPaymentReceipt by remember { mutableStateOf<com.example.data.repository.LoanPaymentReceiptData?>(null) }

    // Suplentes / Rotadores states (Lista interactiva + Detalle completo RRHH con filtro por fechas)
    var rotatorSearchQuery by remember { mutableStateOf("") }
    var rotatorCompFilter by remember { mutableStateOf<CompensationType?>(null) }
    var selectedRotatorDetailId by remember { mutableStateOf<String?>(null) }
    var rotatorDetailStartDate by remember {
        mutableStateOf(HrManagementEngine.dateKeyOf(hrNowMillis - 29L * 86_400_000L, hrTimeZone))
    }
    var rotatorDetailEndDate by remember { mutableStateOf(todayKey) }

    val todayCobranzaBadgeCount = remember(
        uiState.scopedLoans,
        uiState.scopedHrLoanFundMovements,
        uiState.scopedPayrollReceipts,
        uiState.users,
        uiState.booths,
        uiState.scopedRotatorBoothAssignments,
        todayKey
    ) {
        com.example.data.repository.HrLoanEngine.computeDailyCollectionSummary(
            loans = uiState.scopedLoans,
            movements = uiState.scopedHrLoanFundMovements,
            receipts = uiState.scopedPayrollReceipts,
            users = uiState.users,
            booths = uiState.booths,
            rotatorAssignments = uiState.scopedRotatorBoothAssignments,
            serverNowMillis = hrNowMillis,
            timeZone = hrTimeZone
        ).totalInstallmentsCount
    }

    LaunchedEffect(uiState.activeTenantId, subTab) {
        viewModel.syncRotatorAssignmentsLifecycle(uiState.serverClock.currentServerMillis())
    }

    val hrMenus = listOf(
        Triple(0, "Usuarios", "hr_tab_users"),
        Triple(1, "Nómina", "hr_tab_payroll"),
        Triple(2, "Ingresos", "hr_tab_income"),
        Triple(3, "Liquidación", "hr_tab_liquidation"),
        Triple(4, "Análisis", "hr_tab_analytics"),
        Triple(5, "Feriados", "hr_tab_holidays"),
        Triple(6, "Bitácora", "hr_tab_history"),
        Triple(7, "Suplentes", "hr_tab_substitutes"),
        Triple(8, "Asist./Eval.", "hr_tab_attendance"),
        Triple(9, "Préstamos", "hr_tab_loans")
    )

    val hrSubmenuItems = remember(hrMenus, uiState.pendingCajaLoanFundRequests.size, todayCobranzaBadgeCount) {
        hrMenus.map { (tabId, label, tag) ->
            val tabIcon = when (tabId) {
                0 -> Icons.Default.People
                1 -> Icons.Default.Payments
                2 -> Icons.Default.TrendingUp
                3 -> Icons.Default.PersonOff
                4 -> Icons.Default.Analytics
                5 -> Icons.Default.EventAvailable
                6 -> Icons.Default.HistoryEdu
                7 -> Icons.Default.SwapHoriz
                8 -> Icons.Default.FactCheck
                9 -> Icons.Default.RequestQuote
                else -> Icons.Default.Dashboard
            }
            SubmenuNavItem(
                key = tabId.toString(),
                label = label,
                icon = tabIcon,
                testTag = tag,
                badgeCount = if (tabId == 9) uiState.pendingCajaLoanFundRequests.size + todayCobranzaBadgeCount else 0
            )
        }
    }

    val selectedRotatorForDetail = remember(selectedRotatorDetailId, uiState.scopedUsers) {
        selectedRotatorDetailId?.let { id ->
            uiState.scopedUsers.firstOrNull { it.id == id && it.roleEnum == UserRole.ROTATOR }
        }
    }

    if (showAdminsDeclaredScreen) {
        HrAdminsDeclaredUsersScreen(
            uiState = uiState,
            currentYear = currentYear,
            timeZone = hrTimeZone,
            onSelectUser = { selectedHrUserIdForDetail = it.id },
            onBack = { showAdminsDeclaredScreen = false }
        )
    } else if (selectedRotatorForDetail != null) {
        val rotatorFullDetail = remember(
            selectedRotatorForDetail,
            rotatorDetailStartDate,
            rotatorDetailEndDate,
            uiState.users,
            uiState.booths,
            uiState.scopedDraws,
            uiState.tickets,
            uiState.finishedDrawRecords,
            uiState.scopedRotatorBoothAssignments,
            uiState.scopedSellerNonWorkedShifts,
            uiState.scopedSubstituteShifts,
            uiState.scopedRotatorCashCollections,
            uiState.scopedLoans,
            uiState.scopedHrLoanFundMovements,
            uiState.scopedPayrollReceipts,
            uiState.scopedAdminPayrollVerifications,
            uiState.scopedHrHolidays,
            uiState.scopedHrBenefitOverrides,
            uiState.scopedHrBenefitSettlements,
            uiState.scopedAttendanceLogs,
            uiState.scopedPerformanceEvals,
            uiState.scopedHandovers,
            uiState.scopedCollectionInvoices,
            uiState.scopedHrStaffAbsences,
            hrNowMillis,
            hrTimeZone.id
        ) {
            HrRotatorDetailEngine.buildRotatorFullDetail(
                rotator = selectedRotatorForDetail,
                startDateKey = rotatorDetailStartDate,
                endDateKey = rotatorDetailEndDate,
                users = uiState.users,
                booths = uiState.booths,
                draws = uiState.scopedDraws,
                tickets = uiState.tickets,
                finishedDrawRecords = uiState.finishedDrawRecords,
                assignments = uiState.scopedRotatorBoothAssignments,
                nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
                substituteShifts = uiState.scopedSubstituteShifts,
                rotatorCashCollections = uiState.scopedRotatorCashCollections,
                loans = uiState.scopedLoans,
                loanFundMovements = uiState.scopedHrLoanFundMovements,
                payrollReceipts = uiState.scopedPayrollReceipts,
                adminPayrollVerifications = uiState.scopedAdminPayrollVerifications,
                holidays = uiState.scopedHrHolidays,
                benefitOverrides = uiState.scopedHrBenefitOverrides,
                benefitSettlements = uiState.scopedHrBenefitSettlements,
                attendanceLogs = uiState.scopedAttendanceLogs,
                evaluations = uiState.scopedPerformanceEvals,
                handovers = uiState.scopedHandovers,
                collectionInvoices = uiState.scopedCollectionInvoices,
                staffAbsences = uiState.scopedHrStaffAbsences,
                serverNowMillis = hrNowMillis,
                timeZone = hrTimeZone
            )
        }
        HrRotatorDetailScreen(
            report = rotatorFullDetail,
            startDateKey = rotatorDetailStartDate,
            endDateKey = rotatorDetailEndDate,
            todayKey = todayKey,
            serverNowMillis = hrNowMillis,
            timeZone = hrTimeZone,
            onDateRangeChange = { newStart, newEnd ->
                rotatorDetailStartDate = newStart
                rotatorDetailEndDate = newEnd
            },
            onOpenLoanStatement = { loan -> viewingLoanStatementTarget = loan },
            onPrintReport = {
                val lines = HrRotatorDetailEngine.buildPrintableHrRotatorReportLines(rotatorFullDetail)
                viewModel.printGeneralReport(
                    printContext = context,
                    title = "REPORTE RRHH — ROTADOR",
                    subtitle = "${selectedRotatorForDetail.fullName} (${rotatorFullDetail.dateRangeDisplayLabel})",
                    lines = lines,
                    footer = "Generado por RRHH • ${actor.fullName}"
                )
            },
            onBack = { selectedRotatorDetailId = null }
        )
    } else {
        val hrContentBody: @Composable () -> Unit = {
            val rotatorSummaries = remember(
                subTab,
                uiState.scopedUsers,
                uiState.users,
                uiState.booths,
                uiState.scopedDraws,
                uiState.tickets,
                uiState.scopedRotatorBoothAssignments,
                uiState.scopedSellerNonWorkedShifts,
                uiState.scopedSubstituteShifts,
                uiState.scopedLoans,
                uiState.scopedHrLoanFundMovements,
                uiState.scopedPayrollReceipts,
                hrNowMillis,
                hrTimeZone.id
            ) {
                if (subTab != 7) {
                    emptyList()
                } else {
                    uiState.scopedUsers
                        .filter { it.roleEnum == UserRole.ROTATOR }
                        .sortedWith(compareByDescending<UserEntity> { it.isActive && !it.isLiquidated }.thenBy { it.fullName.lowercase() })
                        .map { rot ->
                            HrRotatorDetailEngine.buildRotatorListSummary(
                                rotator = rot,
                                users = uiState.users,
                                booths = uiState.booths,
                                draws = uiState.scopedDraws,
                                tickets = uiState.tickets,
                                assignments = uiState.scopedRotatorBoothAssignments,
                                nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
                                substituteShifts = uiState.scopedSubstituteShifts,
                                loans = uiState.scopedLoans,
                                loanFundMovements = uiState.scopedHrLoanFundMovements,
                                payrollReceipts = uiState.scopedPayrollReceipts,
                                serverNowMillis = hrNowMillis,
                                timeZone = hrTimeZone
                            )
                        }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (subTab == 0) {
            hrUsersManagementItems(
                uiState = uiState,
                actor = actor,
                searchQuery = hrUserSearch,
                onSearchChange = { hrUserSearch = it },
                compFilter = hrUserCompFilter,
                onCompFilterChange = { hrUserCompFilter = it },
                roleFilter = hrUserRoleFilter,
                onRoleFilterChange = { hrUserRoleFilter = it },
                selectedMonth = hrUserMonthFilter,
                onSelectMonth = { hrUserMonthFilter = it },
                selectedYear = hrUserYearFilter,
                onSelectYear = { hrUserYearFilter = it },
                currentYear = currentYear,
                timeZone = hrTimeZone,
                onSelectUser = { selectedHrUserIdForDetail = it.id },
                onOpenAdminsDeclaredScreen = { showAdminsDeclaredScreen = true },
                onOpenChangeHistory = { switchSubTab(6) }
            )
        } else if (subTab == 1) {
            hrBatchPayrollRunItems(
                uiState = uiState,
                actor = actor,
                payrollSubView = payrollSubView,
                onSelectPayrollSubView = { payrollSubView = it },
                category = batchPayrollCategory,
                onSelectCategory = { batchPayrollCategory = it },
                historyCategoryFilter = historyPayrollCategoryFilter,
                onSelectHistoryCategoryFilter = { historyPayrollCategoryFilter = it },
                frequency = batchPayrollFrequency,
                onSelectFrequency = { freq ->
                    batchPayrollFrequency = freq
                    val daysBack = (freq.defaultDays - 1).coerceAtLeast(0).toLong()
                    batchPayrollStart = HrManagementEngine.dateKeyOf(hrNowMillis - daysBack * 86_400_000L, hrTimeZone)
                    batchPayrollEnd = todayKey
                },
                startDateKey = batchPayrollStart,
                onStartDateChange = { batchPayrollStart = it },
                endDateKey = batchPayrollEnd,
                onEndDateChange = { batchPayrollEnd = it },
                timeZone = hrTimeZone,
                onSavePayrollRun = { comp ->
                    viewModel.saveHrPayrollRun(comp)
                },
                onPrintPayrollRun = { comp ->
                    val lines = buildList {
                        add("CATEGORIA: ${comp.category.labelEs.uppercase()} (${comp.category.rolesSummaryEs})")
                        add("PERIODO: ${comp.periodLabel}")
                        add("COLABORADORES: ${comp.lines.size}")
                        add("--------------------------------")
                        comp.lines.forEach { l ->
                            add("${l.user.fullName} (${l.user.roleEnum.labelEs}): Neto ${formatNetCurrency("C$", l.netPayable)} | Res ${formatNetCurrency("C$", l.totalLiquidationReserve)}")
                        }
                        add("--------------------------------")
                        add("BRUTO + FERIADOS: ${formatNetCurrency("C$", comp.totalGrossEarned)}")
                        add("DEDUCCIONES PREST.: -${formatNetCurrency("C$", comp.totalDeductions)}")
                        add("TOTAL EXACTO A PAGAR: ${formatNetCurrency("C$", comp.totalNetPayable)}")
                        add("================================")
                        add("APARTADO CAJA -> FONDO LIQUIDACIONES:")
                        add("  Aguinaldo: ${formatNetCurrency("C$", comp.totalAguinaldoReserve)}")
                        add("  Vacaciones: ${formatNetCurrency("C$", comp.totalVacacionesReserve)}")
                        add("  Indemnizacion: ${formatNetCurrency("C$", comp.totalIndemnizacionReserve)}")
                        add("  TOTAL APARTAR: ${formatNetCurrency("C$", comp.totalLiquidationCajaReserve)}")
                        add("TOTAL DEDUCIDO DE CAJA: ${formatNetCurrency("C$", comp.totalCajaDeducted)}")
                    }
                    viewModel.printGeneralReport(
                        printContext = context,
                        title = "NOMINA ${comp.category.labelEs.uppercase()} (${comp.frequency.labelEs.uppercase()})",
                        subtitle = "${comp.startDateKey} al ${comp.endDateKey}",
                        lines = lines,
                        footer = "RRHH • Generado por ${actor.fullName}"
                    )
                },
                onReprintSavedRun = { run ->
                    val lines = buildList {
                        add("FOLIO: ${run.folioNumber}")
                        add("CATEGORIA: ${run.categoryEnum.labelEs}")
                        add("MODALIDAD: ${run.frequencyEnum.labelEs}")
                        add("PERIODO: ${run.startDateKey} al ${run.endDateKey}")
                        add("COLABORADORES: ${run.employeeCount}")
                        add("--------------------------------")
                        add("TOTAL PAGADO NOMINA: ${formatNetCurrency("C$", run.totalNetPayable)}")
                        add("APARTADO FONDO LIQUIDACIONES: ${formatNetCurrency("C$", run.totalLiquidationCajaReserve)}")
                        add("TOTAL DEDUCIDO DE CAJA: ${formatNetCurrency("C$", run.effectiveTotalCajaDeducted)}")
                        add("  Aguinaldo: ${formatNetCurrency("C$", run.totalAguinaldoReserve)}")
                        add("  Vacaciones: ${formatNetCurrency("C$", run.totalVacacionesReserve)}")
                        add("  Indemnizacion: ${formatNetCurrency("C$", run.totalIndemnizacionReserve)}")
                        if (run.breakdownSummary.isNotBlank()) {
                            add("--------------------------------")
                            add(run.breakdownSummary)
                        }
                    }
                    viewModel.printGeneralReport(
                        printContext = context,
                        title = "RESUMEN NOMINA ${run.folioNumber}",
                        subtitle = run.periodLabel,
                        lines = lines,
                        footer = "RRHH • ${run.createdByName}"
                    )
                },
                onEditSavedRun = { run ->
                    if (isExecutive) editingPayrollRun = run
                },
                onDeleteSavedRun = { run ->
                    if (isExecutive) deletingPayrollRun = run
                },
                onSelectPayrollUser = { u ->
                    selectedPayrollDetailUserId = u.id
                }
            )

            if (payrollSubView == 1) {
                hrLiquidationReserveItems(
                    uiState = uiState,
                    filterMode = liqFundFilterMode,
                    onSelectFilterMode = { liqFundFilterMode = it },
                    timeZone = hrTimeZone,
                    onPrintFundReport = {
                        val savedRuns = uiState.scopedHrPayrollRuns
                        val liquidations = uiState.scopedHrContractLiquidations
                        val benefitSettlements = uiState.scopedHrBenefitSettlements
                        val totalAccrued = savedRuns.sumOf { it.totalLiquidationCajaReserve }
                        val totalDisbursed = liquidations.sumOf {
                            it.aguinaldoAmount + it.vacacionesAmount + it.indemnizacionAmount
                        } + benefitSettlements.sumOf { it.totalAmount }
                        val lines = buildList {
                            add("SALDO EXACTO EN CAJA LIQUIDACIONES: ${formatNetCurrency("C$", uiState.systemPrefs.benefitsReserveBalance)}")
                            add("TOTAL APARTADO EN NOMINAS: +${formatNetCurrency("C$", totalAccrued)}")
                            add("TOTAL PAGADO EN LIQUIDACIONES: -${formatNetCurrency("C$", totalDisbursed)}")
                            add("--------------------------------")
                            add("Aguinaldo acumulado: ${formatNetCurrency("C$", savedRuns.sumOf { it.totalAguinaldoReserve })}")
                            add("Vacaciones acumuladas: ${formatNetCurrency("C$", savedRuns.sumOf { it.totalVacacionesReserve })}")
                            add("Indemnizacion acumulada: ${formatNetCurrency("C$", savedRuns.sumOf { it.totalIndemnizacionReserve })}")
                            add("--------------------------------")
                            savedRuns.forEach { r ->
                                add("+ ${r.folioNumber} (${r.categoryEnum.labelEs} ${r.startDateKey}..${r.endDateKey}): ${formatNetCurrency("C$", r.totalLiquidationCajaReserve)}")
                            }
                            liquidations.forEach { l ->
                                val paid = l.aguinaldoAmount + l.vacacionesAmount + l.indemnizacionAmount
                                add("- ${l.folioNumber} (${l.userFullName}): ${formatNetCurrency("C$", paid)}")
                            }
                            benefitSettlements.forEach { s ->
                                add("- ${s.folioNumber} (${s.userFullName} • ${s.benefitTypeEnum.labelEs}): ${formatNetCurrency("C$", s.totalAmount)}")
                            }
                        }
                        viewModel.printGeneralReport(
                            printContext = context,
                            title = "FONDO DE LIQUIDACIONES (CAJA)",
                            subtitle = "Estado e historial al $todayKey",
                            lines = lines,
                            footer = "RRHH • Emitido por ${actor.fullName}"
                        )
                    }
                )
            }

            if (payrollSubView == 0) {
                item(key = "hr_individual_receipts_divider") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                }

                item {
                    SectionHeader(
                        title = "Recibos Individuales Detallados (RRHH)",
                        subtitle = "Admin paga Vendedores • Caja paga Admin/Gerencia • Bloqueo Liquidado anti-duplicado",
                        action = {
                            if (isExecutive || actor.roleEnum == UserRole.HR) {
                                Button(
                                    onClick = { showGeneratePayrollDialog = true },
                                    modifier = Modifier.testTag("open_generate_payroll_btn")
                                ) {
                                    Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Generar")
                                }
                            }
                        }
                    )
                }

                if (uiState.scopedPayrollReceipts.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay recibos de nómina generados en este periodo.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(uiState.scopedPayrollReceipts, key = { it.id }) { r ->
                val statusColor = when (r.statusEnum) {
                    PayrollStatus.PENDING_APPROVAL -> RiskAmber
                    PayrollStatus.APPROVED -> InfoBlue
                    PayrollStatus.LIQUIDADO -> RiskGreen
                }
                val canExecute = r.statusEnum == PayrollStatus.APPROVED &&
                    (actor.role == r.paidByRole || isExecutive)
                val empRecord = uiState.users.firstOrNull { it.id == r.employeeId }
                val empBoothLabel = if (empRecord?.roleEnum?.isStandardSeller == true) {
                    val bName = empRecord.assignedBoothName.ifBlank {
                        uiState.booths.firstOrNull { it.assignedSellerId == empRecord.id }?.name.orEmpty()
                    }
                    " • Puesto: ${bName.ifBlank { "Sin puesto" }}"
                } else ""

                SystemTitledPanel(
                    title = "${r.employeeName} • ${r.periodLabel}",
                    subtitle = "Días: ${r.daysWorked} • Ejecuta pago: ${r.paidByRole}$empBoothLabel",
                    icon = Icons.Default.ReceiptLong,
                    headerColor = statusColor,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 8.dp,
                    headerTrailing = { onHdr ->
                        Surface(
                            color = onHdr.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, onHdr.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = r.statusEnum.labelEs,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = onHdr,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Base: ${formatMoney(r.baseSalary)}", style = MaterialTheme.typography.bodySmall)
                        Text("Comisiones: ${formatMoney(r.commissions)}", style = MaterialTheme.typography.bodySmall)
                        Text("Bono/Fer: ${formatMoney(r.holidayAndBonus)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (r.shiftDeductions > 0.0 || r.substituteCredits > 0.0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ausencias Sorteo: -${formatMoney(r.shiftDeductions)}", style = MaterialTheme.typography.bodySmall, color = RiskRed)
                            Text("Suplencias: +${formatMoney(r.substituteCredits)}", style = MaterialTheme.typography.bodySmall, color = RiskGreen)
                        }
                    }
                    if (r.loanCapitalDeduction > 0.0 || r.loanInterestDeduction > 0.0) {
                        Text(
                            "Préstamo Interno: Capital -${formatMoney(r.loanCapitalDeduction)} • Interés -${formatMoney(r.loanInterestDeduction)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed
                        )
                    }
                    Text(
                        "Reserva Ley (Caja Prestaciones): Vac ${formatMoney(r.vacationAccrual)} • Aguin ${formatMoney(r.aguinaldoAccrual)} • Prest ${formatMoney(r.severanceAccrual)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("NETO A PAGAR", style = MaterialTheme.typography.labelLarge)
                        Text(
                            formatMoney(r.netPayable),
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = RiskGreen
                        )
                    }

                    if (r.statusEnum == PayrollStatus.PENDING_APPROVAL && isExecutive) {
                        SwipeToConfirmBar(
                            label = "Deslizar para Aprobar Recibo (Gerencia)",
                            confirmColor = InfoBlue,
                            onConfirmed = { viewModel.approvePayrollReceipt(r) },
                            testTagPrefix = "approve_payroll_${r.id}"
                        )
                    } else if (canExecute) {
                        SwipeToConfirmBar(
                            label = "Deslizar para Liquidar y Bloquear Pago",
                            confirmColor = RiskGreen,
                            onConfirmed = { viewModel.executePayrollDisbursement(r) },
                            testTagPrefix = "pay_payroll_${r.id}"
                        )
                    }
                }
            }
            }
        } else if (subTab == 2) {
            hrIncomeAndBenefitsItems(
                uiState = uiState,
                actor = actor,
                selectedUserId = incomeSelectedUserId,
                onSelectUserId = { incomeSelectedUserId = it },
                selectedYear = incomeSelectedYear,
                onSelectYear = { incomeSelectedYear = it },
                timeZone = hrTimeZone,
                serverNowMillis = hrNowMillis,
                onEditBenefitsForUser = { editingBenefitsUser = it }
            )
        } else if (subTab == 3) {
            hrLiquidationItems(
                uiState = uiState,
                actor = actor,
                liquidationSubView = liquidationSubView,
                onSelectLiquidationSubView = { liquidationSubView = it },
                activeSearchQuery = liqActiveSearchQuery,
                onActiveSearchChange = { liqActiveSearchQuery = it },
                activeRoleFilter = liqActiveRoleFilter,
                onActiveRoleFilterChange = { liqActiveRoleFilter = it },
                liquidatedSearchQuery = liqSearchQuery,
                onLiquidatedSearchChange = { liqSearchQuery = it },
                liquidatedRoleFilter = liqRoleFilter,
                onLiquidatedRoleFilterChange = { liqRoleFilter = it },
                timeZone = hrTimeZone,
                onOpenProcessLiquidationWindow = { u -> processingLiquidationUserId = u.id },
                onOpenInvoiceDialog = { viewingLiquidationInvoice = it }
            )
        } else if (subTab == 4) {
            hrUserAnalyticsItems(
                uiState = uiState,
                startDateKey = analyticsStartDate,
                onStartDateChange = { analyticsStartDate = it },
                endDateKey = analyticsEndDate,
                onEndDateChange = { analyticsEndDate = it },
                searchQuery = analyticsSearch,
                onSearchChange = { analyticsSearch = it },
                roleFilter = analyticsRoleFilter,
                onRoleFilterChange = { analyticsRoleFilter = it },
                timeZone = hrTimeZone,
                serverNowMillis = hrNowMillis
            )
        } else if (subTab == 5) {
            hrHolidaysManagementItems(
                uiState = uiState,
                actor = actor,
                selectedYear = holidaySelectedYear,
                onSelectYear = { holidaySelectedYear = it },
                onSeedDefaultYear = { yr -> viewModel.seedDefaultHrHolidaysForYear(yr) },
                onAddHoliday = {
                    editingHoliday = null
                    showHolidayFormDialog = true
                },
                onEditHoliday = { hol ->
                    editingHoliday = hol
                    showHolidayFormDialog = true
                },
                onDeleteHoliday = { hol -> viewModel.deleteHrHoliday(hol) },
                timeZone = hrTimeZone,
                serverNowMillis = hrNowMillis
            )
        } else if (subTab == 6) {
            hrUserChangeHistoryItems(
                uiState = uiState,
                searchQuery = historySearch,
                onSearchChange = { historySearch = it },
                typeFilter = historyTypeFilter,
                onTypeFilterChange = { historyTypeFilter = it },
                startDateKey = historyStartDateKey,
                onStartDateChange = { historyStartDateKey = it },
                endDateKey = historyEndDateKey,
                onEndDateChange = { historyEndDateKey = it },
                serverNowMillis = hrNowMillis,
                timeZone = hrTimeZone
            )
        } else if (subTab == 7) {
            hrRotatorsListItems(
                allSummaries = rotatorSummaries,
                searchQuery = rotatorSearchQuery,
                onSearchChange = { rotatorSearchQuery = it },
                compFilter = rotatorCompFilter,
                onCompFilterChange = { rotatorCompFilter = it },
                onSelectRotator = { rot -> selectedRotatorDetailId = rot.id }
            )
        } else if (subTab == 8) {
            // Biometric Attendance Registration + Staff Performance Evaluations
            item {
                SectionHeader(
                    title = "Registro de Asistencia Biométrica",
                    subtitle = "Entrada y salida con validación biométrica facial/huella contra fraude horario"
                )
            }

            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Usuario Activo: ${actor.fullName} (${actor.roleEnum.labelEs})", style = MaterialTheme.typography.titleSmall)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    BiometricAuthHelper.promptBiometric(
                                        context = context,
                                        title = "Asistencia Biométrica (Entrada)",
                                        subtitle = "Valide su rostro o huella para marcar entrada",
                                        onSuccess = { viewModel.recordBiometricAttendance(isCheckIn = true, biometricVerified = true) },
                                        onError = { viewModel.recordBiometricAttendance(isCheckIn = true, biometricVerified = false) }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                modifier = Modifier.weight(1f).testTag("biometric_checkin_btn")
                            ) {
                                Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Marcar Entrada")
                            }
                            OutlinedButton(
                                onClick = { viewModel.recordBiometricAttendance(isCheckIn = false, biometricVerified = true) },
                                modifier = Modifier.weight(1f).testTag("biometric_checkout_btn")
                            ) {
                                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Marcar Salida")
                            }
                        }
                    }
                }
            }

            items(uiState.scopedAttendanceLogs.take(15), key = { it.id }) { log ->
                val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                val inStr = fmt.format(Date(log.checkInTs))
                val outStr = log.checkOutTs?.let { fmt.format(Date(it)) } ?: "En sorteo"
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${log.userName} (${log.userRole})", style = MaterialTheme.typography.titleSmall)
                            Text("Entrada: $inStr • Salida: $outStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(color = RiskGreenContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                if (log.biometricVerified) "BIOMÉTRICO" else "MANUAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader(
                    title = "Evaluación de Desempeño del Personal",
                    subtitle = "Productividad, puntualidad y cumplimiento de metas para bonos y ascensos",
                    action = {
                        if (actor.roleEnum in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.HR, UserRole.ADMINISTRATOR)) {
                            Button(onClick = { showEvalDialog = true }, modifier = Modifier.testTag("open_perf_eval_btn")) {
                                Icon(Icons.Default.Grade, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Evaluar")
                            }
                        }
                    }
                )
            }

            if (uiState.scopedPerformanceEvals.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Sin evaluaciones de desempeño registradas aún.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp))
                    }
                }
            } else {
                items(uiState.scopedPerformanceEvals, key = { it.id }) { ev ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ev.userName, style = MaterialTheme.typography.titleMedium)
                                Text("Por ${ev.evaluatedBy}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Productividad: ${ev.productivityScore}%", style = MaterialTheme.typography.labelLarge, color = ImperialTeal)
                                Text("Puntualidad: ${ev.punctualityScore}%", style = MaterialTheme.typography.labelLarge, color = RiskGreen)
                                Text("Meta: ${ev.goalAttainmentPct}%", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                            }
                            if (ev.notes.isNotBlank()) {
                                Text(ev.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else {
            hrLoansManagementItems(
                uiState = uiState,
                viewModel = viewModel,
                actor = actor,
                timeZone = hrTimeZone,
                selectedSubView = loanSubView,
                onSelectSubView = { loanSubView = it },
                statusFilter = loanStatusFilter,
                onSelectStatusFilter = { loanStatusFilter = it },
                searchQuery = loanSearchQuery,
                onSearchQueryChange = { loanSearchQuery = it },
                ledgerStartDateKey = loanLedgerStartDate,
                ledgerEndDateKey = loanLedgerEndDate,
                onLedgerStartDateChange = { loanLedgerStartDate = it },
                onLedgerEndDateChange = { loanLedgerEndDate = it },
                ledgerTypeFilter = loanLedgerTypeFilter,
                onLedgerTypeFilterChange = { loanLedgerTypeFilter = it },
                statementSelectedLoanId = loanStatementSelectedId,
                onSelectStatementLoanId = { loanStatementSelectedId = it },
                onOpenNewLoanDialog = { showRequestLoanDialog = true },
                onOpenFundFromCajaDialog = { showFundFromCajaDialog = true },
                onOpenRecordPaymentDialog = { repayLoanTarget = it },
                onOpenEditTermsDialog = { editingLoanTarget = it },
                onOpenLoanStatementDialog = { viewingLoanStatementTarget = it },
                onOpenDisbursementReceipt = { loan ->
                    viewingLoanDisbursementReceipt = com.example.data.repository.LoanCreationResult(loan = loan)
                },
                onOpenPaymentReceipt = { receiptData ->
                    viewingLoanPaymentReceipt = receiptData
                },
                onTransferApprovedReport = { viewingCajaDebitReport = it },
                cobranzaFilter = loanCobranzaFilter,
                onSelectCobranzaFilter = { loanCobranzaFilter = it }
            )
        }
    }
        }
        if (forcedSubTab != null) {
            hrContentBody()
        } else {
            DockableSubmenuLayout(
                screenKey = "hr",
                screenTitle = "RRHH",
                items = hrSubmenuItems,
                selectedKey = subTab.toString(),
                onSelect = { key -> switchSubTab(key.toIntOrNull() ?: 0) },
                asPrimaryMainMenu = false
            ) {
                hrContentBody()
            }
        }
    }

    // --- Dialog: Generate Payroll Receipt ---
    if (showGeneratePayrollDialog) {
        val employees = uiState.scopedUsers.filter { it.roleEnum != UserRole.OWNER }
        var empId by remember { mutableStateOf(employees.firstOrNull()?.id ?: "") }
        var period by remember { mutableStateOf("Quincena Actual") }
        var daysTxt by remember { mutableStateOf("15") }

        AlertDialog(
            onDismissRequest = { showGeneratePayrollDialog = false },
            title = { Text("Generar Recibo Detallado RRHH") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = period, onValueChange = { period = it }, label = { Text("Etiqueta de Periodo / Sorteo") }, singleLine = true)
                    OutlinedTextField(value = daysTxt, onValueChange = { daysTxt = it.filter { c -> c.isDigit() } }, label = { Text("Días Laborados") }, singleLine = true)
                    Text("Seleccione Empleado:", style = MaterialTheme.typography.labelLarge)
                    if (employees.isEmpty()) {
                        Text("Cree empleados en Operaciones → Usuarios primero.", color = RiskRed, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val selectedEmp = employees.firstOrNull { it.id == empId }
                        if (selectedEmp?.roleEnum == UserRole.ROTATOR) {
                            val rotMovements = uiState.scopedSubstituteShifts.filter { it.rotatorId == selectedEmp.id }
                            val legacyCredits = rotMovements.sumOf { it.shiftWageAmount }
                            val rotSummary = RotatorAssignmentEngine.buildRotatorSummary(
                                rotator = selectedEmp,
                                assignments = uiState.scopedRotatorBoothAssignments,
                                shifts = uiState.scopedSellerNonWorkedShifts,
                                tickets = uiState.scopedTickets,
                                drawsById = drawsById,
                                boothsById = boothsById,
                                serverNowMillis = hrNowMillis,
                                timeZone = hrTimeZone
                            )
                            Surface(
                                color = ImperialTeal.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        "Control RRHH Rotador • Pago por Sorteos Vendidos",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ImperialTeal,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Sorteos vendidos: ${rotSummary.drawsSoldCount} • Venta total: ${formatMoney(rotSummary.totalSalesAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "Generado por sorteos vendidos: ${formatMoney(rotSummary.totalEarnedByDrawsSold + legacyCredits)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskGreen
                                    )
                                }
                            }
                        } else if (selectedEmp?.roleEnum == UserRole.SELLER) {
                            val sellerAbs = RotatorAssignmentEngine.buildSellerNonWorkedSummary(
                                seller = selectedEmp,
                                shifts = uiState.scopedSellerNonWorkedShifts
                            )
                            if (sellerAbs.nonWorkedShiftsCount > 0) {
                                Surface(
                                    color = RiskAmberContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            "Turnos No Trabajados (BD RRHH): ${sellerAbs.nonWorkedShiftsCount}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = DeepInkText,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Deducción acumulada en planilla: -${formatMoney(sellerAbs.totalWageDeduction)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskRed,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                        employees.forEach { e ->
                            val boothTag = if (e.roleEnum.isStandardSeller) {
                                val bName = e.assignedBoothName.ifBlank {
                                    uiState.booths.firstOrNull { it.assignedSellerId == e.id }?.name.orEmpty()
                                }
                                " • Puesto: ${bName.ifBlank { "Sin asignar" }}"
                            } else ""
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { empId = e.id }) {
                                RadioButton(selected = empId == e.id, onClick = { empId = e.id })
                                Text("${e.fullName} (${e.roleEnum.labelEs})$boothTag", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = employees.isNotEmpty(),
                    onClick = {
                        val emp = employees.firstOrNull { it.id == empId }
                        if (emp != null) {
                            viewModel.generatePayrollReceipt(emp, period, daysTxt.toIntOrNull() ?: 15)
                            showGeneratePayrollDialog = false
                        }
                    }
                ) { Text("Generar Recibo") }
            },
            dismissButton = { TextButton(onClick = { showGeneratePayrollDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Create Internal Loan (RRHH / Management / Owner / Admin) ---
    if (showRequestLoanDialog) {
        HrNewLoanDialog(
            uiState = uiState,
            viewModel = viewModel,
            actor = actor,
            onDismiss = { showRequestLoanDialog = false },
            onLoanCreated = { result ->
                showRequestLoanDialog = false
                viewingLoanDisbursementReceipt = result
            }
        )
    }

    // --- Dialog: Physical Loan Disbursement Receipt with Dual Signatures (Colaborador + RRHH) ---
    viewingLoanDisbursementReceipt?.let { creationResult ->
        val emp = uiState.users.firstOrNull { it.id == creationResult.loan.employeeId }
        HrLoanDisbursementReceiptDialog(
            loan = creationResult.loan,
            employee = emp,
            hrActorName = actor.fullName,
            hrActorRole = actor.roleEnum.labelEs,
            timeZone = hrTimeZone,
            viewModel = viewModel,
            cajaDebitReport = creationResult.cajaDebitReport,
            onOpenCajaDebitReport = { debitReport ->
                viewingLoanDisbursementReceipt = null
                viewingCajaDebitReport = debitReport
            },
            onDismiss = { viewingLoanDisbursementReceipt = null }
        )
    }

    // --- Dialog: Installment Payment Receipt OR Full Loan Cancellation Certificate ---
    viewingLoanPaymentReceipt?.let { paymentReceipt ->
        HrLoanPaymentOrCancellationReceiptDialog(
            receipt = paymentReceipt,
            timeZone = hrTimeZone,
            viewModel = viewModel,
            onDismiss = { viewingLoanPaymentReceipt = null }
        )
    }

    // --- Dialog: Standalone Transfer from Finanzas de Caja -> Fondo para Préstamos ---
    if (showFundFromCajaDialog) {
        HrTransferCajaToLoanFundDialog(
            cajaBalance = uiState.systemPrefs.capitalBancaBalance,
            loanFundBalance = uiState.systemPrefs.loanFundBalance,
            onDismiss = { showFundFromCajaDialog = false },
            onConfirm = { amount, reason ->
                viewModel.transferCajaToLoanFund(amount = amount, reason = reason) { report ->
                    showFundFromCajaDialog = false
                    viewingCajaDebitReport = report
                }
            }
        )
    }

    // --- Dialog: Printable / PDF Caja Debit Report for Loan Administration ---
    viewingCajaDebitReport?.let { debitReport ->
        HrCajaLoanDebitReportDialog(
            report = debitReport,
            timeZone = hrTimeZone,
            viewModel = viewModel,
            onDismiss = { viewingCajaDebitReport = null }
        )
    }

    // --- Dialog: Printable / PDF Loan Account Statement ---
    viewingLoanStatementTarget?.let { stmtLoan ->
        HrLoanStatementDialog(
            loan = stmtLoan,
            employee = uiState.users.firstOrNull { it.id == stmtLoan.employeeId },
            movements = uiState.scopedHrLoanFundMovements,
            receipts = uiState.scopedPayrollReceipts,
            timeZone = hrTimeZone,
            viewModel = viewModel,
            hrActorName = actor.fullName,
            hrActorRole = actor.roleEnum.labelEs,
            onOpenDisbursementReceipt = { targetLoan ->
                viewingLoanDisbursementReceipt = com.example.data.repository.LoanCreationResult(loan = targetLoan)
            },
            onOpenPaymentReceipt = { receiptData ->
                viewingLoanPaymentReceipt = receiptData
            },
            onDismiss = { viewingLoanStatementTarget = null }
        )
    }

    // --- Dialog: Adjust Pending Loan Terms ---
    editingLoanTarget?.let { targetLoan ->
        val canEditLoan = actor.roleEnum in listOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER) ||
            (actor.roleEnum == UserRole.ADMINISTRATOR && targetLoan.administratorId == actor.id)
        if (canEditLoan) {
            var rateTxt by remember(targetLoan.id) { mutableStateOf(targetLoan.interestRatePct.toString()) }
            var instTxt by remember(targetLoan.id) { mutableStateOf(targetLoan.effectiveDurationPeriods.toString()) }
            AlertDialog(
                onDismissRequest = { editingLoanTarget = null },
                title = { Text("Gestionar Condiciones del Préstamo") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "${targetLoan.employeeName} • Capital: ${formatMoney(targetLoan.principalAmount)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rateTxt,
                                onValueChange = { rateTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Interés (%)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = instTxt,
                                onValueChange = { instTxt = it.filter { c -> c.isDigit() } },
                                label = { Text("Periodos") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.updateLoanTermsByAdmin(
                                loan = targetLoan,
                                interestPct = rateTxt.toDoubleOrNull() ?: targetLoan.interestRatePct,
                                installments = instTxt.toIntOrNull() ?: targetLoan.effectiveDurationPeriods
                            )
                            editingLoanTarget = null
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_edit_loan_terms_btn")
                    ) { Text("Guardar Cambios") }
                },
                dismissButton = { TextButton(onClick = { editingLoanTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
            )
        }
    }

    // --- Dialog: Record Loan Payment / Abono (RRHH / Executive / Owning Admin) ---
    repayLoanTarget?.let { targetLoan ->
        HrRecordLoanPaymentDialog(
            loan = targetLoan,
            onDismiss = { repayLoanTarget = null },
            onConfirm = { kind, capAmt, intAmt, periodLbl, notes ->
                viewModel.recordLoanPayment(
                    loan = targetLoan,
                    paymentKind = kind,
                    capitalAmount = capAmt,
                    interestAmount = intAmt,
                    periodLabel = periodLbl,
                    notes = notes
                ) { paymentReceipt ->
                    repayLoanTarget = null
                    viewingLoanPaymentReceipt = paymentReceipt
                }
            }
        )
    }

    // --- Dialog: Staff Performance Evaluation ---
    if (showEvalDialog) {
        val employees = uiState.scopedUsers.filter { it.roleEnum != UserRole.OWNER }
        var empId by remember { mutableStateOf(employees.firstOrNull()?.id ?: actor.id) }
        var prodTxt by remember { mutableStateOf("92") }
        var puntTxt by remember { mutableStateOf("95") }
        var goalTxt by remember { mutableStateOf("105") }
        var notesTxt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showEvalDialog = false },
            title = { Text("Evaluar Desempeño de Personal") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = prodTxt, onValueChange = { prodTxt = it.filter(Char::isDigit) }, label = { Text("Prod %") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = puntTxt, onValueChange = { puntTxt = it.filter(Char::isDigit) }, label = { Text("Punt %") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = goalTxt, onValueChange = { goalTxt = it.filter(Char::isDigit) }, label = { Text("Meta %") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = notesTxt, onValueChange = { notesTxt = it }, label = { Text("Observaciones / Retroalimentación") })
                    employees.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { empId = e.id }) {
                            RadioButton(selected = empId == e.id, onClick = { empId = e.id })
                            Text("${e.fullName} (${e.roleEnum.labelEs})")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val emp = uiState.scopedUsers.firstOrNull { it.id == empId } ?: actor
                    viewModel.recordPerformanceEvaluation(
                        employee = emp,
                        productivityScore = prodTxt.toIntOrNull() ?: 90,
                        punctualityScore = puntTxt.toIntOrNull() ?: 90,
                        goalAttainmentPct = goalTxt.toIntOrNull() ?: 100,
                        notes = notesTxt
                    )
                    showEvalDialog = false
                }) { Text("Guardar Evaluación") }
            },
            dismissButton = { TextButton(onClick = { showEvalDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Full HR User Profile + Live Earnings / Benefits + Non-Worked Draws ---
    selectedHrUserIdForDetail?.let { uid ->
        val freshUser = uiState.scopedUsers.firstOrNull { it.id == uid }
        if (freshUser != null) {
            HrUserDetailDialog(
                user = freshUser,
                uiState = uiState,
                actor = actor,
                timeZone = hrTimeZone,
                serverNowMillis = hrNowMillis,
                onEditUser = {
                    editingHrUser = freshUser
                },
                onEditDailyWage = {
                    editingDailyWageUser = freshUser
                },
                onEditBenefits = {
                    editingBenefitsUser = freshUser
                },
                onStartLiquidation = {
                    selectedHrUserIdForDetail = null
                    showAdminsDeclaredScreen = false
                    switchSubTab(3)
                    liquidationSubView = 0
                    processingLiquidationUserId = freshUser.id
                },
                onExecutiveDelete = { twoFa ->
                    viewModel.deleteUserByOwner(freshUser, twoFa)
                    selectedHrUserIdForDetail = null
                },
                onDismiss = { selectedHrUserIdForDetail = null }
            )
        } else {
            selectedHrUserIdForDetail = null
        }
    }

    // --- Dialog: Full Edit User (Start Date strictly restricted to Management & Owner) ---
    editingHrUser?.let { target ->
        HrEditUserDialog(
            target = target,
            actor = actor,
            timeZone = hrTimeZone,
            onDismiss = { editingHrUser = null },
            onSave = { fullName, idNum, wa, role, comp, period, commPct, monthly, biweekly, daily, s1, s2, s3, goalBonus, goalTarget, cashLimit, isActive, newStartMillis ->
                viewModel.updateUserByHrOrExecutive(
                    target = target,
                    fullName = fullName,
                    idNumber = idNum,
                    whatsappContact = wa,
                    role = role,
                    compensationType = comp,
                    fixedSalaryPeriod = period,
                    commissionPct = commPct,
                    monthlyFixedSalary = monthly,
                    biweeklyFixedSalary = biweekly,
                    dailyWage = daily,
                    shift1Wage = s1,
                    shift2Wage = s2,
                    shift3Wage = s3,
                    goalBonusAmount = goalBonus,
                    salesGoalTarget = goalTarget,
                    cashHoldingLimit = cashLimit,
                    isActive = isActive,
                    newStartDateMillis = newStartMillis,
                    onSaved = { editingHrUser = null }
                )
            }
        )
    }

    // --- Dialog: Quick Edit Daily Wage (Base 3 Main Daily Draws: Mañana / Tarde / Noche) ---
    editingDailyWageUser?.let { target ->
        HrEditDailyWageDialog(
            target = target,
            onDismiss = { editingDailyWageUser = null },
            onSave = { newDaily, s1, s2, s3 ->
                viewModel.updateUserDailyWageByHr(
                    target = target,
                    newDailyWage = newDaily,
                    customShift1Wage = s1,
                    customShift2Wage = s2,
                    customShift3Wage = s3,
                    onSaved = { editingDailyWageUser = null }
                )
            }
        )
    }

    // --- Dialog: Aguinaldo & Vacaciones Accrued To Date + Settlement & History ---
    editingBenefitsUser?.let { target ->
        val freshTarget = uiState.scopedUsers.firstOrNull { it.id == target.id } ?: target
        HrAguinaldoVacacionesDialog(
            user = freshTarget,
            uiState = uiState,
            actor = actor,
            timeZone = hrTimeZone,
            serverNowMillis = hrNowMillis,
            onSettleBenefits = { benefitType, cutoffDateKey, avgMonthly, avgDaily, agAmount, vacAmount, notes ->
                viewModel.settleAguinaldoOrVacaciones(
                    targetUser = freshTarget,
                    benefitType = benefitType,
                    cutoffDateKey = cutoffDateKey,
                    averageMonthlyPay = avgMonthly,
                    averageDailyPay = avgDaily,
                    aguinaldoAmount = agAmount,
                    vacacionesAmount = vacAmount,
                    notes = notes
                )
            },
            onPrintSettlement = { record ->
                viewModel.printGeneralReport(
                    printContext = context,
                    title = "LIQUIDACION ${record.benefitTypeEnum.labelEs.uppercase()}",
                    subtitle = "${record.userFullName} • ${record.folioNumber}",
                    lines = HrManagementEngine.buildBenefitSettlementReceiptLines(record, hrTimeZone),
                    footer = "RRHH • Emitido por ${actor.fullName}"
                )
            },
            onDismiss = { editingBenefitsUser = null }
        )
    }

    // --- Dialog: Add / Edit Annual Holiday ---
    if (showHolidayFormDialog) {
        HrHolidayFormDialog(
            defaultYear = holidaySelectedYear,
            editingHoliday = editingHoliday,
            onDismiss = {
                showHolidayFormDialog = false
                editingHoliday = null
            },
            onSave = { dateKey, name, multiplier, appliesToFixed, notes ->
                viewModel.saveHrHoliday(
                    existingId = editingHoliday?.id,
                    dateKey = dateKey,
                    name = name,
                    payMultiplier = multiplier,
                    appliesToFixedSalary = appliesToFixed,
                    notes = notes,
                    onSaved = {
                        showHolidayFormDialog = false
                        editingHoliday = null
                    }
                )
            }
        )
    }

    // --- Separate Window: Manage Contract Liquidation Process for Selected User ---
    processingLiquidationUserId?.let { targetUid ->
        val freshTarget = uiState.scopedUsers.firstOrNull { it.id == targetUid && !it.isLiquidated }
        if (freshTarget != null) {
            HrProcessLiquidationDialog(
                user = freshTarget,
                uiState = uiState,
                actor = actor,
                timeZone = hrTimeZone,
                serverNowMillis = hrNowMillis,
                onConfirmLiquidation = { preview, notes ->
                    viewModel.executeContractLiquidation(
                        preview = preview,
                        notes = notes,
                        onLiquidated = { record ->
                            processingLiquidationUserId = null
                            viewingLiquidationInvoice = record
                        }
                    )
                },
                onDismiss = { processingLiquidationUserId = null }
            )
        } else {
            processingLiquidationUserId = null
        }
    }

    // --- Dialog: Printable & Shareable Liquidation Report & Signed Receipt ("Recibido") ---
    viewingLiquidationInvoice?.let { record ->
        HrLiquidationInvoiceDialog(
            record = record,
            timeZone = hrTimeZone,
            onPrintInvoice = { rec ->
                val lines = HrManagementEngine.buildLiquidationInvoiceLines(rec, hrTimeZone)
                viewModel.printGeneralReport(
                    printContext = context,
                    title = "REPORTE DE LIQUIDACION Y RECIBIDO",
                    subtitle = "Folio ${rec.folioNumber} • ${rec.userFullName} • Cédula: ${rec.userIdNumber.ifBlank { "N/D" }}",
                    lines = lines,
                    footer = "Documento oficial de liquidación y recibido conforme RRHH"
                )
            },
            onSharePdfReport = { rec ->
                val lines = HrManagementEngine.buildLiquidationInvoiceLines(rec, hrTimeZone)
                viewModel.shareGeneralReportAsPdf(
                    context = context,
                    title = "REPORTE DE LIQUIDACION Y RECIBIDO",
                    subtitle = "Folio ${rec.folioNumber} • ${rec.userFullName} • Cédula: ${rec.userIdNumber.ifBlank { "N/D" }}",
                    lines = lines,
                    footer = "Documento oficial de liquidación y recibido conforme RRHH",
                    filePrefix = "recibido_${rec.folioNumber}"
                )
            },
            onDismiss = { viewingLiquidationInvoice = null }
        )
    }

    // --- Dialog: Executive-Only Edit Generated Payroll Run ---
    editingPayrollRun?.let { runToEdit ->
        if (isExecutive) {
            HrEditPayrollRunDialog(
                run = runToEdit,
                allSavedRuns = uiState.scopedHrPayrollRuns,
                timeZone = hrTimeZone,
                onConfirm = { startKey, endKey, net, ag, vac, ind, notes ->
                    viewModel.updateHrPayrollRunByExecutive(
                        existingRun = runToEdit,
                        newStartDateKey = startKey,
                        newEndDateKey = endKey,
                        newTotalNetPayable = net,
                        newTotalAguinaldoReserve = ag,
                        newTotalVacacionesReserve = vac,
                        newTotalIndemnizacionReserve = ind,
                        newNotes = notes,
                        onUpdated = { editingPayrollRun = null }
                    )
                },
                onDismiss = { editingPayrollRun = null }
            )
        }
    }

    // --- Dialog: Executive-Only Delete Generated Payroll Run ---
    deletingPayrollRun?.let { runToDelete ->
        if (isExecutive) {
            HrDeletePayrollRunDialog(
                run = runToDelete,
                onConfirm = { reason ->
                    viewModel.deleteHrPayrollRunByExecutive(
                        run = runToDelete,
                        reason = reason,
                        onDeleted = { deletingPayrollRun = null }
                    )
                },
                onDismiss = { deletingPayrollRun = null }
            )
        }
    }

    // --- Dialog: User Payroll Period History & Detail (based on queried payroll date range) ---
    selectedPayrollDetailUserId?.let { targetUid ->
        val targetUser = uiState.scopedUsers.firstOrNull { it.id == targetUid }
        if (targetUser != null) {
            HrPayrollUserDetailDialog(
                user = targetUser,
                startDateKey = batchPayrollStart,
                endDateKey = batchPayrollEnd,
                uiState = uiState,
                timeZone = hrTimeZone,
                serverNowMillis = hrNowMillis,
                onPrintDetail = { detail ->
                    viewModel.printGeneralReport(
                        printContext = context,
                        title = "DETALLE NOMINA • ${detail.user.fullName.uppercase()}",
                        subtitle = "${detail.startDateKey} al ${detail.endDateKey}",
                        lines = HrManagementEngine.buildPayrollUserDetailReportLines(detail, hrTimeZone),
                        footer = "RRHH • Emitido por ${actor.fullName}"
                    )
                },
                onDismiss = { selectedPayrollDetailUserId = null }
            )
        } else {
            selectedPayrollDetailUserId = null
        }
    }
}
