package com.example.vectorstrat26.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vectorstrat26.data.api.StatboticsApi
import com.example.vectorstrat26.data.api.TbaApi
import com.example.vectorstrat26.data.api.TbaApiException
import com.example.vectorstrat26.data.api.TbaEvent
import com.example.vectorstrat26.data.api.TbaMatch
import com.example.vectorstrat26.data.api.TbaTeam
import com.example.vectorstrat26.data.api.TeamEventEpa
import com.example.vectorstrat26.data.api.TeamMatchEpa
import com.example.vectorstrat26.data.model.ActionDetail
import com.example.vectorstrat26.data.model.Alliance
import com.example.vectorstrat26.data.model.DrawingStroke
import com.example.vectorstrat26.data.model.EventTeamStat
import com.example.vectorstrat26.data.model.HeatmapLayer
import com.example.vectorstrat26.data.model.HeatmapPhase
import com.example.vectorstrat26.data.model.HeatmapScope
import com.example.vectorstrat26.data.model.TeamReportViewMode
import com.example.vectorstrat26.data.model.RobotPosition
import com.example.vectorstrat26.data.model.TeamStats
import com.example.vectorstrat26.data.repository.ScoutingRepository
import com.example.vectorstrat26.utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StrategyState(
    // Setup
    val tbaApiKey: String = Constants.TBA_API_KEY,
    val sheetId: String = Constants.SHEET_ID,
    val currentYear: Int = 2026,

    // Loading states
    val isLoadingEvents: Boolean = false,
    val isLoadingTeams: Boolean = false,
    val isLoadingMatches: Boolean = false,
    val isLoadingStats: Boolean = false,
    val error: String? = null,

    // Cached data
    val events: List<TbaEvent> = emptyList(),
    val teams: List<TbaTeam> = emptyList(),
    val matches: List<TbaMatch> = emptyList(),
    val epaCache: Map<Int, TeamEventEpa> = emptyMap(),

    // Selections
    val selectedEvent: TbaEvent? = null,
    val focusTeam: TbaTeam? = null,
    val selectedMatch: TbaMatch? = null,

    // Match data for display
    val redTeamStats: List<TeamStats> = emptyList(),
    val blueTeamStats: List<TeamStats> = emptyList(),

    // Strategy board
    val robotPositions: List<RobotPosition> = emptyList(),
    val drawingStrokes: List<DrawingStroke> = emptyList(),
    val currentDrawingColor: Int = Color.Yellow.toArgb(),
    val currentStrokeWidth: Float = 8f,

    // Expanded stats (which cell is showing details)
    val expandedTeamStat: Pair<Int, String>? = null,  // (teamNumber, "auto" or "teleop")

    // Tab selection (0 = Strategy Board, 1 = Heatmap)
    val selectedTab: Int = 0,

    // Heatmap filters
    val heatmapShowOpponent: Boolean = true,
    val heatmapEnabledTeams: Set<Int> = emptySet(),
    val heatmapLayers: Set<HeatmapLayer> = setOf(HeatmapLayer.SHOOT),
    val heatmapPhase: HeatmapPhase = HeatmapPhase.ALL,
    val heatmapScope: HeatmapScope = HeatmapScope.EVENT,

    // Raw action details for heatmap computation
    val actionDetails: List<ActionDetail> = emptyList(),

    // All-event stats for the Stats tab
    val eventTeamStats: List<EventTeamStat> = emptyList(),

    // Last sheet refresh info
    val sheetLastUpdated: String? = null,

    // Team Report tab state
    val reportTeam: TbaTeam? = null,
    val reportViewMode: TeamReportViewMode = TeamReportViewMode.AVERAGE,
    val reportScope: HeatmapScope = HeatmapScope.EVENT,
    val reportLayers: Set<HeatmapLayer> = setOf(HeatmapLayer.SHOOT),
    val reportPhase: HeatmapPhase = HeatmapPhase.ALL,
    val reportIsRedAlliance: Boolean = true,
    val reportMatchEpa: Map<Int, TeamMatchEpa> = emptyMap(),

    // Match number at which Statbotics EPA was last refreshed (0 = initial load only)
    val epaRefreshedAtMatch: Int = 0
)

class StrategyViewModel : ViewModel() {
    private val tbaApi by lazy { TbaApi(_state.value.tbaApiKey) }
    private val statboticsApi = StatboticsApi()
    private val scoutingRepository = ScoutingRepository()

    private val _state = MutableStateFlow(StrategyState())
    val state: StateFlow<StrategyState> = _state.asStateFlow()

    fun updateTbaApiKey(key: String) {
        _state.value = _state.value.copy(tbaApiKey = key)
    }

    fun updateSheetId(sheetId: String) {
        _state.value = _state.value.copy(sheetId = sheetId)
    }

    fun updateYear(year: Int) {
        _state.value = _state.value.copy(currentYear = year)
        loadEvents()
    }

    fun loadEvents() {
        if (_state.value.tbaApiKey.isBlank()) {
            _state.value = _state.value.copy(error = "TBA API key required")
            return
        }

        _state.value = _state.value.copy(isLoadingEvents = true, error = null)

        viewModelScope.launch {
            try {
                val tba = TbaApi(_state.value.tbaApiKey)
                val allEvents = tba.getEvents(_state.value.currentYear)

                val events = allEvents
                    .filter { it.district?.abbreviation == "fim" }
                    .sortedBy { it.start_date }

                if (events.isEmpty()) {
                    _state.value = _state.value.copy(
                        isLoadingEvents = false,
                        error = "No FIM events found for ${_state.value.currentYear}."
                    )
                } else {
                    _state.value = _state.value.copy(
                        isLoadingEvents = false,
                        events = events
                    )
                }
            } catch (e: TbaApiException) {
                val msg = when (e.httpCode) {
                    401, 403 -> "TBA API key rejected (${e.httpCode}). Check your key at thebluealliance.com/account."
                    404 -> "Events not found for ${_state.value.currentYear} (404)."
                    else -> "TBA API error: ${e.message}"
                }
                _state.value = _state.value.copy(isLoadingEvents = false, error = msg)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoadingEvents = false,
                    error = "Network error: ${e.message}"
                )
            }
        }
    }

    fun refreshSchedule() {
        val eventKey = _state.value.selectedEvent?.key ?: return
        _state.value = _state.value.copy(isLoadingMatches = true, error = null)
        viewModelScope.launch {
            try {
                val tba = TbaApi(_state.value.tbaApiKey)
                val matches = tba.getEventMatches(eventKey).sortedBy { it.getSortOrder() }
                _state.value = _state.value.copy(
                    isLoadingMatches = false,
                    matches = matches
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoadingMatches = false,
                    error = "Schedule refresh failed: ${e.message}"
                )
            }
        }
    }

    fun selectEvent(event: TbaEvent) {
        _state.value = _state.value.copy(
            selectedEvent = event,
            focusTeam = null,
            selectedMatch = null,
            teams = emptyList(),
            matches = emptyList(),
            epaCache = emptyMap()
        )
        loadEventData(event.key)
    }

    private fun loadEventData(eventKey: String) {
        _state.value = _state.value.copy(isLoadingTeams = true, isLoadingMatches = true)

        viewModelScope.launch {
            val tba = TbaApi(_state.value.tbaApiKey)

            // Load teams
            val teams = tba.getEventTeams(eventKey).sortedBy { it.team_number }
            _state.value = _state.value.copy(
                isLoadingTeams = false,
                teams = teams
            )

            // Load matches
            val matches = tba.getEventMatches(eventKey).sortedBy { it.getSortOrder() }
            _state.value = _state.value.copy(
                isLoadingMatches = false,
                matches = matches
            )

            // Load EPA data for all teams
            loadEpaData(eventKey, teams.map { it.team_number })

            // Load custom scouting data if sheet ID provided
            if (_state.value.sheetId.isNotBlank()) {
                val failed = scoutingRepository.fetchAllData(_state.value.sheetId)
                val actions = scoutingRepository.getAllActionDetails()
                val sheetError = when {
                    failed.isEmpty() -> null
                    else -> "Sheet tab(s) failed: ${failed.joinToString(", ")} — verify Sheet ID and that sheet is shared publicly"
                }
                _state.value = _state.value.copy(
                    actionDetails = actions,
                    error = sheetError
                )
            }

            // Record what match Statbotics was loaded at (use latest scouted match, or 0)
            val initialLatest = scoutingRepository.getAllActionDetails()
                .filter { it.event == eventKey }
                .maxOfOrNull { it.match } ?: 0
            _state.value = _state.value.copy(epaRefreshedAtMatch = initialLatest)

            // Compute stats table for all event teams
            refreshEventStats()
        }
    }

    private suspend fun loadEpaData(eventKey: String, teamNumbers: List<Int>) {
        val epaMap = mutableMapOf<Int, TeamEventEpa>()

        // Try to get event-specific EPA first
        val eventEpas = statboticsApi.getEventTeams(eventKey)
        eventEpas.forEach { epa ->
            epaMap[epa.team] = epa
        }

        // For teams without event EPA, try year EPA
        val year = _state.value.currentYear
        teamNumbers.filter { it !in epaMap }.forEach { team ->
            statboticsApi.getTeamYear(team, year)?.let { epa ->
                epaMap[team] = epa
            }
        }

        _state.value = _state.value.copy(epaCache = epaMap)
    }

    fun selectFocusTeam(team: TbaTeam) {
        _state.value = _state.value.copy(
            focusTeam = team,
            selectedMatch = null
        )
    }

    fun getMatchesForFocusTeam(): List<TbaMatch> {
        val focusTeam = _state.value.focusTeam ?: return emptyList()
        return _state.value.matches.filter { it.hasTeam(focusTeam.team_number) }
    }

    fun selectMatch(match: TbaMatch) {
        val focusTeamNum = _state.value.focusTeam?.team_number
        val focusIsRed = focusTeamNum != null && match.getRedTeams().contains(focusTeamNum)
        val opponentTeams = if (focusIsRed) match.getBlueTeams() else match.getRedTeams()

        // Initialize robot positions
        val redTeams = match.getRedTeams()
        val blueTeams = match.getBlueTeams()
        val positions = mutableListOf<RobotPosition>()
        redTeams.forEachIndexed { index, team ->
            positions.add(RobotPosition(team, Alliance.RED, index + 1, 0.1f, 0.2f + index * 0.25f))
        }
        blueTeams.forEachIndexed { index, team ->
            positions.add(RobotPosition(team, Alliance.BLUE, index + 1, 0.9f, 0.2f + index * 0.25f))
        }

        _state.value = _state.value.copy(
            selectedMatch = match,
            isLoadingStats = true,
            expandedTeamStat = null,
            heatmapShowOpponent = true,
            heatmapEnabledTeams = opponentTeams.toSet(),
            robotPositions = positions,
            drawingStrokes = emptyList()
        )

        viewModelScope.launch {
            // Refresh sheet data on every match change
            if (_state.value.sheetId.isNotBlank()) {
                scoutingRepository.fetchAllData(_state.value.sheetId)
                _state.value = _state.value.copy(
                    actionDetails = scoutingRepository.getAllActionDetails()
                )
            }

            // Re-fetch Statbotics if our scouting is ≥2 matches ahead of our last EPA pull
            val eventKey = _state.value.selectedEvent?.key
            val latestScoutedMatch = _state.value.actionDetails
                .filter { eventKey == null || it.event == eventKey }
                .maxOfOrNull { it.match } ?: 0
            if (latestScoutedMatch - _state.value.epaRefreshedAtMatch >= 1) {
                val teams = _state.value.teams.map { it.team_number }
                if (eventKey != null && teams.isNotEmpty()) {
                    loadEpaData(eventKey, teams)
                    _state.value = _state.value.copy(epaRefreshedAtMatch = latestScoutedMatch)
                }
            }

            // Refresh event-wide stats table
            refreshEventStats()

            // Build team stats with fresh data
            val redStats  = redTeams.mapIndexed  { i, team -> buildTeamStats(team, Alliance.RED,  i + 1) }
            val blueStats = blueTeams.mapIndexed { i, team -> buildTeamStats(team, Alliance.BLUE, i + 1) }

            val timeStr = SimpleDateFormat("h:mm a", Locale.US).format(Date())
            _state.value = _state.value.copy(
                redTeamStats = redStats,
                blueTeamStats = blueStats,
                isLoadingStats = false,
                sheetLastUpdated = "Data updated to ${match.getDisplayName()} at $timeStr"
            )
        }
    }

    private fun refreshEventStats() {
        val teams = _state.value.teams
        val epaCache = _state.value.epaCache
        val actionDetails = _state.value.actionDetails
        val eventKey = _state.value.selectedEvent?.key

        android.util.Log.d("VectorStats", "refreshEventStats: eventKey=$eventKey teams=${teams.size} actionDetails=${actionDetails.size}")
        actionDetails.take(3).forEach { android.util.Log.d("VectorStats", "  sample action: team=${it.team} event='${it.event}' phase=${it.phase} type=${it.actionType} climb=${it.climbResult}") }

        val stats = teams.map { tbaTeam ->
            val team = tbaTeam.team_number
            val epa = epaCache[team]
            val teamActions = actionDetails.filter {
                it.team == team && (eventKey == null || it.event == eventKey)
            }
            if (team == teams.firstOrNull()?.team_number) android.util.Log.d("VectorStats", "  team $team: teamActions=${teamActions.size}")

            val teamData = scoutingRepository.getTeamData(team, eventKey)
            val totalMatches = teamData.matchesPlayed.coerceAtLeast(1)
            val matches = totalMatches.toDouble()

            // Shots (auton + teleop)
            val teleopShots = teamActions.count {
                it.phase.equals("TELEOP", ignoreCase = true) &&
                        it.actionType.equals("Shoot", ignoreCase = true)
            }

            // Auton climb points per match (L1 = 15 pts)
            val autonClimbPts = teamActions
                .filter {
                    it.phase.equals("AUTON", ignoreCase = true) &&
                            it.actionType.equals("Climb", ignoreCase = true) &&
                            it.climbResult.isNotBlank()
                }
                .map { if (it.climbResult.equals("L1", ignoreCase = true)) 15 else 0 }.sum()
            val autonClimbPtsPerMatch = autonClimbPts / matches

            // Teleop climb points per match (L1=10, L2=20, L3=30)
            val teleopClimbPts = teamActions
                .filter {
                    it.phase.equals("ENDGAME", ignoreCase = true) &&
                            it.actionType.equals("Climb", ignoreCase = true) &&
                            it.climbResult.isNotBlank()
                }
                .map { when (it.climbResult.uppercase()) { "L1" -> 10; "L2" -> 20; "L3" -> 30; else -> 0 } }.sum()
            val teleopClimbPtsPerMatch = teleopClimbPts / matches

            // Total incap seconds (sum across all matches, not per-match)
            val totalIncapSec = teamActions
                .filter { it.actionType.equals("Damaged", ignoreCase = true) }
                .sumOf { it.durationMs } / 1000.0

            // % Matches Up = matches with no incap event / total matches
            val matchesWithIncap = teamActions
                .filter { it.actionType.equals("Damaged", ignoreCase = true) }
                .map { it.match }
                .distinct()
                .size
            val pctMatchesUp = (totalMatches - matchesWithIncap).toDouble() / totalMatches

            // Penalty points (raw total) and penalty count
            val foulActions = teamActions.filter { it.actionType.equals("Foul", ignoreCase = true) }
            val totalFoulPoints = foulActions.sumOf { a ->
                a.foulType.trim().toIntOrNull()
                    ?: if (a.foulType.equals("Major", ignoreCase = true)) 15
                    else if (a.foulType.equals("Minor", ignoreCase = true)) 5
                    else 0
            }

            // Cycle average = teleop shots / matches played
            val cycleAvg = teleopShots / matches

            EventTeamStat(
                teamNumber = team,
                teamName = tbaTeam.nickname ?: "Team $team",
                epaPerMatch = epa?.totalEpa ?: 0.0,
                autonEpaPerMatch = epa?.autoEpa ?: 0.0,
                teleopEpaPerMatch = (epa?.teleopEpa ?: 0.0) + (epa?.endgameEpa ?: 0.0),
                autonClimbPtsPerMatch = autonClimbPtsPerMatch,
                teleopClimbPtsPerMatch = teleopClimbPtsPerMatch,
                totalIncapSec = totalIncapSec,
                pctMatchesUp = pctMatchesUp,
                totalFoulPoints = totalFoulPoints,
                penaltyCount = foulActions.size,
                cycleAvg = cycleAvg,
            )
        }

        _state.value = _state.value.copy(eventTeamStats = stats)
    }

    private fun buildTeamStats(team: Int, alliance: Alliance, position: Int): TeamStats {
        val epa = _state.value.epaCache[team]
        val tbaTeam = _state.value.teams.find { it.team_number == team }
        val eventKey = _state.value.selectedEvent?.key

        // Get custom stats from scouting repository (use event key to match sheet data)
        val teamData = scoutingRepository.getTeamData(team, eventKey)

        // Count shots, loads, and defense from ActionDetails
        val teamActions = _state.value.actionDetails.filter {
            it.team == team && (eventKey == null || it.event == eventKey)
        }
        val autoShots   = teamActions.count { it.phase.equals("AUTON",  ignoreCase = true) && it.actionType.equals("Shoot", ignoreCase = true) }
        val autoLoads   = teamActions.count { it.phase.equals("AUTON",  ignoreCase = true) && it.actionType.equals("Load",  ignoreCase = true) }
        val teleopShots = teamActions.count { it.phase.equals("TELEOP", ignoreCase = true) && it.actionType.equals("Shoot", ignoreCase = true) }
        val teleopLoads = teamActions.count { it.phase.equals("TELEOP", ignoreCase = true) && it.actionType.equals("Load",  ignoreCase = true) }
        val defenseActions    = teamActions.filter { it.actionType.equals("Defense", ignoreCase = true) }
        val defenseCount      = defenseActions.size
        val pinCount          = defenseActions.count { it.defenseTypes.contains("Pin",          ignoreCase = true) }
        val alteredShotCount  = defenseActions.count { it.defenseTypes.contains("Altered Shot", ignoreCase = true) }
        val blockCount        = defenseActions.count { it.defenseTypes.contains("Block",        ignoreCase = true) }

        // Points per shot/load = EPA / avg actions per match
        // EPA is already a per-match value, so: EPA * matchesPlayed / totalActions = EPA per action
        val matches = teamData.matchesPlayed.coerceAtLeast(1).toDouble()
        val autoEpa   = epa?.autoEpa   ?: 0.0
        val teleopEpa = epa?.teleopEpa ?: 0.0

        val total = teamData.climbAttempts

        return TeamStats(
            team = team,
            teamName = tbaTeam?.nickname ?: "Team $team",
            alliance = alliance,
            autoEpa = autoEpa,
            teleopEpa = teleopEpa,
            endgameEpa = epa?.endgameEpa ?: 0.0,
            totalEpa = epa?.totalEpa ?: 0.0,
            autoPointsPerShot   = if (autoShots   > 0) autoEpa   * matches / autoShots   else 0.0,
            autoPointsPerLoad   = if (autoLoads   > 0) autoEpa   * matches / autoLoads   else 0.0,
            teleopPointsPerShot = if (teleopShots > 0) teleopEpa * matches / teleopShots else 0.0,
            teleopPointsPerLoad = if (teleopLoads > 0) teleopEpa * matches / teleopLoads else 0.0,
            autoClimbSuccessRate = teamData.climbSuccessRate.toDouble(),
            reliabilityScore = if (teamData.matchesPlayed > 0) 1.0 - (teamData.climbAttempts - teamData.climbSuccesses).toDouble() / teamData.matchesPlayed else 0.0,
            climbAttempts = total,
            climbL1Pct = if (total > 0) teamData.climbL1Count.toDouble() / total else 0.0,
            climbL2Pct = if (total > 0) teamData.climbL2Count.toDouble() / total else 0.0,
            climbL3Pct = if (total > 0) teamData.climbL3Count.toDouble() / total else 0.0,
            climbFailPct = if (total > 0) teamData.climbFailCount.toDouble() / total else 0.0,
            avgClimbTimeSec = teamData.avgClimbTimeMs / 1000.0,
            defenseCount = defenseCount,
            pinCount = pinCount,
            alteredShotCount = alteredShotCount,
            blockCount = blockCount,
            suppressionPerMatch = 0.0
        )
    }

    // Robot position updates
    fun updateRobotPosition(team: Int, x: Float, y: Float) {
        val positions = _state.value.robotPositions.toMutableList()
        val index = positions.indexOfFirst { it.team == team }
        if (index >= 0) {
            positions[index] = positions[index].copy(x = x, y = y)
            _state.value = _state.value.copy(robotPositions = positions)
        }
    }

    // Drawing functions
    fun addStroke(stroke: DrawingStroke) {
        val strokes = _state.value.drawingStrokes + stroke
        _state.value = _state.value.copy(drawingStrokes = strokes)
    }

    fun undoLastStroke() {
        val strokes = _state.value.drawingStrokes
        if (strokes.isNotEmpty()) {
            _state.value = _state.value.copy(drawingStrokes = strokes.dropLast(1))
        }
    }

    fun clearDrawing() {
        _state.value = _state.value.copy(drawingStrokes = emptyList())
    }

    fun setDrawingColor(color: Int) {
        _state.value = _state.value.copy(currentDrawingColor = color)
    }

    fun setStrokeWidth(width: Float) {
        _state.value = _state.value.copy(currentStrokeWidth = width)
    }

    // Stats expansion
    fun toggleStatExpansion(team: Int, statType: String) {
        val current = _state.value.expandedTeamStat
        if (current?.first == team && current.second == statType) {
            _state.value = _state.value.copy(expandedTeamStat = null)
        } else {
            _state.value = _state.value.copy(expandedTeamStat = Pair(team, statType))
        }
    }

    // Tab selection
    fun setTab(tab: Int) {
        _state.value = _state.value.copy(selectedTab = tab)
    }

    // Heatmap: toggle between opponent and own alliance, reset enabled teams
    fun toggleHeatmapAlliance() {
        val newShowOpponent = !_state.value.heatmapShowOpponent
        val match = _state.value.selectedMatch ?: return
        val focusTeamNum = _state.value.focusTeam?.team_number
        val focusIsRed = focusTeamNum != null && match.getRedTeams().contains(focusTeamNum)
        val newTeams = if (newShowOpponent) {
            if (focusIsRed) match.getBlueTeams() else match.getRedTeams()
        } else {
            if (focusIsRed) match.getRedTeams() else match.getBlueTeams()
        }
        _state.value = _state.value.copy(
            heatmapShowOpponent = newShowOpponent,
            heatmapEnabledTeams = newTeams.toSet()
        )
    }

    // Heatmap: toggle a specific team on/off (at least 1 must remain)
    fun toggleHeatmapTeam(team: Int) {
        val current = _state.value.heatmapEnabledTeams
        val updated = if (team in current) {
            if (current.size > 1) current - team else current  // keep at least 1
        } else {
            current + team
        }
        _state.value = _state.value.copy(heatmapEnabledTeams = updated)
    }

    // Heatmap: toggle a layer (at least 1 must remain)
    fun toggleHeatmapLayer(layer: HeatmapLayer) {
        val current = _state.value.heatmapLayers
        val updated = if (layer in current) {
            if (current.size > 1) current - layer else current
        } else {
            current + layer
        }
        _state.value = _state.value.copy(heatmapLayers = updated)
    }

    fun setHeatmapPhase(phase: HeatmapPhase) {
        _state.value = _state.value.copy(heatmapPhase = phase)
    }

    fun setHeatmapScope(scope: HeatmapScope) {
        _state.value = _state.value.copy(heatmapScope = scope)
    }

    // Team Report
    fun selectReportTeam(team: TbaTeam) {
        val matches = _state.value.matches
        val redCount = matches.count { it.getRedTeams().contains(team.team_number) }
        val blueCount = matches.count { it.getBlueTeams().contains(team.team_number) }
        _state.value = _state.value.copy(
            reportTeam = team,
            reportIsRedAlliance = redCount >= blueCount,
            reportMatchEpa = emptyMap()
        )
        val eventKey = _state.value.selectedEvent?.key ?: return
        viewModelScope.launch {
            val matchEpa = statboticsApi.getTeamMatchEpaByEvent(team.team_number, eventKey)
            _state.value = _state.value.copy(reportMatchEpa = matchEpa)
        }
    }

    fun setReportViewMode(mode: TeamReportViewMode) {
        _state.value = _state.value.copy(reportViewMode = mode)
    }

    fun setReportScope(scope: HeatmapScope) {
        _state.value = _state.value.copy(reportScope = scope)
    }

    fun toggleReportLayer(layer: HeatmapLayer) {
        val current = _state.value.reportLayers
        val updated = if (layer in current) {
            if (current.size > 1) current - layer else current
        } else {
            current + layer
        }
        _state.value = _state.value.copy(reportLayers = updated)
    }

    fun setReportPhase(phase: HeatmapPhase) {
        _state.value = _state.value.copy(reportPhase = phase)
    }

    fun toggleReportAlliance() {
        _state.value = _state.value.copy(reportIsRedAlliance = !_state.value.reportIsRedAlliance)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    /**
     * Write a pre-captured screen bitmap to a PDF and save to Downloads.
     * The caller is responsible for capturing the bitmap (via PixelCopy or similar).
     */
    fun savePdf(context: Context, screenBitmap: Bitmap) {
        val state = _state.value
        val matchLabel = state.selectedMatch?.getDisplayName()?.replace("/", "-") ?: "screen"
        val filename = "VectorStrat_${state.selectedEvent?.event_code ?: "event"}_${matchLabel}.pdf"

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pdf = PdfDocument()
                val page = pdf.startPage(
                    PdfDocument.PageInfo.Builder(screenBitmap.width, screenBitmap.height, 1).create()
                )
                page.canvas.drawBitmap(screenBitmap, 0f, 0f, null)
                pdf.finishPage(page)
                screenBitmap.recycle()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, filename)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                    )
                    checkNotNull(uri) { "MediaStore insert returned null" }
                    context.contentResolver.openOutputStream(uri)!!.use { pdf.writeTo(it) }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)

                    withContext(Dispatchers.Main) {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/pdf")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Saved: Downloads/$filename", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                        ?: context.filesDir
                    val file = File(dir, filename)
                    FileOutputStream(file).use { pdf.writeTo(it) }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
                    }
                }

                pdf.close()

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "PDF save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun saveStatsPdf(
        context: Context,
        stats: List<EventTeamStat>,
        sortColName: String,
        ascending: Boolean
    ) {
        if (stats.isEmpty()) {
            Toast.makeText(context, "No stats to export", Toast.LENGTH_SHORT).show()
            return
        }
        val state = _state.value
        val eventDisplayName = cleanEventNameForPdf(state.selectedEvent?.name ?: "All Events")
        val eventCode = state.selectedEvent?.event_code ?: "event"
        val direction = if (ascending) "Asc" else "Desc"
        val safeSortCol = sortColName
            .replace("/", "_").replace(" ", "_").replace("%", "Pct").replace("#", "Num")
        val filename = "${eventCode}_${safeSortCol}_${direction}.pdf"

        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Letter landscape: 792 × 612 pts
                val pageW = 792; val pageH = 612
                val marginH = 30f; val marginTop = 48f
                val headerRowH = 14f; val dataRowH = 12f
                val footerY = pageH - 12f
                val usableW = pageW - marginH * 2

                // Column proportional widths (from screen dp widths) — must match getPdfCellValues order
                val dpWidths = floatArrayOf(56f, 108f, 70f, 70f, 70f, 66f, 66f, 68f, 58f, 64f, 64f, 66f)
                val totalDp = dpWidths.sum()
                val colW = dpWidths.map { it / totalDp * usableW }

                val headers = listOf(
                    "#", "Team",
                    "Total EPA", "Auton EPA", "Teleop EPA",
                    "A.Clmb/M", "T.Clmb/M", "Total Incap", "% Up",
                    "Foul Pts", "Penalties", "Cycles/M"
                )

                val rowsPerPage = ((footerY - marginTop - 2f) / dataRowH).toInt()
                val totalPages = maxOf(1, (stats.size + rowsPerPage - 1) / rowsPerPage)

                // Paint helpers
                fun mkPaint(colorInt: Int, size: Float, bold: Boolean = false) =
                    Paint().apply { color = colorInt; textSize = size; isFakeBoldText = bold; isAntiAlias = true }
                fun mkFill(colorInt: Int) =
                    Paint().apply { color = colorInt; style = Paint.Style.FILL }

                val darkBlue = android.graphics.Color.rgb(13, 71, 161)
                val pTitle  = mkPaint(darkBlue, 11f, bold = true)
                val pSub    = mkPaint(android.graphics.Color.rgb(80, 80, 80), 8f)
                val pHdrBg  = mkFill(darkBlue)
                val pHdrTx  = mkPaint(android.graphics.Color.WHITE, 7f, bold = true)
                val pData   = mkPaint(android.graphics.Color.DKGRAY, 7f)
                val pAlt    = mkFill(android.graphics.Color.rgb(235, 241, 255))
                val pDiv    = Paint().apply {
                    color = android.graphics.Color.rgb(210, 210, 210); strokeWidth = 0.5f
                }
                val pFoot   = mkPaint(android.graphics.Color.rgb(130, 130, 130), 7f)

                val arrow = if (ascending) "↑" else "↓"
                val pdf = PdfDocument()

                for (pageIdx in 0 until totalPages) {
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageIdx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    val canvas = page.canvas

                    // Title
                    val titleText = if (pageIdx == 0)
                        "$eventDisplayName  —  Sort: $sortColName $arrow  (${stats.size} teams)"
                    else
                        "$eventDisplayName  (page ${pageIdx + 1} of $totalPages)"
                    canvas.drawText(titleText, marginH, marginTop - headerRowH - 6f,
                        if (pageIdx == 0) pTitle else pSub)

                    // Header row background + text
                    val hdrTop = marginTop - headerRowH
                    canvas.drawRect(marginH, hdrTop, marginH + usableW, marginTop, pHdrBg)
                    var x = marginH
                    headers.forEachIndexed { i, label ->
                        val w = colW[i]
                        val textX = if (i == 1) x + 2f else x + w - pHdrTx.measureText(label) - 2f
                        canvas.drawText(label, textX, marginTop - 4f, pHdrTx)
                        x += w
                    }

                    // Data rows
                    val startRow = pageIdx * rowsPerPage
                    val endRow = minOf(startRow + rowsPerPage, stats.size)
                    var y = marginTop
                    for (rowIdx in startRow until endRow) {
                        val stat = stats[rowIdx]
                        if (rowIdx % 2 == 1) canvas.drawRect(marginH, y, marginH + usableW, y + dataRowH, pAlt)
                        val values = getPdfCellValues(stat)
                        x = marginH
                        values.forEachIndexed { i, value ->
                            val w = colW[i]
                            val v = if (i == 1) value.take(16) else value
                            val textX = if (i == 1) x + 2f else x + w - pData.measureText(v) - 2f
                            canvas.drawText(v, textX, y + dataRowH - 3f, pData)
                            x += w
                        }
                        canvas.drawLine(marginH, y + dataRowH, marginH + usableW, y + dataRowH, pDiv)
                        y += dataRowH
                    }

                    // Footer
                    canvas.drawText("VectorStrat26", marginH, footerY, pFoot)
                    val pgStr = "Page ${pageIdx + 1} of $totalPages"
                    canvas.drawText(pgStr, pageW - marginH - pFoot.measureText(pgStr), footerY, pFoot)

                    pdf.finishPage(page)
                }

                // Save to Downloads / Documents
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, filename)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                    checkNotNull(uri) { "MediaStore insert returned null" }
                    context.contentResolver.openOutputStream(uri)!!.use { pdf.writeTo(it) }
                    cv.clear(); cv.put(MediaStore.Downloads.IS_PENDING, 0)
                    context.contentResolver.update(uri, cv, null, null)
                    withContext(Dispatchers.Main) {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/pdf")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try { context.startActivity(intent) }
                        catch (_: Exception) {
                            Toast.makeText(context, "Saved: Downloads/$filename", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                    val file = File(dir, filename)
                    FileOutputStream(file).use { pdf.writeTo(it) }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Saved: ${file.absolutePath}", Toast.LENGTH_LONG).show()
                    }
                }

                pdf.close()

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Stats PDF failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun cleanEventNameForPdf(name: String): String {
        var clean = name
        if (clean.startsWith("FIM District ", ignoreCase = true))
            clean = clean.substring("FIM District ".length)
        val idx = clean.indexOf("presented by", ignoreCase = true)
        if (idx >= 0) clean = clean.substring(0, idx).trim()
        return clean
    }

    private fun getPdfCellValues(stat: EventTeamStat): List<String> = listOf(
        stat.teamNumber.toString(),
        stat.teamName,
        "%.1f".format(stat.epaPerMatch),
        "%.1f".format(stat.autonEpaPerMatch),
        "%.1f".format(stat.teleopEpaPerMatch),
        "%.1f".format(stat.autonClimbPtsPerMatch),
        "%.1f".format(stat.teleopClimbPtsPerMatch),
        "%.0fs".format(stat.totalIncapSec),
        "%.0f%%".format(stat.pctMatchesUp * 100),
        stat.totalFoulPoints.toString(),
        stat.penaltyCount.toString(),
        "%.2f".format(stat.cycleAvg)
    )
}
