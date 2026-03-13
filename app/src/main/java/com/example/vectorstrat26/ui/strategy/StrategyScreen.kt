package com.example.vectorstrat26.ui.strategy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.vectorstrat26.data.model.TeamStats
import com.example.vectorstrat26.data.api.TbaEvent
import com.example.vectorstrat26.data.api.TbaMatch
import com.example.vectorstrat26.data.api.TbaTeam
import com.example.vectorstrat26.data.model.EventTeamStat
import com.example.vectorstrat26.data.model.HeatmapLayer
import com.example.vectorstrat26.data.model.HeatmapPhase
import com.example.vectorstrat26.data.model.HeatmapScope
import com.example.vectorstrat26.data.model.TeamReportViewMode
import com.example.vectorstrat26.ui.StrategyState
import com.example.vectorstrat26.ui.heatmap.HeatmapScreen
import com.example.vectorstrat26.ui.stats.StatsScreen
import com.example.vectorstrat26.ui.teamreport.TeamReportScreen
import com.example.vectorstrat26.ui.picklist.PickListScreen
import com.example.vectorstrat26.ui.strategy.components.FieldCanvas
import com.example.vectorstrat26.ui.strategy.components.StatsTable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrategyScreen(
    state: StrategyState,
    onEventSelect: (TbaEvent) -> Unit,
    onFocusTeamSelect: (TbaTeam) -> Unit,
    onMatchSelect: (TbaMatch) -> Unit,
    onRobotPositionChange: (Int, Float, Float) -> Unit,
    onAddStroke: (com.example.vectorstrat26.data.model.DrawingStroke) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSavePdf: () -> Unit,
    onStatClick: (Int, String) -> Unit,
    focusTeamMatches: List<TbaMatch>,
    onSetTab: (Int) -> Unit,
    onToggleHeatmapAlliance: () -> Unit,
    onToggleHeatmapTeam: (Int) -> Unit,
    onToggleHeatmapLayer: (HeatmapLayer) -> Unit,
    onSetHeatmapPhase: (HeatmapPhase) -> Unit,
    onSetHeatmapScope: (HeatmapScope) -> Unit,
    onSaveStatsPdf: (List<EventTeamStat>, String, Boolean) -> Unit,
    onSelectReportTeam: (TbaTeam) -> Unit,
    onSetReportViewMode: (TeamReportViewMode) -> Unit,
    onSetReportScope: (HeatmapScope) -> Unit,
    onToggleReportLayer: (HeatmapLayer) -> Unit,
    onSetReportPhase: (HeatmapPhase) -> Unit,
    onToggleReportAlliance: () -> Unit,
    onRefreshSchedule: () -> Unit
) {
    var eventDropdownExpanded by remember { mutableStateOf(false) }
    var teamDropdownExpanded by remember { mutableStateOf(false) }
    var matchDropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top bar with dropdowns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Event dropdown
            ExposedDropdownMenuBox(
                expanded = eventDropdownExpanded,
                onExpandedChange = { eventDropdownExpanded = it },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = state.selectedEvent?.let { formatEventLabel(it.name, it.start_date) } ?: "Select Event",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Event") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = eventDropdownExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true
                )
                ExposedDropdownMenu(
                    expanded = eventDropdownExpanded,
                    onDismissRequest = { eventDropdownExpanded = false }
                ) {
                    state.events.forEach { event ->
                        DropdownMenuItem(
                            text = { Text(formatEventLabel(event.name, event.start_date), maxLines = 1) },
                            onClick = {
                                onEventSelect(event)
                                eventDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // Focus Team dropdown
            ExposedDropdownMenuBox(
                expanded = teamDropdownExpanded,
                onExpandedChange = {
                    if (state.teams.isNotEmpty()) teamDropdownExpanded = it
                },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = state.focusTeam?.let { "${it.team_number}" } ?: "Select Team",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Focus Team") },
                    enabled = state.teams.isNotEmpty(),
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = teamDropdownExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true
                )
                ExposedDropdownMenu(
                    expanded = teamDropdownExpanded,
                    onDismissRequest = { teamDropdownExpanded = false }
                ) {
                    state.teams.forEach { team ->
                        DropdownMenuItem(
                            text = { Text("${team.team_number} - ${team.nickname ?: ""}") },
                            onClick = {
                                onFocusTeamSelect(team)
                                teamDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // Match dropdown
            ExposedDropdownMenuBox(
                expanded = matchDropdownExpanded,
                onExpandedChange = {
                    if (focusTeamMatches.isNotEmpty()) matchDropdownExpanded = it
                },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = state.selectedMatch?.getDisplayName() ?: "Select Match",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Match") },
                    enabled = focusTeamMatches.isNotEmpty(),
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = matchDropdownExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true
                )
                ExposedDropdownMenu(
                    expanded = matchDropdownExpanded,
                    onDismissRequest = { matchDropdownExpanded = false }
                ) {
                    focusTeamMatches.forEach { match ->
                        DropdownMenuItem(
                            text = { Text(match.getDisplayName()) },
                            onClick = {
                                onMatchSelect(match)
                                matchDropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Data freshness indicator
        state.sheetLastUpdated?.let {
            Text(
                text = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Tab row with refresh button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabRow(
                selectedTabIndex = state.selectedTab,
                modifier = Modifier.weight(1f)
            ) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { onSetTab(0) },
                    text = { Text("Strategy Board") }
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { onSetTab(1) },
                    text = { Text("Heatmap") }
                )
                Tab(
                    selected = state.selectedTab == 2,
                    onClick = { onSetTab(2) },
                    text = { Text("Stats") }
                )
                Tab(
                    selected = state.selectedTab == 3,
                    onClick = { onSetTab(3) },
                    text = { Text("Team Report") }
                )
                Tab(
                    selected = state.selectedTab == 4,
                    onClick = { onSetTab(4) },
                    text = { Text("Pick List") }
                )
            }
            IconButton(
                onClick = onRefreshSchedule,
                enabled = state.selectedEvent != null && !state.isLoadingMatches
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh schedule",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Loading indicator
        if (state.isLoadingEvents || state.isLoadingTeams || state.isLoadingMatches || state.isLoadingStats) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Error display
        state.error?.let { error ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = error,
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        // Main content — all tabs kept in composition to preserve local state
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Tab 0 — Strategy Board
            Box(modifier = if (state.selectedTab == 0) Modifier.fillMaxSize() else Modifier.size(0.dp).clipToBounds()) {
                if (state.selectedMatch != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Field canvas (left side - ~60%)
                        Box(
                            modifier = Modifier
                                .weight(0.6f)
                                .fillMaxHeight()
                        ) {
                            val match = state.selectedMatch!!
                            val focusTeamNum = state.focusTeam?.team_number
                            val focusIsRed = focusTeamNum != null && match.getRedTeams().contains(focusTeamNum)
                            val opponentStats = if (focusIsRed) state.blueTeamStats else state.redTeamStats

                            Column {
                                FieldCanvas(
                                    robotPositions = state.robotPositions,
                                    drawingStrokes = state.drawingStrokes,
                                    currentColor = state.currentDrawingColor,
                                    currentStrokeWidth = state.currentStrokeWidth,
                                    onRobotPositionChange = onRobotPositionChange,
                                    onAddStroke = onAddStroke,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )

                                // Opponent defense stats
                                if (opponentStats.any { it.defenseCount > 0 }) {
                                    DefenseStatsPanel(opponentStats)
                                }

                                // Drawing controls
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(onClick = onUndo) { Text("Undo") }
                                    OutlinedButton(onClick = onClear) { Text("Clear") }
                                    Spacer(modifier = Modifier.weight(1f))
                                    Button(onClick = onSavePdf) { Text("Save PDF") }
                                }
                            }
                        }

                        // Stats table (right side - ~40%)
                        StatsTable(
                            redTeamStats = state.redTeamStats,
                            blueTeamStats = state.blueTeamStats,
                            expandedTeamStat = state.expandedTeamStat,
                            onStatClick = onStatClick,
                            modifier = Modifier
                                .weight(0.4f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    ContentPlaceholder(state)
                }
            }

            // Tab 1 — Heatmap
            Box(modifier = if (state.selectedTab == 1) Modifier.fillMaxSize() else Modifier.size(0.dp).clipToBounds()) {
                HeatmapScreen(
                    state = state,
                    onToggleAlliance = onToggleHeatmapAlliance,
                    onToggleTeam = onToggleHeatmapTeam,
                    onToggleLayer = onToggleHeatmapLayer,
                    onSetPhase = onSetHeatmapPhase,
                    onSetScope = onSetHeatmapScope,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tab 2 — Stats
            Box(modifier = if (state.selectedTab == 2) Modifier.fillMaxSize() else Modifier.size(0.dp).clipToBounds()) {
                StatsScreen(
                    stats = state.eventTeamStats,
                    onSavePdf = onSaveStatsPdf,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tab 3 — Team Report
            Box(modifier = if (state.selectedTab == 3) Modifier.fillMaxSize() else Modifier.size(0.dp).clipToBounds()) {
                TeamReportScreen(
                    state = state,
                    onSelectTeam = onSelectReportTeam,
                    onSetViewMode = onSetReportViewMode,
                    onSetScope = onSetReportScope,
                    onToggleLayer = onToggleReportLayer,
                    onSetPhase = onSetReportPhase,
                    onToggleAlliance = onToggleReportAlliance,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tab 4 — Pick List
            Box(modifier = if (state.selectedTab == 4) Modifier.fillMaxSize() else Modifier.size(0.dp).clipToBounds()) {
                PickListScreen(
                    stats = state.eventTeamStats,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun DefenseStatsPanel(opponentStats: List<TeamStats>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
    ) {
        Text(
            text = "Opponent Defense",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        // Header
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("Team",        modifier = Modifier.weight(1.2f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Defense",     modifier = Modifier.weight(0.9f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Pin",         modifier = Modifier.weight(0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Alt.Shot",    modifier = Modifier.weight(0.9f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Block",       modifier = Modifier.weight(0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        opponentStats.forEach { stats ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stats.team.toString(), modifier = Modifier.weight(1.2f), fontSize = 10.sp, textAlign = TextAlign.Center)
                Text(stats.defenseCount.toString(),     modifier = Modifier.weight(0.9f), fontSize = 10.sp, textAlign = TextAlign.Center)
                Text(stats.pinCount.toString(),         modifier = Modifier.weight(0.7f), fontSize = 10.sp, textAlign = TextAlign.Center)
                Text(stats.alteredShotCount.toString(), modifier = Modifier.weight(0.9f), fontSize = 10.sp, textAlign = TextAlign.Center)
                Text(stats.blockCount.toString(),       modifier = Modifier.weight(0.7f), fontSize = 10.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

private val tbaDateParser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
private val eventDateFormatter = SimpleDateFormat("MMM d", Locale.US)

private fun formatEventLabel(name: String, startDate: String?): String {
    var clean = name
    if (clean.startsWith("FIM District ", ignoreCase = true))
        clean = clean.substring("FIM District ".length)
    val idx = clean.indexOf("presented by", ignoreCase = true)
    if (idx >= 0) clean = clean.substring(0, idx).trim()
    val dateStr = startDate?.let {
        try { eventDateFormatter.format(tbaDateParser.parse(it)!!) } catch (_: Exception) { null }
    }
    return if (dateStr != null) "$clean - $dateStr" else clean
}

@Composable
private fun ContentPlaceholder(state: StrategyState) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (state.selectedEvent == null) {
                "Select an event to begin"
            } else if (state.focusTeam == null) {
                "Select your focus team"
            } else {
                "Select a match to view strategy board"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
