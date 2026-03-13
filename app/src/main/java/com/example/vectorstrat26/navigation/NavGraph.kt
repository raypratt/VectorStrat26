package com.example.vectorstrat26.navigation

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.graphics.createBitmap
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.vectorstrat26.data.model.EventTeamStat
import com.example.vectorstrat26.data.model.HeatmapLayer
import com.example.vectorstrat26.data.model.HeatmapPhase
import com.example.vectorstrat26.data.model.HeatmapScope
import com.example.vectorstrat26.ui.StrategyViewModel
import com.example.vectorstrat26.ui.setup.SetupScreen
import com.example.vectorstrat26.ui.strategy.StrategyScreen

@Composable
fun NavGraph(
    navController: NavHostController,
    strategyViewModel: StrategyViewModel = viewModel()
) {
    val state by strategyViewModel.state.collectAsState()

    NavHost(
        navController = navController,
        startDestination = Screen.Setup.route
    ) {
        composable(Screen.Setup.route) {
            SetupScreen(
                state = state,
                onSheetIdChange = { strategyViewModel.updateSheetId(it) },
                onYearChange = { strategyViewModel.updateYear(it) },
                onLoadEvents = { strategyViewModel.loadEvents() },
                onNavigateToStrategy = {
                    navController.navigate(Screen.Strategy.route) {
                        popUpTo(Screen.Setup.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Strategy.route) {
            val context = LocalContext.current
            val view = LocalView.current
            StrategyScreen(
                state = state,
                onEventSelect = { strategyViewModel.selectEvent(it) },
                onFocusTeamSelect = { strategyViewModel.selectFocusTeam(it) },
                onMatchSelect = { strategyViewModel.selectMatch(it) },
                onRobotPositionChange = { team, x, y ->
                    strategyViewModel.updateRobotPosition(team, x, y)
                },
                onAddStroke = { strategyViewModel.addStroke(it) },
                onUndo = { strategyViewModel.undoLastStroke() },
                onClear = { strategyViewModel.clearDrawing() },
                onSavePdf = {
                    val window = (context as? Activity)?.window
                    if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        // PixelCopy reads from the GPU framebuffer — works with hardware-accelerated Compose
                        val bitmap = createBitmap(view.width, view.height)
                        PixelCopy.request(
                            window,
                            bitmap,
                            { result ->
                                if (result == PixelCopy.SUCCESS) {
                                    strategyViewModel.savePdf(context, bitmap)
                                } else {
                                    Toast.makeText(context, "Screen capture failed ($result)", Toast.LENGTH_SHORT).show()
                                }
                            },
                            Handler(Looper.getMainLooper())
                        )
                    } else {
                        // Fallback: API < 26 (not expected on Tab 9)
                        @Suppress("DEPRECATION")
                        val bitmap = view.drawingCache?.let { Bitmap.createBitmap(it) }
                        if (bitmap == null) {
                            Toast.makeText(context, "Capture not supported on this device", Toast.LENGTH_SHORT).show()
                        } else {
                            strategyViewModel.savePdf(context, bitmap)
                        }
                    }
                },
                onStatClick = { team, type ->
                    strategyViewModel.toggleStatExpansion(team, type)
                },
                focusTeamMatches = strategyViewModel.getMatchesForFocusTeam(),
                onSetTab = { strategyViewModel.setTab(it) },
                onToggleHeatmapAlliance = { strategyViewModel.toggleHeatmapAlliance() },
                onToggleHeatmapTeam = { strategyViewModel.toggleHeatmapTeam(it) },
                onToggleHeatmapLayer = { strategyViewModel.toggleHeatmapLayer(it) },
                onSetHeatmapPhase = { strategyViewModel.setHeatmapPhase(it) },
                onSetHeatmapScope = { strategyViewModel.setHeatmapScope(it) },
                onSaveStatsPdf = { sortedStats, sortColName, ascending ->
                    strategyViewModel.saveStatsPdf(context, sortedStats, sortColName, ascending)
                },
                onSelectReportTeam    = { strategyViewModel.selectReportTeam(it) },
                onSetReportViewMode   = { strategyViewModel.setReportViewMode(it) },
                onSetReportScope      = { strategyViewModel.setReportScope(it) },
                onToggleReportLayer   = { strategyViewModel.toggleReportLayer(it) },
                onSetReportPhase      = { strategyViewModel.setReportPhase(it) },
                onToggleReportAlliance = { strategyViewModel.toggleReportAlliance() },
                onRefreshSchedule = { strategyViewModel.refreshSchedule() }
            )
        }
    }
}
