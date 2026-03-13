package com.example.vectorstrat26.ui.teamreport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vectorstrat26.data.api.TbaTeam
import com.example.vectorstrat26.data.api.TeamEventEpa
import com.example.vectorstrat26.data.api.TeamMatchEpa
import com.example.vectorstrat26.data.model.ActionDetail
import com.example.vectorstrat26.data.model.HeatmapLayer
import com.example.vectorstrat26.data.model.HeatmapPhase
import com.example.vectorstrat26.data.model.HeatmapScope
import com.example.vectorstrat26.data.model.TeamReportViewMode
import com.example.vectorstrat26.ui.StrategyState
import com.example.vectorstrat26.ui.heatmap.HeatmapCanvas
import com.example.vectorstrat26.ui.heatmap.computeHeatmapCounts
import kotlin.math.sqrt

// ---------------------------------------------------------------------------
// Column definitions for the per-match table
// ---------------------------------------------------------------------------

private data class PmColumnDef(
    val key: String,
    val label: String,
    val width: Dp,
    val align: TextAlign = TextAlign.End,
    val isGraphable: Boolean = true
)

private val PM_COLUMNS = listOf(
    PmColumnDef("Match",   "Match",    58.dp, TextAlign.Center, isGraphable = false),
    PmColumnDef("A.Shots", "A.Shots",  62.dp),
    PmColumnDef("A.EPA",   "A.EPA",    62.dp),
    PmColumnDef("A.Clmb",  "A.Clmb",  62.dp),
    PmColumnDef("T.Shots", "T.Shots",  62.dp),
    PmColumnDef("T.EPA",   "T.EPA",    62.dp),
    PmColumnDef("T.Clmb",  "T.Clmb",  62.dp),
    PmColumnDef("Climb",   "Climb",    58.dp, TextAlign.Center, isGraphable = false),
    PmColumnDef("Defense", "Defense",  62.dp),
    PmColumnDef("Fouls",   "FoulPts",  58.dp),
    PmColumnDef("Incap",   "Incap(s)", 64.dp),
    PmColumnDef("Actions", "Actions",  62.dp),
    PmColumnDef("Tot.EPA", "Tot.EPA",  68.dp),
)

private val PM_GRAPHABLE_COLS = PM_COLUMNS.filter { it.isGraphable }.map { it.key }

/** Color per stat column — used for the primary team's lines. */
private val PM_COL_COLORS = mapOf(
    "A.Shots"  to Color(0xFF42A5F5),
    "A.EPA"    to Color(0xFF1976D2),
    "A.Clmb"   to Color(0xFF26C6DA),
    "T.Shots"  to Color(0xFFEF5350),
    "T.EPA"    to Color(0xFFB71C1C),
    "T.Clmb"   to Color(0xFFFF7043),
    "Defense"  to Color(0xFFAB47BC),
    "Fouls"    to Color(0xFFEC407A),
    "Incap"    to Color(0xFF8D6E63),
    "Actions"  to Color(0xFF66BB6A),
    "Tot.EPA"  to Color(0xFFFFA726),
)

/** One distinct color per comparison team slot. */
private val COMPARE_TEAM_COLORS = listOf(
    Color(0xFFE53935),  // Red
    Color(0xFF43A047),  // Green
    Color(0xFFFF6F00),  // Amber
    Color(0xFF7B1FA2),  // Purple
    Color(0xFF00897B),  // Teal
)

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

/** Compute a single graph column value from match actions + EPA data. */
private fun computeColValue(
    col: String,
    matchActions: List<ActionDetail>,
    matchEpa: TeamMatchEpa?,           // per-match EPA (primary team)
    eventEpa: TeamEventEpa? = null     // event-average EPA (comparison team fallback)
): Double = when (col) {
    "A.Shots" -> matchActions.count { it.phase.equals("AUTON", true) && it.actionType.equals("Shoot", true) }.toDouble()
    "A.EPA"   -> matchEpa?.autoEpa      ?: eventEpa?.autoEpa    ?: 0.0
    "A.Clmb"  -> matchEpa?.autonClimbEpa ?: 0.0
    "T.Shots" -> matchActions.count { it.phase.equals("TELEOP", true) && it.actionType.equals("Shoot", true) }.toDouble()
    "T.EPA"   -> matchEpa?.teleopEpa    ?: eventEpa?.teleopEpa  ?: 0.0
    "T.Clmb"  -> matchEpa?.teleopClimbEpa ?: eventEpa?.endgameEpa ?: 0.0
    "Defense" -> matchActions.count { it.actionType.equals("Defense", true) }.toDouble()
    "Fouls"   -> matchActions.filter { it.actionType.equals("Foul", true) }
                    .sumOf { it.foulType.trim().toIntOrNull() ?: 0 }.toDouble()
    "Incap"   -> matchActions.filter { it.actionType.equals("Damaged", true) }.sumOf { it.durationMs } / 1000.0
    "Actions" -> matchActions.size.toDouble()
    "Tot.EPA" -> matchEpa?.totalEpa     ?: eventEpa?.totalEpa   ?: 0.0
    else      -> 0.0
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamReportScreen(
    state: StrategyState,
    onSelectTeam: (TbaTeam) -> Unit,
    onSetViewMode: (TeamReportViewMode) -> Unit,
    onSetScope: (HeatmapScope) -> Unit,
    onToggleLayer: (HeatmapLayer) -> Unit,
    onSetPhase: (HeatmapPhase) -> Unit,
    onToggleAlliance: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.selectedEvent == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Select an event to begin",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var teamDropdownExpanded by remember { mutableStateOf(false) }

    val scopeActions = remember(
        state.actionDetails, state.reportTeam, state.reportScope, state.selectedEvent.key
    ) {
        val team = state.reportTeam ?: return@remember emptyList()
        var actions = state.actionDetails.filter {
            it.team == team.team_number && it.event == state.selectedEvent.key
        }
        if (state.reportScope == HeatmapScope.LAST_4) {
            val last4 = actions.map { it.match }.distinct().sortedDescending().take(4).toSet()
            actions = actions.filter { it.match in last4 }
        }
        actions
    }

    val matchNums = remember(scopeActions) {
        scopeActions.map { it.match }.distinct().sorted()
    }

    // All scouting actions for this event (all teams), for comparison graph lines
    val allEventActions = remember(state.actionDetails, state.selectedEvent.key) {
        state.actionDetails.filter { it.event == state.selectedEvent.key }
    }

    val zoneCounts = remember(
        state.actionDetails, state.reportTeam, state.reportPhase,
        state.reportScope, state.selectedEvent.key
    ) {
        val team = state.reportTeam ?: return@remember emptyMap()
        computeHeatmapCounts(
            actions = state.actionDetails,
            enabledTeams = setOf(team.team_number),
            phase = state.reportPhase,
            scope = state.reportScope,
            eventKey = state.selectedEvent.key
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExposedDropdownMenuBox(
                expanded = teamDropdownExpanded,
                onExpandedChange = { if (state.teams.isNotEmpty()) teamDropdownExpanded = it },
                modifier = Modifier.width(230.dp)
            ) {
                OutlinedTextField(
                    value = state.reportTeam?.let { "${it.team_number} — ${it.nickname ?: ""}" }
                        ?: "Select Team",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Team") },
                    enabled = state.teams.isNotEmpty(),
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = teamDropdownExpanded)
                    },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    singleLine = true
                )
                ExposedDropdownMenu(
                    expanded = teamDropdownExpanded,
                    onDismissRequest = { teamDropdownExpanded = false }
                ) {
                    state.teams.forEach { team ->
                        DropdownMenuItem(
                            text = { Text("${team.team_number} — ${team.nickname ?: ""}") },
                            onClick = { onSelectTeam(team); teamDropdownExpanded = false }
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = state.reportViewMode == TeamReportViewMode.AVERAGE,
                    onClick = { onSetViewMode(TeamReportViewMode.AVERAGE) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text("Average") }
                )
                SegmentedButton(
                    selected = state.reportViewMode == TeamReportViewMode.PER_MATCH,
                    onClick = { onSetViewMode(TeamReportViewMode.PER_MATCH) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    label = { Text("Per Match") }
                )
            }

            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = state.reportScope == HeatmapScope.EVENT,
                    onClick = { onSetScope(HeatmapScope.EVENT) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text("Event") }
                )
                SegmentedButton(
                    selected = state.reportScope == HeatmapScope.LAST_4,
                    onClick = { onSetScope(HeatmapScope.LAST_4) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    label = { Text("Last 4") }
                )
            }

            Spacer(modifier = Modifier.weight(1f))
        }

        HorizontalDivider()

        if (state.reportTeam == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Select a team to view their report",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val team = state.reportTeam
            val epa = state.epaCache[team.team_number]
            val isPerMatch = state.reportViewMode == TeamReportViewMode.PER_MATCH

            // Both reset when the primary team changes
            var selectedCols    by remember(team.team_number) { mutableStateOf(emptySet<String>()) }
            var compareTeamNums by remember(team.team_number) { mutableStateOf(emptySet<Int>()) }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // ── Left: stats ────────────────────────────────────────────
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "${team.team_number} — ${team.nickname ?: "Team ${team.team_number}"}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    if (!isPerMatch) {
                        AverageStatsPanel(
                            actions = scopeActions,
                            totalEpa = epa?.totalEpa ?: 0.0,
                            autoEpa = epa?.autoEpa ?: 0.0,
                            teleopEpa = epa?.teleopEpa ?: 0.0,
                            endgameEpa = epa?.endgameEpa ?: 0.0,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        key(team.team_number) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                PerMatchStatsPanel(
                                    actions = scopeActions,
                                    matchEpa = state.reportMatchEpa,
                                    matchNums = matchNums,
                                    selectedCols = selectedCols,
                                    onToggleCol = { col -> selectedCols = selectedCols.toggle(col) },
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )
                                HorizontalDivider()
                                MatchLineGraph(
                                    primaryTeamNum = team.team_number,
                                    actions = scopeActions,
                                    matchEpa = state.reportMatchEpa,
                                    matchNums = matchNums,
                                    selectedCols = selectedCols,
                                    compareTeamNums = compareTeamNums,
                                    allEventActions = allEventActions,
                                    epaCache = state.epaCache,
                                    availableTeams = state.teams,
                                    onToggleCompareTeam = { num ->
                                        compareTeamNums = compareTeamNums.toggle(num)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(
                                            when {
                                                selectedCols.isNotEmpty() || compareTeamNums.isNotEmpty() -> 230.dp
                                                else -> 64.dp
                                            }
                                        )
                                )
                            }
                        }
                    }
                }

                // ── Right: heatmap ─────────────────────────────────────────
                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        HeatmapCanvas(
                            zoneCounts = zoneCounts,
                            activeLayers = state.reportLayers,
                            isRedAlliance = state.reportIsRedAlliance,
                            modifier = Modifier
                                .fillMaxWidth(0.97f)
                                .aspectRatio(2146f / 1168f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeatmapLayer.entries.forEach { layer ->
                            FilterChip(
                                selected = layer in state.reportLayers,
                                onClick = { onToggleLayer(layer) },
                                label = {
                                    Text(
                                        when (layer) {
                                            HeatmapLayer.SHOOT -> "Shoot"
                                            HeatmapLayer.LOAD  -> "Load"
                                            HeatmapLayer.FERRY -> "Ferry"
                                        },
                                        maxLines = 1
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        SingleChoiceSegmentedButtonRow {
                            HeatmapPhase.entries.forEachIndexed { i, phase ->
                                SegmentedButton(
                                    selected = state.reportPhase == phase,
                                    onClick = { onSetPhase(phase) },
                                    shape = SegmentedButtonDefaults.itemShape(i, HeatmapPhase.entries.size),
                                    label = {
                                        Text(
                                            when (phase) {
                                                HeatmapPhase.AUTON  -> "Auton"
                                                HeatmapPhase.ALL    -> "All"
                                                HeatmapPhase.TELEOP -> "Teleop"
                                            },
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }

                        SingleChoiceSegmentedButtonRow {
                            SegmentedButton(
                                selected = state.reportIsRedAlliance,
                                onClick = { if (!state.reportIsRedAlliance) onToggleAlliance() },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                label = { Text("Red", maxLines = 1) }
                            )
                            SegmentedButton(
                                selected = !state.reportIsRedAlliance,
                                onClick = { if (state.reportIsRedAlliance) onToggleAlliance() },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                label = { Text("Blue", maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Average stats
// ---------------------------------------------------------------------------

@Composable
private fun AverageStatsPanel(
    actions: List<ActionDetail>,
    totalEpa: Double,
    autoEpa: Double,
    teleopEpa: Double,
    endgameEpa: Double,
    suppressionPerMatch: Double = 0.0,
    modifier: Modifier = Modifier
) {
    val matchCount = actions.map { it.match }.distinct().size
    val m = matchCount.coerceAtLeast(1).toDouble()

    val autonShots = actions.count {
        it.phase.equals("AUTON", ignoreCase = true) && it.actionType.equals("Shoot", ignoreCase = true)
    }
    val teleopShots = actions.count {
        it.phase.equals("TELEOP", ignoreCase = true) && it.actionType.equals("Shoot", ignoreCase = true)
    }

    val autonClimbActions = actions.filter {
        it.phase.equals("AUTON", ignoreCase = true) && it.actionType.equals("Climb", ignoreCase = true)
    }
    val autonClimbAttempts = autonClimbActions.count { it.climbResult.isNotBlank() && it.climbResult != "0" }
    val autonClimbSuccesses = autonClimbActions.count {
        it.climbResult.equals("L1", ignoreCase = true) ||
        it.climbResult.equals("L2", ignoreCase = true) ||
        it.climbResult.equals("L3", ignoreCase = true)
    }

    val teleopClimbActions = actions.filter {
        it.phase.equals("TELEOP", ignoreCase = true) && it.actionType.equals("Climb", ignoreCase = true)
    }
    val teleopClimbAttempts = teleopClimbActions.count { it.climbResult.isNotBlank() && it.climbResult != "0" }
    val teleopClimbSuccesses = teleopClimbActions.count {
        it.climbResult.equals("L1", ignoreCase = true) ||
        it.climbResult.equals("L2", ignoreCase = true) ||
        it.climbResult.equals("L3", ignoreCase = true)
    }

    val defenseCount = actions.count { it.actionType.equals("Defense", ignoreCase = true) }
    val incapMs = actions.filter { it.actionType.equals("Damaged", ignoreCase = true) }.sumOf { it.durationMs }
    val incapPerMatchSec = incapMs / m / 1000.0
    val reliabilityScore = ((160.0 - incapPerMatchSec) / 160.0).coerceIn(0.0, 1.0)

    val actionsByMatch = actions.groupBy { it.match }
    val perMatchCounts = actionsByMatch.values.map { it.size.toDouble() }
    val consistencyScore = if (perMatchCounts.size >= 2) {
        val mean = perMatchCounts.average()
        val variance = perMatchCounts.map { v -> (v - mean) * (v - mean) }.average()
        val stdDev = sqrt(variance)
        val cv = if (mean > 0.0) stdDev / mean else 0.0
        (1.0 - minOf(cv, 1.0)).coerceIn(0.0, 1.0)
    } else 1.0

    val rows = buildList {
        add("Matches Played" to matchCount.toString())
        add("Auton Shots / Match" to "%.1f".format(autonShots / m))
        add("Teleop Shots / Match" to "%.1f".format(teleopShots / m))
        add("Total Shots / Match" to "%.1f".format((autonShots + teleopShots) / m))
        add("T.Climb Successes / Match" to "%.2f".format(teleopClimbSuccesses / m))
        add("Actions / Match" to "%.1f".format(actions.size / m))
        add("Defense / Match" to "%.2f".format(defenseCount / m))
        if (suppressionPerMatch != 0.0)
            add("Suppression / Match" to "%+.1f pts".format(suppressionPerMatch))
        add("Incap / Match (s)" to "%.1f".format(incapPerMatchSec))
        add("Reliability" to "%.0f%%".format(reliabilityScore * 100))
        add("Consistency" to "%.0f%%".format(consistencyScore * 100))
        if (autonClimbAttempts > 0)
            add("Auton Climb %" to "%.0f%%".format(autonClimbSuccesses.toDouble() / autonClimbAttempts * 100))
        if (teleopClimbAttempts > 0)
            add("Teleop Climb %" to "%.0f%%".format(teleopClimbSuccesses.toDouble() / teleopClimbAttempts * 100))
        if (totalEpa != 0.0) {
            add("— EPA (Statbotics) —" to "")
            add("Total EPA / Match" to "%.1f".format(totalEpa))
            add("Auton EPA / Match" to "%.1f".format(autoEpa))
            add("Teleop EPA / Match" to "%.1f".format(teleopEpa))
            add("Endgame EPA / Match" to "%.1f".format(endgameEpa))
        }
    }

    LazyColumn(modifier = modifier) {
        itemsIndexed(rows) { index, (label, value) ->
            val isSection = value.isEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isSection) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                        else if (index % 2 == 0) Modifier
                        else Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    )
                    .padding(horizontal = 8.dp, vertical = if (isSection) 2.dp else 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSection) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSection) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface
                )
                if (value.isNotEmpty()) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (!isSection) HorizontalDivider(thickness = 0.5.dp)
        }
    }
}

// ---------------------------------------------------------------------------
// Per-match stats table
// ---------------------------------------------------------------------------

@Composable
private fun PerMatchStatsPanel(
    actions: List<ActionDetail>,
    matchEpa: Map<Int, TeamMatchEpa>,
    matchNums: List<Int>,
    selectedCols: Set<String>,
    onToggleCol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hScroll = rememberScrollState()

    val perMatchValues: List<Map<String, Double>> = remember(matchNums, actions, matchEpa) {
        matchNums.map { matchNum ->
            val ma = actions.filter { it.match == matchNum }
            val epa = matchEpa[matchNum]
            PM_GRAPHABLE_COLS.associateWith { col -> computeColValue(col, ma, epa) }
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(hScroll)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PmHeader("Match", 58.dp, TextAlign.Center)
            PmClickableHeader("A.Shots", 62.dp, "A.Shots" in selectedCols, PM_COL_COLORS["A.Shots"]) { onToggleCol("A.Shots") }
            PmClickableHeader("A.EPA",   62.dp, "A.EPA"   in selectedCols, PM_COL_COLORS["A.EPA"])   { onToggleCol("A.EPA") }
            PmClickableHeader("A.Clmb",  62.dp, "A.Clmb"  in selectedCols, PM_COL_COLORS["A.Clmb"])  { onToggleCol("A.Clmb") }
            PmClickableHeader("T.Shots", 62.dp, "T.Shots" in selectedCols, PM_COL_COLORS["T.Shots"]) { onToggleCol("T.Shots") }
            PmClickableHeader("T.EPA",   62.dp, "T.EPA"   in selectedCols, PM_COL_COLORS["T.EPA"])   { onToggleCol("T.EPA") }
            PmClickableHeader("T.Clmb",  62.dp, "T.Clmb"  in selectedCols, PM_COL_COLORS["T.Clmb"])  { onToggleCol("T.Clmb") }
            PmHeader("Climb", 58.dp, TextAlign.Center)
            PmClickableHeader("Defense", 62.dp, "Defense" in selectedCols, PM_COL_COLORS["Defense"]) { onToggleCol("Defense") }
            PmClickableHeader("FoulPts", 58.dp, "Fouls"   in selectedCols, PM_COL_COLORS["Fouls"])   { onToggleCol("Fouls") }
            PmClickableHeader("Incap(s)", 64.dp, "Incap"  in selectedCols, PM_COL_COLORS["Incap"])   { onToggleCol("Incap") }
            PmClickableHeader("Actions", 62.dp, "Actions" in selectedCols, PM_COL_COLORS["Actions"]) { onToggleCol("Actions") }
            PmClickableHeader("Tot.EPA", 68.dp, "Tot.EPA" in selectedCols, PM_COL_COLORS["Tot.EPA"]) { onToggleCol("Tot.EPA") }
        }
        HorizontalDivider()

        if (matchNums.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No scouting data for this team",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(matchNums) { idx, matchNum ->
                    val matchActions = actions.filter { it.match == matchNum }
                    val vals = perMatchValues[idx]
                    val climbResult = matchActions
                        .filter { it.actionType.equals("Climb", ignoreCase = true) }
                        .maxByOrNull { it.actionNum }
                        ?.let { if (it.climbResult.isBlank() || it.climbResult == "0") "Att." else it.climbResult }
                        ?: "-"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(hScroll)
                            .then(
                                if (idx % 2 == 0) Modifier
                                else Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            )
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PmCell(matchNum.toString(),                              58.dp, TextAlign.Center)
                        PmCell((vals["A.Shots"] ?: 0.0).toInt().toString(),      62.dp)
                        PmCell("%.1f".format(vals["A.EPA"]   ?: 0.0),            62.dp)
                        PmCell("%.1f".format(vals["A.Clmb"]  ?: 0.0),            62.dp)
                        PmCell((vals["T.Shots"] ?: 0.0).toInt().toString(),      62.dp)
                        PmCell("%.1f".format(vals["T.EPA"]   ?: 0.0),            62.dp)
                        PmCell("%.1f".format(vals["T.Clmb"]  ?: 0.0),            62.dp)
                        PmCell(climbResult,                                       58.dp, TextAlign.Center)
                        PmCell((vals["Defense"] ?: 0.0).toInt().toString(),      62.dp)
                        PmCell((vals["Fouls"]   ?: 0.0).toInt().toString(),      58.dp)
                        PmCell("%.1f".format(vals["Incap"]   ?: 0.0),            64.dp)
                        PmCell((vals["Actions"] ?: 0.0).toInt().toString(),      62.dp)
                        PmCell("%.1f".format(vals["Tot.EPA"] ?: 0.0),            68.dp)
                    }
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Match line graph with multi-team overlay
// ---------------------------------------------------------------------------

@Composable
private fun MatchLineGraph(
    primaryTeamNum: Int,
    actions: List<ActionDetail>,
    matchEpa: Map<Int, TeamMatchEpa>,
    matchNums: List<Int>,
    selectedCols: Set<String>,
    compareTeamNums: Set<Int>,
    allEventActions: List<ActionDetail>,
    epaCache: Map<Int, TeamEventEpa>,
    availableTeams: List<TbaTeam>,
    onToggleCompareTeam: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // All teams at event except the primary, sorted by team number
    val comparableTeams = remember(primaryTeamNum, availableTeams) {
        availableTeams.filter { it.team_number != primaryTeamNum }.sortedBy { it.team_number }
    }
    // Teams that have scouting data (for display hint in dropdown)
    val scoutedNums = remember(allEventActions) { allEventActions.map { it.team }.toSet() }

    var compareDropdownOpen by remember { mutableStateOf(false) }
    val maxCompare = COMPARE_TEAM_COLORS.size   // cap at 5

    // Primary team series: per-column, per-match values
    val primaryData: Map<String, List<Double>> = remember(selectedCols, matchNums, actions, matchEpa) {
        PM_GRAPHABLE_COLS.filter { it in selectedCols }.associateWith { col ->
            matchNums.map { matchNum ->
                computeColValue(col, actions.filter { it.match == matchNum }, matchEpa[matchNum])
            }
        }
    }

    // Comparison team series: same columns, per primary-team match numbers
    // EPA columns fall back to event-level average (flat line) when no per-match EPA available
    val compareData: Map<Int, Map<String, List<Double>>> = remember(
        compareTeamNums, selectedCols, matchNums, allEventActions, epaCache
    ) {
        compareTeamNums.associateWith { teamNum ->
            val teamActions = allEventActions.filter { it.team == teamNum }
            val teamEventEpa = epaCache[teamNum]
            PM_GRAPHABLE_COLS.filter { it in selectedCols }.associateWith { col ->
                matchNums.map { matchNum ->
                    computeColValue(col, teamActions.filter { it.match == matchNum }, null, teamEventEpa)
                }
            }
        }
    }

    val textMeasurer    = rememberTextMeasurer()
    val onSurfaceColor  = MaterialTheme.colorScheme.onSurface
    val gridColor       = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor    = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    val outlineColor    = MaterialTheme.colorScheme.outline

    Column(
        modifier = modifier
            .background(surfaceColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        // ── Compare team selector ──────────────────────────────────────────
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Dropdown button
            Box {
                OutlinedButton(
                    onClick = { compareDropdownOpen = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text(
                        if (compareTeamNums.isEmpty()) "Compare…"
                        else "Compare (${compareTeamNums.size}/$maxCompare)",
                        fontSize = 9.sp
                    )
                }
                DropdownMenu(
                    expanded = compareDropdownOpen,
                    onDismissRequest = { compareDropdownOpen = false },
                    modifier = Modifier.heightIn(max = 320.dp).width(220.dp)
                ) {
                    comparableTeams.forEach { t ->
                        val selected = t.team_number in compareTeamNums
                        val compareList = compareTeamNums.toList()
                        val colorIdx = compareList.indexOf(t.team_number)
                        val teamColor = if (colorIdx >= 0) COMPARE_TEAM_COLORS[colorIdx] else outlineColor
                        val hasScouting = t.team_number in scoutedNums
                        val canSelect = selected || compareTeamNums.size < maxCompare
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = null,
                                        enabled = canSelect,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = teamColor,
                                            uncheckedColor = if (canSelect) outlineColor else outlineColor.copy(alpha = 0.3f)
                                        ),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            t.team_number.toString(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (canSelect) onSurfaceColor else onSurfaceColor.copy(alpha = 0.38f)
                                        )
                                        if (!t.nickname.isNullOrBlank()) {
                                            Text(
                                                t.nickname,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                color = (if (canSelect) onSurfaceColor else onSurfaceColor.copy(alpha = 0.38f)).copy(alpha = 0.6f)
                                            )
                                        }
                                        if (!hasScouting) {
                                            Text(
                                                "EPA only",
                                                fontSize = 8.sp,
                                                color = outlineColor.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                }
                            },
                            onClick = { if (canSelect || selected) onToggleCompareTeam(t.team_number) },
                            enabled = canSelect || selected
                        )
                    }
                }
            }

            // Selected team color pills (shown inline next to dropdown)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                compareTeamNums.toList().forEachIndexed { idx, teamNum ->
                    val teamColor = COMPARE_TEAM_COLORS[idx % COMPARE_TEAM_COLORS.size]
                    Box(
                        modifier = Modifier
                            .background(teamColor.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                            .border(1.dp, teamColor, RoundedCornerShape(4.dp))
                            .clickable { onToggleCompareTeam(teamNum) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(teamNum.toString(), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = teamColor)
                    }
                }
            }
        }

        // Early exit when nothing to plot
        if (selectedCols.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Tap a column header to plot its trend",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurfaceColor.copy(alpha = 0.45f),
                    textAlign = TextAlign.Center
                )
            }
            return@Column
        }

        HorizontalDivider(thickness = 0.5.dp, modifier = Modifier.padding(vertical = 3.dp))

        // ── Legend ─────────────────────────────────────────────────────────
        // Row 1: stat colors (primary team)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            selectedCols.forEach { col ->
                val color = PM_COL_COLORS[col] ?: Color.Gray
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(Modifier.width(14.dp).height(3.dp).background(color, RoundedCornerShape(2.dp)))
                    Text(col, fontSize = 9.sp, color = onSurfaceColor, maxLines = 1)
                }
            }
        }
        // Row 2: team line styles (shown only when comparison teams active)
        if (compareTeamNums.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Primary = solid
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.width(14.dp).height(3.dp).background(onSurfaceColor.copy(alpha = 0.55f), RoundedCornerShape(2.dp)))
                    Text("$primaryTeamNum (solid)", fontSize = 9.sp, color = onSurfaceColor.copy(alpha = 0.7f))
                }
                // Comparison = dashed, per-team color
                compareTeamNums.toList().forEachIndexed { idx, teamNum ->
                    val teamColor = COMPARE_TEAM_COLORS[idx % COMPARE_TEAM_COLORS.size]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Canvas(modifier = Modifier.width(14.dp).height(8.dp)) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 3f), 0f)
                            drawLine(teamColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                                strokeWidth = 3f, pathEffect = dash)
                        }
                        Text("$teamNum (dashed)", fontSize = 9.sp, color = teamColor)
                    }
                }
            }
        }

        // ── Canvas plot ────────────────────────────────────────────────────
        Canvas(modifier = Modifier.fillMaxSize().padding(top = 2.dp)) {
            val padLeft   = 38f
            val padBottom = 20f
            val padTop    =  4f
            val padRight  =  4f
            val plotW = size.width  - padLeft - padRight
            val plotH = size.height - padBottom - padTop

            if (plotW <= 0f || plotH <= 0f || matchNums.isEmpty()) return@Canvas

            val n = matchNums.size
            val allVals = primaryData.values.flatten() + compareData.values.flatMap { it.values.flatten() }
            val rawMax  = allVals.maxOrNull() ?: 0.0
            val maxVal  = if (rawMax > 0.0) rawMax * 1.1 else 1.0

            fun toX(i: Int): Float =
                padLeft + if (n <= 1) plotW / 2f else i.toFloat() / (n - 1).toFloat() * plotW
            fun toY(v: Double): Float =
                padTop + plotH - (v / maxVal).toFloat().coerceIn(0f, 1f) * plotH

            // Grid lines + y-axis labels
            repeat(4) { gi ->
                val v = maxVal * gi / 3
                val y = toY(v)
                drawLine(gridColor, Offset(padLeft, y), Offset(size.width - padRight, y), strokeWidth = 0.5f)
                val tl = textMeasurer.measure(
                    if (maxVal >= 10.0) "%.0f".format(v) else "%.1f".format(v),
                    TextStyle(fontSize = 7.sp, color = onSurfaceColor.copy(alpha = 0.55f))
                )
                drawText(tl, topLeft = Offset(padLeft - tl.size.width - 2f, y - tl.size.height / 2f))
            }

            // X-axis labels
            matchNums.forEachIndexed { i, num ->
                val tl = textMeasurer.measure(
                    "Q$num",
                    TextStyle(fontSize = 7.sp, color = onSurfaceColor.copy(alpha = 0.55f))
                )
                drawText(tl, topLeft = Offset(toX(i) - tl.size.width / 2f, size.height - padBottom + 2f))
            }

            fun drawSeries(values: List<Double>, color: Color, strokeStyle: Stroke, dotRadius: Float) {
                if (values.isEmpty()) return
                if (values.size >= 2) {
                    val path = Path()
                    values.forEachIndexed { i, v ->
                        val x = toX(i); val y = toY(v)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color, style = strokeStyle)
                }
                values.forEachIndexed { i, v ->
                    val c = Offset(toX(i), toY(v))
                    drawCircle(color,       radius = dotRadius, center = c)
                    drawCircle(Color.White, radius = dotRadius - 2f, center = c)
                }
            }

            val solidStroke = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val dashEffect  = PathEffect.dashPathEffect(floatArrayOf(12f, 5f), 0f)

            // Primary team — solid, column colors
            primaryData.forEach { (col, values) ->
                drawSeries(values, PM_COL_COLORS[col] ?: Color.Gray, solidStroke, 4.5f)
            }

            // Comparison teams — dashed, team color
            compareTeamNums.toList().forEachIndexed { idx, teamNum ->
                val teamColor  = COMPARE_TEAM_COLORS[idx % COMPARE_TEAM_COLORS.size]
                val dashStroke = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashEffect)
                compareData[teamNum]?.forEach { (_, values) ->
                    drawSeries(values, teamColor, dashStroke, 3.5f)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared header / cell helpers
// ---------------------------------------------------------------------------

@Composable
private fun PmHeader(label: String, width: Dp, align: TextAlign = TextAlign.End) {
    Text(
        text = label,
        modifier = Modifier.width(width).padding(horizontal = 4.dp),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = align,
        maxLines = 1,
        color = MaterialTheme.colorScheme.onPrimaryContainer
    )
}

@Composable
private fun PmClickableHeader(
    label: String,
    width: Dp,
    selected: Boolean,
    color: Color?,
    align: TextAlign = TextAlign.End,
    onClick: () -> Unit
) {
    val bgColor = if (selected && color != null) color.copy(alpha = 0.25f) else Color.Transparent
    Box(
        modifier = Modifier
            .width(width)
            .padding(horizontal = 2.dp)
            .background(bgColor, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 1.dp)
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = align,
            maxLines = 1,
            color = if (selected && color != null) color
                    else MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun PmCell(value: String, width: Dp, align: TextAlign = TextAlign.End) {
    Text(
        text = value,
        modifier = Modifier.width(width).padding(horizontal = 4.dp),
        fontSize = 11.sp,
        textAlign = align,
        maxLines = 1
    )
}
