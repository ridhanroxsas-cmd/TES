package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.components.SourcePasswordGateOverlay
import com.example.ui.components.SpreadsheetSyncSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilterScreen
import com.example.ui.screens.LandingScreen
import com.example.ui.screens.LoadingScreen
import com.example.ui.theme.BarcodeViewerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object AppRoutes {
    const val ROUTE_LANDING = "landing"
    const val ROUTE_FILTER = "filter"
    const val ROUTE_DASHBOARD = "dashboard"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BarcodeViewerTheme {
                BarcodeViewerApp()
            }
        }
    }
}

@Composable
fun BarcodeViewerApp(
    viewModel: MainViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showSyncSheet by remember { mutableStateOf(false) }
    var showPasswordPrompt by remember { mutableStateOf(false) }
    var showLoadingPage by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(3000L)
        showLoadingPage = false
    }

    LaunchedEffect(uiState.userNotice) {
        val msg = uiState.userNotice
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotice()
        }
    }

    val showTransientMessage: (String) -> Unit = { msg ->
        coroutineScope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = showLoadingPage,
            animationSpec = tween(durationMillis = 380),
            label = "app_loading_transition"
        ) { isLoading ->
            if (isLoading) {
                LoadingScreen()
            } else {
                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.ROUTE_LANDING
                ) {
            composable(AppRoutes.ROUTE_LANDING) {
                LandingScreen(
                    uiState = uiState,
                    onStartClick = {
                        navController.navigate(AppRoutes.ROUTE_FILTER)
                    },
                    onOpenSyncSettings = {
                        showPasswordPrompt = true
                    }
                )
            }

            composable(AppRoutes.ROUTE_FILTER) {
                FilterScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onSkhChange = viewModel::updateSkhFilter,
                    onMuhChange = viewModel::updateMuhFilter,
                    onCycleChange = viewModel::updateCycleFilter,
                    onVisitDayChange = viewModel::updateVisitDayFilter,
                    onResetFilters = viewModel::resetFilters,
                    onApplyAndOpenDashboard = {
                        navController.navigate(AppRoutes.ROUTE_DASHBOARD)
                    },
                    onOpenSyncSettings = {
                        showPasswordPrompt = true
                    },
                    onShowMessage = showTransientMessage
                )
            }

            composable(AppRoutes.ROUTE_DASHBOARD) {
                DashboardScreen(
                    uiState = uiState,
                    onBackToFilter = { navController.popBackStack() },
                    onSelectTab = viewModel::selectDashboardTab,
                    onSelectOutletAt = viewModel::selectOutletAt,
                    onStepBack = viewModel::stepBack,
                    onStepNext = viewModel::stepNext,
                    onBarcodeFormatChange = viewModel::setBarcodeFormat,
                    onQuickQueryChange = viewModel::updateQuickQuery,
                    onCycleFilterToggle = viewModel::updateCycleFilter,
                    onVisitDayFilterToggle = viewModel::updateVisitDayFilter,
                    onResetFilters = viewModel::resetFilters,
                    onOpenSyncSettings = {
                        showPasswordPrompt = true
                    },
                    onShowMessage = showTransientMessage
                )
            }
        }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        )

        SpreadsheetSyncSheet(
            visible = showSyncSheet,
            syncConfig = uiState.syncConfig,
            syncLogs = uiState.syncLogs,
            isSyncing = uiState.isSyncing,
            countdownSeconds = uiState.countdownSeconds,
            onDismiss = { showSyncSheet = false },
            onConnectGoogleSheet = { url -> viewModel.connectGoogleSheetUrl(url) },
            onImportLocalCsv = { uri -> viewModel.importLocalCsv(uri) },
            onLoadSampleTemplate = { viewModel.loadSampleTemplate() },
            onUpdateAutoSync = { enabled, interval ->
                viewModel.updateAutoSync(enabled, interval)
            },
            onSyncNow = { viewModel.syncNow() }
        )

        SourcePasswordGateOverlay(
            visible = showPasswordPrompt,
            onDismiss = { showPasswordPrompt = false },
            onUnlocked = {
                showPasswordPrompt = false
                showSyncSheet = true
            }
        )
    }
}
