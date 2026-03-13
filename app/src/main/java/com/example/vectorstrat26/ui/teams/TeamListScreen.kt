package com.example.vectorstrat26.ui.teams

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vectorstrat26.data.model.TeamData
import com.example.vectorstrat26.ui.MainState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamListScreen(
    state: MainState,
    getTeamData: (Int) -> TeamData,
    onEventSelect: (String) -> Unit,
    onTeamClick: (Int) -> Unit,
    onRefresh: () -> Unit
) {
    var eventDropdownExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Teams") },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.isLoading) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Event selector
            if (state.events.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = eventDropdownExpanded,
                        onExpandedChange = { eventDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = state.selectedEvent ?: "Select Event",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Event") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = eventDropdownExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = eventDropdownExpanded,
                            onDismissRequest = { eventDropdownExpanded = false }
                        ) {
                            state.events.forEach { event ->
                                DropdownMenuItem(
                                    text = { Text(event) },
                                    onClick = {
                                        onEventSelect(event)
                                        eventDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Team count
            Text(
                text = "${state.teams.size} teams",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            // Team list
            if (state.teams.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No teams found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.teams) { team ->
                        TeamCard(
                            teamData = getTeamData(team),
                            onClick = { onTeamClick(team) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TeamCard(
    teamData: TeamData,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Team ${teamData.team}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (teamData.drivetrain != null) {
                    Text(
                        text = "${teamData.drivetrain} | ${teamData.preferredRole ?: "N/A"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${teamData.matchesPlayed} matches",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (teamData.matchesPlayed > 0) {
                    Text(
                        text = "%.1f shoots/match".format(teamData.avgShootsPerMatch),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
