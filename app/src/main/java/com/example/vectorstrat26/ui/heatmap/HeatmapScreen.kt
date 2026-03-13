package com.example.vectorstrat26.ui.heatmap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.vectorstrat26.data.model.ActionDetail
import com.example.vectorstrat26.data.model.Alliance
import com.example.vectorstrat26.data.model.HeatmapLayer
import com.example.vectorstrat26.data.model.HeatmapPhase
import com.example.vectorstrat26.data.model.HeatmapScope
import com.example.vectorstrat26.ui.StrategyState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeatmapScreen(
    state: StrategyState,
    onToggleAlliance: () -> Unit,
    onToggleTeam: (Int) -> Unit,
    onToggleLayer: (HeatmapLayer) -> Unit,
    onSetPhase: (HeatmapPhase) -> Unit,
    onSetScope: (HeatmapScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val match = state.selectedMatch
    if (match == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a match to view heatmap",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    // Determine which teams are currently shown and their alliance
    val focusTeamNum = state.focusTeam?.team_number
    val focusIsRed = focusTeamNum != null && match.getRedTeams().contains(focusTeamNum)
    val isRedAlliance = if (state.heatmapShowOpponent) !focusIsRed else focusIsRed
    val allTeamsForAlliance = if (isRedAlliance) match.getRedTeams() else match.getBlueTeams()

    // Compute zone counts from cached action details whenever filters change
    val zoneCounts = remember(
        state.actionDetails,
        state.heatmapEnabledTeams,
        state.heatmapPhase,
        state.heatmapScope,
        state.selectedEvent?.key
    ) {
        computeHeatmapCounts(
            actions = state.actionDetails,
            enabledTeams = state.heatmapEnabledTeams,
            phase = state.heatmapPhase,
            scope = state.heatmapScope,
            eventKey = state.selectedEvent?.key
        )
    }

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Field: fills remaining width, height set by aspect ratio (2146×1168), centered
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            HeatmapCanvas(
                zoneCounts = zoneCounts,
                activeLayers = state.heatmapLayers,
                isRedAlliance = isRedAlliance,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(2146f / 1168f)
            )
        }

        // Controls panel: fixed width on the right, scrollable
        Column(
            modifier = Modifier
                .width(260.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Alliance toggle
            ControlSection(title = "Alliance") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.heatmapShowOpponent,
                        onClick = { if (!state.heatmapShowOpponent) onToggleAlliance() },
                        label = { Text("Opponents", maxLines = 1) }
                    )
                    FilterChip(
                        selected = !state.heatmapShowOpponent,
                        onClick = { if (state.heatmapShowOpponent) onToggleAlliance() },
                        label = { Text("Ours", maxLines = 1) }
                    )
                }
            }

            // Team toggles
            ControlSection(title = "Teams") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allTeamsForAlliance.forEach { team ->
                        FilterChip(
                            selected = team in state.heatmapEnabledTeams,
                            onClick = { onToggleTeam(team) },
                            label = { Text(team.toString(), maxLines = 1) }
                        )
                    }
                }
            }

            // Layer toggles
            ControlSection(title = "Layers") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeatmapLayer.entries.forEach { layer ->
                        FilterChip(
                            selected = layer in state.heatmapLayers,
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
                }
            }

            // Phase segmented buttons
            ControlSection(title = "Phase") {
                SingleChoiceSegmentedButtonRow {
                    HeatmapPhase.entries.forEachIndexed { index, phase ->
                        SegmentedButton(
                            selected = state.heatmapPhase == phase,
                            onClick = { onSetPhase(phase) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = HeatmapPhase.entries.size
                            ),
                            label = {
                                Text(
                                    when (phase) {
                                        HeatmapPhase.AUTON -> "Auton"
                                        HeatmapPhase.ALL   -> "All"
                                        HeatmapPhase.TELEOP -> "Teleop"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            // Scope segmented buttons
            ControlSection(title = "Scope") {
                SingleChoiceSegmentedButtonRow {
                    HeatmapScope.entries.forEachIndexed { index, scope ->
                        SegmentedButton(
                            selected = state.heatmapScope == scope,
                            onClick = { onSetScope(scope) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = HeatmapScope.entries.size
                            ),
                            label = {
                                Text(
                                    when (scope) {
                                        HeatmapScope.EVENT  -> "Event"
                                        HeatmapScope.LAST_4 -> "Last 4"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            // Summary counts per zone
            val activeCounts = state.heatmapLayers.flatMap { layer ->
                (zoneCounts[layer] ?: emptyMap()).entries.map { (zone, count) ->
                    "${layerShortName(layer)} $zone" to count
                }
            }.sortedByDescending { it.second }

            if (activeCounts.isNotEmpty()) {
                ControlSection(title = "Zone Counts") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        activeCounts.take(10).forEach { (label, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, style = MaterialTheme.typography.bodySmall)
                                Text(count.toString(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // Color legend
            ControlSection(title = "Legend") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Gradient bar: green → yellow → red
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                    ) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0f, 1f, 0f, 0.35f),
                                    Color(1f, 1f, 0f, 0.50f),
                                    Color(1f, 0f, 0f, 0.80f)
                                )
                            ),
                            topLeft = Offset.Zero,
                            size = size
                        )
                    }
                    // Labels below the bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Low", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Mid", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("High", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = "No color = zone not used",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

private fun layerShortName(layer: HeatmapLayer) = when (layer) {
    HeatmapLayer.SHOOT -> "S"
    HeatmapLayer.LOAD  -> "L"
    HeatmapLayer.FERRY -> "F"
}

// ---------------------------------------------------------------------------
// Pure function: compute zone counts from raw action details
// ---------------------------------------------------------------------------

fun computeHeatmapCounts(
    actions: List<ActionDetail>,
    enabledTeams: Set<Int>,
    phase: HeatmapPhase,
    scope: HeatmapScope,
    eventKey: String? = null
): Map<HeatmapLayer, Map<String, Int>> {
    if (enabledTeams.isEmpty()) return emptyMap()

    var filtered = actions.filter { action ->
        action.team in enabledTeams &&
        (eventKey == null || action.event == eventKey)
    }

    if (scope == HeatmapScope.LAST_4) {
        val last4 = filtered.map { it.match }.distinct().sortedDescending().take(4).toSet()
        filtered = filtered.filter { it.match in last4 }
    }

    filtered = when (phase) {
        HeatmapPhase.AUTON  -> filtered.filter { it.phase.equals("AUTON",  ignoreCase = true) }
        HeatmapPhase.TELEOP -> filtered.filter { it.phase.equals("TELEOP", ignoreCase = true) }
        HeatmapPhase.ALL    -> filtered
    }

    return mapOf(
        HeatmapLayer.SHOOT to filtered
            .filter { it.actionType.equals("Shoot", ignoreCase = true) && it.shootLocation.isNotEmpty() }
            .groupingBy { it.shootLocation }.eachCount(),
        HeatmapLayer.LOAD to filtered
            .filter { it.actionType.equals("Load", ignoreCase = true) && it.loadLocation.isNotEmpty() }
            .groupingBy { it.loadLocation }.eachCount(),
        HeatmapLayer.FERRY to filtered
            .filter { it.actionType.equals("Ferry", ignoreCase = true) && it.ferryDelivery.isNotEmpty() }
            .groupingBy { it.ferryDelivery }.eachCount()
    )
}
