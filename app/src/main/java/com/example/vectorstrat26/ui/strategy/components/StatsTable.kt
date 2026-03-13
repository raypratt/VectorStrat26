package com.example.vectorstrat26.ui.strategy.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vectorstrat26.data.model.Alliance
import com.example.vectorstrat26.data.model.TeamStats

private val RED_BG = Color(0x33FF0000)
private val BLUE_BG = Color(0x330066FF)
private val RED_TOTAL_BG = Color(0x66FF0000)
private val BLUE_TOTAL_BG = Color(0x660066FF)

@Composable
fun StatsTable(
    redTeamStats: List<TeamStats>,
    blueTeamStats: List<TeamStats>,
    expandedTeamStat: Pair<Int, String>?,
    onStatClick: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(4.dp)
    ) {
        // Header row
        HeaderRow()

        // Red alliance teams
        redTeamStats.forEach { stats ->
            TeamRow(
                stats = stats,
                backgroundColor = RED_BG,
                isExpanded = expandedTeamStat?.first == stats.team,
                expandedType = expandedTeamStat?.second,
                onStatClick = { type -> onStatClick(stats.team, type) }
            )
        }

        // Red alliance total
        AllianceTotalRow(
            alliance = "RED",
            stats = redTeamStats,
            backgroundColor = RED_TOTAL_BG
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Blue alliance teams
        blueTeamStats.forEach { stats ->
            TeamRow(
                stats = stats,
                backgroundColor = BLUE_BG,
                isExpanded = expandedTeamStat?.first == stats.team,
                expandedType = expandedTeamStat?.second,
                onStatClick = { type -> onStatClick(stats.team, type) }
            )
        }

        // Blue alliance total
        AllianceTotalRow(
            alliance = "BLUE",
            stats = blueTeamStats,
            backgroundColor = BLUE_TOTAL_BG
        )
    }
}

@Composable
private fun HeaderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        HeaderCell("Team", Modifier.weight(1.2f))
        HeaderCell("Auto", Modifier.weight(0.8f))
        HeaderCell("Tele", Modifier.weight(0.8f))
        HeaderCell("End", Modifier.weight(0.7f))
        HeaderCell("Total", Modifier.weight(0.8f))
        HeaderCell("Supp/M", Modifier.weight(0.8f))
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun TeamRow(
    stats: TeamStats,
    backgroundColor: Color,
    isExpanded: Boolean,
    expandedType: String?,
    onStatClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Team number and name
            Column(modifier = Modifier.weight(1.2f)) {
                Text(
                    text = stats.team.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stats.teamName,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 10.sp
                )
            }

            // Auto EPA (clickable)
            StatCell(
                value = stats.autoEpa,
                modifier = Modifier
                    .weight(0.8f)
                    .clickable { onStatClick("auto") },
                isClickable = true
            )

            // Teleop EPA (clickable)
            StatCell(
                value = stats.teleopEpa,
                modifier = Modifier
                    .weight(0.8f)
                    .clickable { onStatClick("teleop") },
                isClickable = true
            )

            // Endgame EPA (clickable)
            StatCell(
                value = stats.endgameEpa,
                modifier = Modifier
                    .weight(0.7f)
                    .clickable { onStatClick("endgame") },
                isClickable = true
            )

            // Total EPA
            StatCell(
                value = stats.totalEpa,
                modifier = Modifier.weight(0.8f),
                isBold = true
            )

            // Suppression (signed, show — for zero)
            val suppText = if (stats.suppressionPerMatch.isNaN() || stats.suppressionPerMatch == 0.0) "—"
                           else "%+.1f".format(stats.suppressionPerMatch)
            Text(
                text = suppText,
                modifier = Modifier.weight(0.8f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = when {
                    !stats.suppressionPerMatch.isNaN() && stats.suppressionPerMatch > 0.5 -> Color(0xFF2E7D32)
                    !stats.suppressionPerMatch.isNaN() && stats.suppressionPerMatch < -0.5 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        // Expanded details
        AnimatedVisibility(visible = isExpanded) {
            ExpandedStatsPanel(
                stats = stats,
                expandedType = expandedType ?: "auto"
            )
        }
    }
}

@Composable
private fun StatCell(
    value: Double,
    modifier: Modifier,
    isClickable: Boolean = false,
    isBold: Boolean = false
) {
    Text(
        text = "%.1f".format(value),
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        color = if (isClickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun AllianceTotalRow(
    alliance: String,
    stats: List<TeamStats>,
    backgroundColor: Color
) {
    val totalAuto = stats.sumOf { it.autoEpa }
    val totalTeleop = stats.sumOf { it.teleopEpa }
    val totalEndgame = stats.sumOf { it.endgameEpa }
    val totalEpa = stats.sumOf { it.totalEpa }
    val totalSupp = stats.sumOf { if (it.suppressionPerMatch.isNaN()) 0.0 else it.suppressionPerMatch }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$alliance TOTAL",
            modifier = Modifier.weight(1.2f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "%.1f".format(totalAuto),
            modifier = Modifier.weight(0.8f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = "%.1f".format(totalTeleop),
            modifier = Modifier.weight(0.8f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = "%.1f".format(totalEndgame),
            modifier = Modifier.weight(0.7f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = "%.1f".format(totalEpa),
            modifier = Modifier.weight(0.8f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (totalSupp == 0.0) "—" else "%+.1f".format(totalSupp),
            modifier = Modifier.weight(0.8f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = when {
                totalSupp > 0.5 -> Color(0xFF2E7D32)
                totalSupp < -0.5 -> Color(0xFFC62828)
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun ExpandedStatsPanel(
    stats: TeamStats,
    expandedType: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            val title = when (expandedType) {
                "auto" -> "Autonomous Details"
                "endgame" -> "Endgame Details"
                else -> "Teleop Details"
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            when (expandedType) {
                "auto" -> {
                    DetailRow("Points per Shot (Auto)", "%.2f".format(stats.autoPointsPerShot))
                    DetailRow("Points per Load (Auto)", "%.2f".format(stats.autoPointsPerLoad))
                    DetailRow("Climb Success Rate", "%.0f%%".format(stats.autoClimbSuccessRate * 100))
                    if (stats.reliabilityScore > 0) {
                        DetailRow("Reliability Score", "%.0f%%".format(stats.reliabilityScore * 100))
                    }
                }
                "endgame" -> {
                    if (stats.climbAttempts == 0) {
                        Text(
                            text = "No endgame scouting data",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        DetailRow("Attempts", stats.climbAttempts.toString())
                        DetailRow("L3", "%.0f%%".format(stats.climbL3Pct * 100))
                        DetailRow("L2", "%.0f%%".format(stats.climbL2Pct * 100))
                        DetailRow("L1", "%.0f%%".format(stats.climbL1Pct * 100))
                        DetailRow("Fail", "%.0f%%".format(stats.climbFailPct * 100))
                        if (stats.avgClimbTimeSec > 0) {
                            DetailRow("Avg Climb Time", "%.1fs".format(stats.avgClimbTimeSec))
                        }
                    }
                }
                else -> {
                    DetailRow("Points per Shot (Teleop)", "%.2f".format(stats.teleopPointsPerShot))
                    DetailRow("Points per Load (Teleop)", "%.2f".format(stats.teleopPointsPerLoad))
                    if (stats.reliabilityScore > 0) {
                        DetailRow("Reliability Score", "%.0f%%".format(stats.reliabilityScore * 100))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}
