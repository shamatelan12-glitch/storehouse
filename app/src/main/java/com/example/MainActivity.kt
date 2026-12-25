package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.i18n.appStrings
import com.example.ui.screens.AuditLogDialog
import com.example.ui.screens.DailySummaryDialog
import com.example.ui.screens.FuelScreen
import com.example.ui.screens.PinUnlockDialog
import com.example.ui.screens.ServiceScreen
import com.example.ui.screens.SettingsSecurityDialog
import com.example.ui.screens.TankScreen
import com.example.ui.screens.WarehouseScreen
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RoadFleetTheme
import com.example.ui.theme.SafetyAmber
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusGood
import com.example.ui.theme.SteelOutlineSoft
import com.example.util.ExportUtils
import com.example.util.NotificationHelper

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent {
            val vm: MainViewModel = viewModel()
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            RoadFleetTheme(language = uiState.settings.language) {
                RoadFleetApp(vm = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoadFleetApp(
    vm: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val s = appStrings()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val isSessionUnlocked by vm.isSessionUnlocked.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    var showSummary by remember { mutableStateOf(false) }
    var showAudit by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showPinUnlock by remember { mutableStateOf(false) }
    var pendingSaveDoc by remember { mutableStateOf<UiEvent.SaveDocument?>(null) }

    val saveDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val doc = pendingSaveDoc
        if (uri != null && doc != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(doc.content.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, s.fileSaved(doc.fileName), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, s.fileSaveFailed(e.message ?: ""), Toast.LENGTH_SHORT).show()
            }
        }
        pendingSaveDoc = null
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!content.isNullOrBlank()) {
                    vm.restoreJsonBackup(content)
                }
            } catch (e: Exception) {
                Toast.makeText(context, s.fileReadFailed(e.message ?: ""), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.triggerLocalAlerts()
        } else {
            Toast.makeText(context, s.notifPermDenied, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { ev ->
            when (ev) {
                is UiEvent.Toast -> snackbarHostState.showSnackbar(ev.message)
                is UiEvent.ShareFile -> ExportUtils.shareFile(context, ev.fileName, ev.content, ev.mimeType)
                is UiEvent.SaveDocument -> {
                    pendingSaveDoc = ev
                    saveDocLauncher.launch(ev.fileName)
                }
            }
        }
    }

    // Back handler returns secondary tabs to the main Tank screen
    BackHandler(enabled = selectedTab != MainTab.TANK) {
        vm.selectTab(MainTab.TANK)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column {
                                    Text(
                                        text = s.appName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(StatusGood),
                                        )
                                        Text(
                                            text = s.offlineReady,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            if (uiState.settings.pinLockEnabled) {
                                IconButton(
                                    onClick = {
                                        if (uiState.settings.dailyCloseLocked && !isSessionUnlocked) {
                                            showPinUnlock = true
                                        } else {
                                            vm.toggleDailyCloseLock(!uiState.settings.dailyCloseLocked)
                                        }
                                    },
                                    modifier = Modifier.testTag("topbar_lock_button"),
                                ) {
                                    Icon(
                                        imageVector = if (uiState.settings.dailyCloseLocked && !isSessionUnlocked) {
                                            Icons.Rounded.Lock
                                        } else Icons.Rounded.LockOpen,
                                        contentDescription = s.lockStatusCd,
                                        tint = if (uiState.settings.dailyCloseLocked && !isSessionUnlocked) {
                                            StatusDanger
                                        } else StatusGood,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showSummary = true },
                                modifier = Modifier.testTag("topbar_summary_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = s.actionSummary,
                                    tint = SafetyAmber,
                                )
                            }
                            IconButton(
                                onClick = { showAudit = true },
                                modifier = Modifier.testTag("topbar_audit_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.History,
                                    contentDescription = s.actionAudit,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            IconButton(
                                onClick = { showSettings = true },
                                modifier = Modifier.testTag("topbar_settings_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = s.actionSettings,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        },
                    )
                    HorizontalDivider(color = SteelOutlineSoft)
                }
            },
            bottomBar = {
                if (!isWide) {
                    Column {
                        HorizontalDivider(color = SteelOutlineSoft)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            MainNavItems(
                                selectedTab = selectedTab,
                                overdueCount = uiState.overdueCount,
                                lowStockCount = uiState.lowStockCount,
                            ).forEach { item ->
                                NavigationBarItem(
                                    selected = selectedTab == item.tab,
                                    onClick = { vm.selectTab(item.tab) },
                                    icon = {
                                        if (item.badgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = StatusDanger) {
                                                        Text(item.badgeCount.toString())
                                                    }
                                                },
                                            ) {
                                                Icon(
                                                    if (selectedTab == item.tab) item.selectedIcon else item.icon,
                                                    contentDescription = item.label,
                                                )
                                            }
                                        } else {
                                            Icon(
                                                if (selectedTab == item.tab) item.selectedIcon else item.icon,
                                                contentDescription = item.label,
                                            )
                                        }
                                    },
                                    label = { Text(item.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(item.testTag),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isWide) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        Spacer(Modifier.size(8.dp))
                        MainNavItems(
                            selectedTab = selectedTab,
                            overdueCount = uiState.overdueCount,
                            lowStockCount = uiState.lowStockCount,
                        ).forEach { item ->
                            NavigationRailItem(
                                selected = selectedTab == item.tab,
                                onClick = { vm.selectTab(item.tab) },
                                icon = {
                                    if (item.badgeCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = StatusDanger) {
                                                    Text(item.badgeCount.toString())
                                                }
                                            },
                                        ) {
                                            Icon(
                                                if (selectedTab == item.tab) item.selectedIcon else item.icon,
                                                contentDescription = item.label,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selectedTab == item.tab) item.selectedIcon else item.icon,
                                            contentDescription = item.label,
                                        )
                                    }
                                },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        MainTab.TANK -> TankScreen(
                            uiState = uiState,
                            onSaveReading = vm::saveTankReading,
                            onDeleteReading = vm::deleteTankReading,
                            onSaveReconciliation = vm::saveReconciliation,
                            onDeleteReconciliation = vm::deleteReconciliation,
                            onSaveDimensions = vm::saveTankDimensions,
                            onAddOffset = vm::addCalibrationOffset,
                            onDeleteOffset = vm::deleteCalibrationOffset,
                        )
                        MainTab.FUEL -> FuelScreen(
                            uiState = uiState,
                            onSaveFuelLog = vm::saveFuelLog,
                            onDeleteFuelLog = vm::deleteFuelLog,
                            onSaveMachine = vm::saveMachine,
                            onDeleteMachine = vm::deleteMachine,
                        )
                        MainTab.SERVICE -> ServiceScreen(
                            uiState = uiState,
                            onCompleteService = vm::completeService,
                        )
                        MainTab.WAREHOUSE -> WarehouseScreen(
                            uiState = uiState,
                            onSaveItem = vm::saveInventoryItem,
                            onDeleteItem = vm::deleteInventoryItem,
                            onStockIn = vm::stockIn,
                            onStockOut = vm::stockOut,
                        )
                    }
                }
            }
        }
    }

    if (showSummary) {
        val text = remember(uiState, uiState.settings.language) { vm.buildDailyShiftSummary() }
        DailySummaryDialog(
            summaryText = text,
            onCopy = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(s.summaryShareTitle, it))
                Toast.makeText(context, s.summaryCopied, Toast.LENGTH_SHORT).show()
            },
            onShare = { ExportUtils.shareText(context, s.summaryShareTitle, it) },
            onDismiss = { showSummary = false },
        )
    }

    if (showAudit) {
        AuditLogDialog(
            logs = uiState.auditLogs,
            onDismiss = { showAudit = false },
        )
    }

    if (showPinUnlock) {
        PinUnlockDialog(
            onVerify = vm::verifyAndUnlock,
            onDismiss = { showPinUnlock = false },
        )
    }

    if (showSettings) {
        SettingsSecurityDialog(
            settings = uiState.settings,
            isSessionUnlocked = isSessionUnlocked,
            onSelectLanguage = vm::setLanguage,
            onSaveOperator = vm::updateOperatorName,
            onSaveThresholds = vm::updateServiceThresholds,
            onToggleReminders = vm::setRemindersEnabled,
            onTriggerAlerts = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !NotificationHelper.hasNotificationPermission(context)
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    vm.triggerLocalAlerts()
                }
            },
            onEnablePin = vm::enablePin,
            onDisablePin = vm::disablePin,
            onToggleDailyLock = vm::toggleDailyCloseLock,
            onRequestUnlock = { showPinUnlock = true },
            onExportCsvSave = { vm.exportCsv(share = false) },
            onExportCsvShare = { vm.exportCsv(share = true) },
            onBackupJsonSave = { vm.exportJsonBackup(share = false) },
            onBackupJsonShare = { vm.exportJsonBackup(share = true) },
            onRestoreJson = { restoreJsonLauncher.launch(arrayOf("application/json", "text/*")) },
            onDismiss = { showSettings = false },
        )
    }
}

private data class NavItemSpec(
    val tab: MainTab,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val badgeCount: Int,
    val testTag: String,
)

@Composable
private fun MainNavItems(
    selectedTab: MainTab,
    overdueCount: Int,
    lowStockCount: Int,
): List<NavItemSpec> {
    val s = appStrings()
    return listOf(
        NavItemSpec(
            tab = MainTab.TANK,
            label = s.navTank,
            icon = Icons.Outlined.WaterDrop,
            selectedIcon = Icons.Rounded.WaterDrop,
            badgeCount = 0,
            testTag = "nav_tab_tank",
        ),
        NavItemSpec(
            tab = MainTab.FUEL,
            label = s.navFuel,
            icon = Icons.Outlined.LocalGasStation,
            selectedIcon = Icons.Rounded.LocalGasStation,
            badgeCount = 0,
            testTag = "nav_tab_fuel",
        ),
        NavItemSpec(
            tab = MainTab.SERVICE,
            label = s.navService,
            icon = Icons.Outlined.Build,
            selectedIcon = Icons.Rounded.Build,
            badgeCount = overdueCount,
            testTag = "nav_tab_service",
        ),
        NavItemSpec(
            tab = MainTab.WAREHOUSE,
            label = s.navWarehouse,
            icon = Icons.Outlined.Inventory2,
            selectedIcon = Icons.Rounded.Inventory2,
            badgeCount = lowStockCount,
            testTag = "nav_tab_warehouse",
        ),
    )
}
