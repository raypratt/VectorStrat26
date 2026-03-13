package com.example.vectorstrat26.data.repository

import android.util.Log
import com.example.vectorstrat26.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private const val TAG = "ScoutingRepository"

class ScoutingRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Cache for offline use
    private var cachedMatchSummaries: List<MatchSummary> = emptyList()
    private var cachedActionDetails: List<ActionDetail> = emptyList()
    private var cachedPitScouts: List<PitScout> = emptyList()
    private var cachedAutonPaths: List<AutonPath> = emptyList()

    /**
     * Build the CSV URL for a specific sheet
     */
    private fun buildCsvUrl(sheetId: String, sheetName: String): String {
        return "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=$sheetName"
    }

    /**
     * Fetch CSV content from URL
     */
    private suspend fun fetchCsv(url: String): String? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Fetching: $url")
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string()
                Log.d(TAG, "  -> OK, ${body?.length ?: 0} chars")
                body
            } else {
                Log.w(TAG, "  -> HTTP ${response.code}")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "  -> Exception: ${e.message}")
            null
        }
    }

    /**
     * Parse CSV content into rows (handles quoted fields)
     */
    private fun parseCsv(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val lines = content.lines()

        for (line in lines) {
            if (line.isBlank()) continue

            val fields = mutableListOf<String>()
            var currentField = StringBuilder()
            var inQuotes = false

            for (char in line) {
                when {
                    char == '"' -> inQuotes = !inQuotes
                    char == ',' && !inQuotes -> {
                        fields.add(currentField.toString().trim())
                        currentField = StringBuilder()
                    }
                    else -> currentField.append(char)
                }
            }
            fields.add(currentField.toString().trim())
            rows.add(fields)
        }

        return rows
    }

    /**
     * Fetch all data from Google Sheets.
     * Returns a list of sheet tab names that failed (empty = all succeeded).
     * ActionDetails and MatchSummary are considered critical; PitScout and AutonPath are optional.
     */
    suspend fun fetchAllData(sheetId: String): List<String> {
        val failed = mutableListOf<String>()

        // Fetch Match Summaries
        val matchCsv = fetchCsv(buildCsvUrl(sheetId, "MatchSummary"))
        if (matchCsv != null) {
            cachedMatchSummaries = parseMatchSummaries(matchCsv)
            Log.i(TAG, "MatchSummary: ${cachedMatchSummaries.size} rows")
        } else {
            Log.w(TAG, "MatchSummary: fetch failed")
            failed += "MatchSummary"
        }

        // Fetch Action Details (critical for heatmap)
        val actionCsv = fetchCsv(buildCsvUrl(sheetId, "ActionDetails"))
        if (actionCsv != null) {
            cachedActionDetails = parseActionDetails(actionCsv)
            Log.i(TAG, "ActionDetails: ${cachedActionDetails.size} rows")
        } else {
            Log.w(TAG, "ActionDetails: fetch failed")
            failed += "ActionDetails"
        }

        // Fetch Pit Scouts (optional)
        val pitCsv = fetchCsv(buildCsvUrl(sheetId, "PitScout"))
        if (pitCsv != null) {
            cachedPitScouts = parsePitScouts(pitCsv)
            Log.i(TAG, "PitScout: ${cachedPitScouts.size} rows")
        } else {
            Log.w(TAG, "PitScout: fetch failed (optional)")
        }

        // Fetch Auton Paths (optional)
        val pathCsv = fetchCsv(buildCsvUrl(sheetId, "AutonPath"))
        if (pathCsv != null) {
            cachedAutonPaths = parseAutonPaths(pathCsv)
            Log.i(TAG, "AutonPath: ${cachedAutonPaths.size} rows")
        } else {
            Log.w(TAG, "AutonPath: fetch failed (optional)")
        }

        Log.i(TAG, "fetchAllData complete — failed=$failed")
        return failed
    }

    private fun parseMatchSummaries(csv: String): List<MatchSummary> {
        val rows = parseCsv(csv)
        if (rows.size <= 1) return emptyList() // Only header or empty

        return rows.drop(1).mapNotNull { row ->
            try {
                if (row.size >= 8) {
                    MatchSummary(
                        event = row[0],
                        match = row[1].toIntOrNull() ?: 0,
                        robot = row[2],
                        scout = row[3],
                        team = row[4].toIntOrNull() ?: 0,
                        startPos = row[5],
                        loaded = row[6].equals("true", ignoreCase = true),
                        noShow = row[7].equals("true", ignoreCase = true)
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun parseActionDetails(csv: String): List<ActionDetail> {
        val rows = parseCsv(csv)
        if (rows.size <= 1) return emptyList()

        return rows.drop(1).mapNotNull { row ->
            try {
                if (row.size >= 6) {  // minimum: event, match, team, actionNum, phase, actionType
                    ActionDetail(
                        event = row.getOrElse(0) { "" },
                        match = row.getOrElse(1) { "" }.toIntOrNull() ?: 0,
                        team = row.getOrElse(2) { "" }.toIntOrNull() ?: 0,
                        actionNum = row.getOrElse(3) { "" }.toIntOrNull() ?: 0,
                        phase = row.getOrElse(4) { "" },
                        actionType = row.getOrElse(5) { "" },
                        durationMs = row.getOrElse(6) { "" }.toLongOrNull() ?: 0L,
                        shootLocation = row.getOrElse(7) { "" },
                        loadLocation = row.getOrElse(8) { "" },
                        ferryType = row.getOrElse(9) { "" },
                        ferryDelivery = row.getOrElse(10) { "" },
                        climbResult = row.getOrElse(11) { "" },
                        defenseTypes = row.getOrElse(12) { "" },
                        targetRobot = row.getOrElse(13) { "" },
                        foulType = row.getOrElse(14) { "" },
                        damagedComponents = row.getOrElse(15) { "" }
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun parsePitScouts(csv: String): List<PitScout> {
        val rows = parseCsv(csv)
        if (rows.size <= 1) return emptyList()

        return rows.drop(1).mapNotNull { row ->
            try {
                if (row.size >= 5) {
                    PitScout(
                        event = row[0],
                        team = row[1].toIntOrNull() ?: 0,
                        drivetrain = row[2],
                        preferredRole = row[3],
                        preferredPath = row[4]
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun parseAutonPaths(csv: String): List<AutonPath> {
        val rows = parseCsv(csv)
        if (rows.size <= 1) return emptyList()

        return rows.drop(1).mapNotNull { row ->
            try {
                if (row.size >= 4) {
                    AutonPath(
                        event = row[0],
                        team = row[1].toIntOrNull() ?: 0,
                        pathName = row[2],
                        pathText = row[3]
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * Get the number of matches a team no-showed
     */
    fun getNoShowCount(team: Int, event: String?): Int {
        return cachedMatchSummaries.count {
            it.team == team &&
            (event == null || it.event == event) &&
            it.noShow
        }
    }

    /**
     * Resolve a target string to a team number.
     * Accepts either a team number directly ("5046") or a robot designation ("Red1", "Blue2").
     */
    fun resolveTargetToTeam(target: String, match: Int, event: String?): Int? {
        val trimmed = target.trim()
        trimmed.toIntOrNull()?.let { return it }
        return cachedMatchSummaries.find {
            it.match == match &&
            (event == null || it.event == event) &&
            it.robot.equals(trimmed, ignoreCase = true)
        }?.team
    }

    /**
     * Get all unique teams
     */
    fun getTeams(event: String? = null): List<Int> {
        val matchTeams = cachedMatchSummaries
            .filter { event == null || it.event == event }
            .map { it.team }
        val pitTeams = cachedPitScouts
            .filter { event == null || it.event == event }
            .map { it.team }

        return (matchTeams + pitTeams).distinct().sorted()
    }

    /**
     * Get all unique events
     */
    fun getEvents(): List<String> {
        val matchEvents = cachedMatchSummaries.map { it.event }
        val pitEvents = cachedPitScouts.map { it.event }
        return (matchEvents + pitEvents).distinct().sorted()
    }

    /**
     * Get aggregated team data
     */
    fun getTeamData(team: Int, event: String? = null): TeamData {
        val pitScout = cachedPitScouts.find {
            it.team == team && (event == null || it.event == event)
        }
        val autoPaths = cachedAutonPaths.filter {
            it.team == team && (event == null || it.event == event)
        }
        val matchSummaries = cachedMatchSummaries.filter {
            it.team == team && (event == null || it.event == event)
        }
        val actions = cachedActionDetails.filter {
            it.team == team && (event == null || it.event == event)
        }

        val shoots = actions.count { it.actionType == "Shoot" }
        val climbs = actions.filter { it.actionType == "Climb" }
        val climbSuccesses = climbs.count { it.climbResult.isNotEmpty() && it.climbResult != "Fail" }

        val climbL1Count = climbs.count { it.climbResult == "L1" }
        val climbL2Count = climbs.count { it.climbResult == "L2" }
        val climbL3Count = climbs.count { it.climbResult == "L3" }
        // Anything not a named level counts as a fail (explicit "Fail" or blank)
        val climbFailCount = climbs.count { it.climbResult == "Fail" || it.climbResult.isBlank() }
        val avgClimbTimeMs = if (climbs.isNotEmpty())
            climbs.map { it.durationMs.toDouble() }.average()
        else 0.0

        return TeamData(
            team = team,
            event = event ?: pitScout?.event ?: matchSummaries.firstOrNull()?.event ?: "",
            drivetrain = pitScout?.drivetrain,
            preferredRole = pitScout?.preferredRole,
            preferredPath = pitScout?.preferredPath,
            autoPaths = autoPaths,
            matchesPlayed = matchSummaries.size,
            totalShoots = shoots,
            totalLoads = actions.count { it.actionType == "Load" },
            climbSuccesses = climbSuccesses,
            climbAttempts = climbs.size,
            climbL1Count = climbL1Count,
            climbL2Count = climbL2Count,
            climbL3Count = climbL3Count,
            climbFailCount = climbFailCount,
            avgClimbTimeMs = avgClimbTimeMs,
            avgShootsPerMatch = if (matchSummaries.isNotEmpty()) shoots.toFloat() / matchSummaries.size else 0f,
            climbSuccessRate = if (climbs.isNotEmpty()) climbSuccesses.toFloat() / climbs.size else 0f
        )
    }

    /**
     * Get match summaries for a team
     */
    fun getMatchesForTeam(team: Int, event: String? = null): List<MatchSummary> {
        return cachedMatchSummaries.filter {
            it.team == team && (event == null || it.event == event)
        }.sortedBy { it.match }
    }

    /**
     * Get all cached action details (for heatmap)
     */
    fun getAllActionDetails(): List<ActionDetail> = cachedActionDetails

    /**
     * Get actions for a specific match
     */
    fun getActionsForMatch(team: Int, match: Int, event: String? = null): List<ActionDetail> {
        return cachedActionDetails.filter {
            it.team == team && it.match == match && (event == null || it.event == event)
        }.sortedBy { it.actionNum }
    }
}
