package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BarcodeFormatType
import com.example.data.model.OutletRecord
import com.example.ui.DashboardTab
import com.example.ui.MainUiState
import com.example.ui.components.BarcodeViewerCard
import com.example.ui.components.LiveSyncPill
import com.example.ui.components.RealTimeAnalyticsPanel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.BarcodeGenerator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onBackToFilter: () -> Unit,
    onSelectTab: (DashboardTab) -> Unit,
    onSelectOutletAt: (Int, Boolean) -> Unit,
    onStepBack: () -> Unit,
    onStepNext: () -> Unit,
    onBarcodeFormatChange: (BarcodeFormatType) -> Unit,
    onQuickQueryChange: (String) -> Unit,
    onCycleFilterToggle: (String) -> Unit,
    onVisitDayFilterToggle: (String) -> Unit,
    onResetFilters: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var zoomOutlet by remember { mutableStateOf<OutletRecord?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.dashboard_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${uiState.filteredOutlets.size} dari ${uiState.allOutlets.size} outlet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackToFilter,
                        modifier = Modifier.testTag("dashboard_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali ke filter"
                        )
                    }
                },
                actions = {
                    LiveSyncPill(
                        isSyncing = uiState.isSyncing,
                        autoSyncEnabled = uiState.syncConfig.autoSyncEnabled,
                        countdownSeconds = uiState.countdownSeconds,
                        onClick = onOpenSyncSettings,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            val isExpanded = maxWidth >= 840.dp

            if (uiState.filteredOutlets.isEmpty()) {
                EmptyDashboardState(
                    onResetFilters = onResetFilters,
                    onBackToFilter = onBackToFilter,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (isExpanded) {
                // Tablet / Foldable Expanded Split-Pane Layout: Barcode Viewer + Live Analytics & Table
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val active = uiState.currentOutlet
                        if (active != null) {
                            BarcodeViewerCard(
                                outlet = active,
                                currentIndex = uiState.currentIndex,
                                totalCount = uiState.filteredOutlets.size,
                                barcodeFormat = uiState.barcodeFormat,
                                onFormatChange = onBarcodeFormatChange,
                                onStepBack = onStepBack,
                                onStepNext = onStepNext,
                                onZoomQr = { zoomOutlet = active },
                                onShowMessage = onShowMessage
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = uiState.selectedDashboardTab != DashboardTab.ALL_DATA,
                                onClick = { onSelectTab(DashboardTab.ANALYTICS) },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) {
                                Text("Analitik Live")
                            }
                            SegmentedButton(
                                selected = uiState.selectedDashboardTab == DashboardTab.ALL_DATA,
                                onClick = { onSelectTab(DashboardTab.ALL_DATA) },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) {
                                Text("Semua Data (${uiState.filteredOutlets.size})")
                            }
                        }

                        if (uiState.selectedDashboardTab == DashboardTab.ALL_DATA) {
                            AllOutletsDirectory(
                                outlets = uiState.filteredOutlets,
                                activeIndex = uiState.currentIndex,
                                quickQuery = uiState.filter.quickQuery,
                                onQuickQueryChange = onQuickQueryChange,
                                onSelectRow = { idx -> onSelectOutletAt(idx, false) }
                            )
                        } else {
                            Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                RealTimeAnalyticsPanel(
                                    analytics = uiState.analytics,
                                    activeOutlet = uiState.currentOutlet,
                                    selectedVisitDay = uiState.filter.visitDay,
                                    selectedCycle = uiState.filter.cycle,
                                    onSelectVisitDay = onVisitDayFilterToggle,
                                    onSelectCycle = onCycleFilterToggle
                                )
                            }
                        }
                    }
                }
            } else {
                // Handheld / Compact & Medium Layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_mode_tabs")
                        ) {
                            SegmentedButton(
                                selected = uiState.selectedDashboardTab == DashboardTab.VIEWER,
                                onClick = { onSelectTab(DashboardTab.VIEWER) },
                                shape = SegmentedButtonDefaults.itemShape(0, 3),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.QrCode2,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.tab_viewer),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SegmentedButton(
                                selected = uiState.selectedDashboardTab == DashboardTab.ALL_DATA,
                                onClick = { onSelectTab(DashboardTab.ALL_DATA) },
                                shape = SegmentedButtonDefaults.itemShape(1, 3),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.TableRows,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.tab_table),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SegmentedButton(
                                selected = uiState.selectedDashboardTab == DashboardTab.ANALYTICS,
                                onClick = { onSelectTab(DashboardTab.ANALYTICS) },
                                shape = SegmentedButtonDefaults.itemShape(2, 3),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Analytics,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.tab_analytics),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        when (uiState.selectedDashboardTab) {
                            DashboardTab.VIEWER -> {
                                val active = uiState.currentOutlet
                                if (active != null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(bottom = 16.dp)
                                    ) {
                                        BarcodeViewerCard(
                                            outlet = active,
                                            currentIndex = uiState.currentIndex,
                                            totalCount = uiState.filteredOutlets.size,
                                            barcodeFormat = uiState.barcodeFormat,
                                            onFormatChange = onBarcodeFormatChange,
                                            onStepBack = onStepBack,
                                            onStepNext = onStepNext,
                                            onZoomQr = { zoomOutlet = active },
                                            onShowMessage = onShowMessage
                                        )
                                    }
                                }
                            }

                            DashboardTab.ALL_DATA -> {
                                AllOutletsDirectory(
                                    outlets = uiState.filteredOutlets,
                                    activeIndex = uiState.currentIndex,
                                    quickQuery = uiState.filter.quickQuery,
                                    onQuickQueryChange = onQuickQueryChange,
                                    onSelectRow = { idx -> onSelectOutletAt(idx, true) }
                                )
                            }

                            DashboardTab.ANALYTICS -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(bottom = 16.dp)
                                ) {
                                    RealTimeAnalyticsPanel(
                                        analytics = uiState.analytics,
                                        activeOutlet = uiState.currentOutlet,
                                        selectedVisitDay = uiState.filter.visitDay,
                                        selectedCycle = uiState.filter.cycle,
                                        onSelectVisitDay = onVisitDayFilterToggle,
                                        onSelectCycle = onCycleFilterToggle
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // In-window Fullscreen High-Contrast Barcode Zoom Overlay (avoids Popup/Dialog window teardown)
    BackHandler(enabled = zoomOutlet != null) {
        zoomOutlet = null
    }

    AnimatedVisibility(
        visible = zoomOutlet != null,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f)
    ) {
        val target = zoomOutlet
        if (target != null) {
            val zoomedBitmap = remember(target.qrPayload, uiState.barcodeFormat) {
                BarcodeGenerator.generateBitmap(
                    content = target.qrPayload,
                    formatType = uiState.barcodeFormat,
                    sizePx = 960
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { zoomOutlet = null }
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = Color.White,
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = target.outletName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { zoomOutlet = null }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Tutup tampilan penuh",
                                    tint = Color(0xFF0F172A)
                                )
                            }
                        }
                        if (zoomedBitmap != null) {
                            Image(
                                bitmap = zoomedBitmap.asImageBitmap(),
                                contentDescription = "Barcode diperbesar untuk ${target.qrPayload}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp)
                            )
                        }
                        Text(
                            text = target.qrPayload,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        if (target.qrPayload != target.outletCode) {
                            Text(
                                text = target.outletCode,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFF334155)
                            )
                        }
                        Text(
                            text = target.latLong,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllOutletsDirectory(
    outlets: List<OutletRecord>,
    activeIndex: Int,
    quickQuery: String,
    onQuickQueryChange: (String) -> Unit,
    onSelectRow: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = quickQuery,
            onValueChange = onQuickQueryChange,
            placeholder = { Text("Cari nama outlet, kode, atau MUH...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (quickQuery.isNotEmpty()) {
                    IconButton(onClick = { onQuickQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Hapus pencarian"
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("directory_search_input")
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(outlets, key = { idx, item -> "${item.id}_${item.outletCode}_$idx" }) { index, outlet ->
                val isSelected = index == activeIndex
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectRow(index) }
                        .testTag("outlet_row_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFamily,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = outlet.outletName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = outlet.outletCode,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${outlet.muhName} • ${outlet.cycle} • ${outlet.visitDay}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "Lihat QR Code",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDashboardState(
    onResetFilters: () -> Unit,
    onBackToFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.FilterList,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Text(
            text = "Tidak ada data outlet yang cocok",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Ubah kata kunci pencarian atau reset filter untuk melihat seluruh data spreadsheet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onBackToFilter) {
                Text("Ubah Filter")
            }
            OutlinedButton(onClick = onResetFilters) {
                Text("Reset Semua")
            }
        }
    }
}
