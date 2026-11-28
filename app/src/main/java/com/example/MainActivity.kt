package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.UserRole
import com.example.ui.components.RoleChip
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel

enum class AppSection(val route: String, val label: String, val icon: ImageVector) {
    DASHBOARD("dashboard", "Riesgo", Icons.Default.GridView),
    POS("pos", "POS", Icons.Default.PointOfSale),
    OPERATIONS("operations", "Gestión", Icons.Default.ManageAccounts),
    FINANCE("finance", "Caja", Icons.Default.AccountBalance),
    HR("hr", "RRHH", Icons.Default.Badge),
    AUDIT("audit", "Auditoría", Icons.Default.VerifiedUser)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            Prueba2Theme(
                userRole = uiState.currentUser?.roleEnum,
                isExternalRental = uiState.currentUser?.isExternalRental ?: false,
                sellerThemeKey = uiState.systemPrefs.sellerThemeKey
            ) {
                Prueba2RootApp(uiState = uiState, viewModel = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Prueba2RootApp(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    if (uiState.isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    // 1. First-Run Owner Setup Wizard (auto-locks permanently once Owner exists)
    if (uiState.needsOwnerBootstrap) {
        InitialOwnerSetupScreen(uiState = uiState, viewModel = viewModel)
        return
    }

    // 2. Standard Login Screen
    val user = uiState.currentUser
    if (user == null) {
        LoginScreen(uiState = uiState, viewModel = viewModel)
        return
    }

    // 3. Role-Based Navigation Destinations (POS strictly exclusive to Sellers & Rotators)
    val allowedSections = remember(user.role) {
        when (user.roleEnum) {
            UserRole.SELLER, UserRole.ROTATOR -> listOf(AppSection.POS)
            UserRole.CASHIER -> listOf(AppSection.FINANCE, AppSection.HR)
            UserRole.HR -> listOf(AppSection.HR, AppSection.FINANCE)
            UserRole.ADMINISTRATOR -> listOf(
                AppSection.OPERATIONS,
                AppSection.FINANCE,
                AppSection.HR,
                AppSection.DASHBOARD,
                AppSection.AUDIT
            )
            UserRole.MANAGEMENT, UserRole.OWNER -> listOf(
                AppSection.DASHBOARD,
                AppSection.OPERATIONS,
                AppSection.FINANCE,
                AppSection.HR,
                AppSection.AUDIT
            )
        }
    }

    var currentSection by remember(user.id) { mutableStateOf(allowedSections.first()) }
    if (currentSection !in allowedSections) {
        currentSection = allowedSections.first()
    }

    BackHandler(enabled = currentSection != allowedSections.first()) {
        currentSection = allowedSections.first()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
        val msg = uiState.errorMessage ?: uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearMessages()
        }
    }

    // Detect any touch interaction across the workspace to reset the Inactivity Session Watchdog
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(user.id) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        viewModel.registerUserInteraction()
                    }
                }
            }
    ) {
        val useNavigationRail = maxWidth >= 600.dp
        val mins = uiState.inactivityRemainingSeconds / 60
        val secs = uiState.inactivityRemainingSeconds % 60
        val timerLabel = "%02d:%02d".format(mins, secs)

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = if (user.roleEnum.isStandardSeller) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            topBar = {
                if (!user.roleEnum.isStandardSeller) {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            title = {
                                Column {
                                    Text(
                                        text = uiState.systemPrefs.customBrandName,
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = buildString {
                                            append(user.fullName)
                                            if (user.assignedRaffleName.isNotBlank()) {
                                                append(" • ")
                                                append(user.assignedRaffleName)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            },
                            actions = {
                                RoleChip(role = user.roleEnum, isExternal = user.isExternalRental)
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (uiState.inactivityRemainingSeconds < 60) RiskRedContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        text = timerLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (uiState.inactivityRemainingSeconds < 60) RiskRed else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.logout(timedOut = false) },
                                    modifier = Modifier.testTag("logout_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = "Cerrar sesión"
                                    )
                                }
                            }
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        if (uiState.systemPrefs.globalOperationsPaused) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RiskRed)
                                    .padding(vertical = 6.dp, horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.global_paused_banner),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useNavigationRail && allowedSections.size > 1) {
                    val adminUnreadCount = if (user.roleEnum == UserRole.ADMINISTRATOR) uiState.totalAdminUnreadNotificationsCount else 0
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        allowedSections.forEach { sec ->
                            NavigationBarItem(
                                selected = currentSection == sec,
                                onClick = { currentSection = sec },
                                icon = {
                                    if (sec == AppSection.OPERATIONS && adminUnreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$adminUnreadCount") } }) {
                                            Icon(sec.icon, contentDescription = sec.label)
                                        }
                                    } else {
                                        Icon(sec.icon, contentDescription = sec.label)
                                    }
                                },
                                label = { Text(sec.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${sec.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail && allowedSections.size > 1) {
                    val adminUnreadCount = if (user.roleEnum == UserRole.ADMINISTRATOR) uiState.totalAdminUnreadNotificationsCount else 0
                    NavigationRail {
                        allowedSections.forEach { sec ->
                            NavigationRailItem(
                                selected = currentSection == sec,
                                onClick = { currentSection = sec },
                                icon = {
                                    if (sec == AppSection.OPERATIONS && adminUnreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$adminUnreadCount") } }) {
                                            Icon(sec.icon, contentDescription = sec.label)
                                        }
                                    } else {
                                        Icon(sec.icon, contentDescription = sec.label)
                                    }
                                },
                                label = { Text(sec.label) },
                                modifier = Modifier.testTag("rail_${sec.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (currentSection) {
                        AppSection.DASHBOARD -> DashboardAndRiskScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.POS -> PosSalesScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.OPERATIONS -> OperationsAndUsersScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.FINANCE -> FinanceAndCashierScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.HR -> HrPayrollScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.AUDIT -> AuditAndBrandingScreen(uiState = uiState, viewModel = viewModel)
                    }
                }
            }
        }
    }
}
