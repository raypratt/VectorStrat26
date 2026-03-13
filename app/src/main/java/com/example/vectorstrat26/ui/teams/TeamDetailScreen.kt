package com.example.vectorstrat26.ui.teams

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vectorstrat26.data.model.TeamData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamDetailScreen(
    teamData: TeamData,
    onBackClick: () -> Unit
) {
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Team ${teamData.team}") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Pit Scout Info
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Pit Scout Data",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (teamData.drivetrain != null) {
                        InfoRow("Drivetrain", teamData.drivetrain)
                        InfoRow("Preferred Role", teamData.preferredRole ?: "N/A")
                        InfoRow("Preferred Path", teamData.preferredPath ?: "N/A")
                    } else {
                        Text(
                            text = "No pit scout data available",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Auto Paths
            if (teamData.autoPaths.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Auto Paths",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        teamData.autoPaths.forEach { path ->
                            Text(
                                text = path.pathName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = path.pathText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                }
            }

            // Match Stats
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Match Statistics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (teamData.matchesPlayed > 0) {
                        InfoRow("Matches Played", teamData.matchesPlayed.toString())
                        InfoRow("Total Shoots", teamData.totalShoots.toString())
                        InfoRow("Avg Shoots/Match", "%.2f".format(teamData.avgShootsPerMatch))
                        InfoRow("Total Loads", teamData.totalLoads.toString())

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Climb",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        InfoRow("Attempts", teamData.climbAttempts.toString())
                        InfoRow("Successes", teamData.climbSuccesses.toString())
                        InfoRow(
                            "Success Rate",
                            if (teamData.climbAttempts > 0)
                                "%.0f%%".format(teamData.climbSuccessRate * 100)
                            else "N/A"
                        )
                    } else {
                        Text(
                            text = "No match data available",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Shoot Locations Breakdown (could expand this)
            if (teamData.matchesPlayed > 0) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Performance Notes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        // Quick assessment
                        val assessment = buildString {
                            if (teamData.avgShootsPerMatch >= 5) {
                                append("High scorer. ")
                            } else if (teamData.avgShootsPerMatch >= 3) {
                                append("Moderate scorer. ")
                            } else if (teamData.avgShootsPerMatch > 0) {
                                append("Low scorer. ")
                            }

                            if (teamData.climbSuccessRate >= 0.8f && teamData.climbAttempts > 0) {
                                append("Reliable climber. ")
                            } else if (teamData.climbAttempts == 0) {
                                append("No climb attempts. ")
                            }

                            if (teamData.preferredRole == "Defense") {
                                append("Defensive robot. ")
                            }
                        }

                        Text(
                            text = assessment.ifEmpty { "Insufficient data for assessment" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
