package com.example.vectorstrat26.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import java.util.concurrent.TimeUnit

/**
 * Statbotics API client for EPA data
 * No API key required
 */
class StatboticsApi {
    private val baseUrl = "https://api.statbotics.io/v3"
    private val gson = Gson()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun fetch(endpoint: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$baseUrl$endpoint")
                .build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                response.body?.string()
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Get team EPA for a specific event
     */
    suspend fun getTeamEvent(team: Int, eventKey: String): TeamEventEpa? {
        val json = fetch("/team_event/$team/$eventKey") ?: return null
        return try {
            parseTeamEventEpa(json)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Get all team EPAs for an event
     */
    suspend fun getEventTeams(eventKey: String): List<TeamEventEpa> {
        val json = fetch("/team_events?event=$eventKey") ?: return emptyList()
        return try {
            val jsonArray = gson.fromJson(json, com.google.gson.JsonArray::class.java)
            jsonArray.mapNotNull { element ->
                try {
                    parseTeamEventEpa(element.toString())
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * Get team's year stats (fallback if event-specific not available)
     */
    suspend fun getTeamYear(team: Int, year: Int): TeamEventEpa? {
        val json = fetch("/team_year/$team/$year") ?: return null
        return try {
            parseTeamYearEpa(json)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Get per-match EPA for a team at a specific event.
     * Returns a Map keyed by match number (qual match number).
     */
    suspend fun getTeamMatchEpaByEvent(team: Int, eventKey: String): Map<Int, TeamMatchEpa> {
        val json = fetch("/team_matches?team=$team&event=$eventKey") ?: return emptyMap()
        return try {
            val jsonArray = gson.fromJson(json, com.google.gson.JsonArray::class.java)
            val result = mutableMapOf<Int, TeamMatchEpa>()
            jsonArray.forEach { element ->
                try {
                    parseTeamMatchEpa(element.toString())?.let { epa ->
                        result[epa.matchNum] = epa
                    }
                } catch (_: Exception) {}
            }
            result
        } catch (e: Exception) {
            e.printStackTrace()
            emptyMap()
        }
    }

    private fun parseTeamMatchEpa(json: String): TeamMatchEpa? {
        val obj = gson.fromJson(json, JsonObject::class.java)
        val matchKey = obj.get("match")?.asString ?: return null

        // Extract qualifying match number: "2025casd_qm5" -> 5
        val matchNum = when {
            "_qm" in matchKey -> matchKey.substringAfterLast("_qm").toIntOrNull()
            else -> matchKey.substringAfterLast("_").filter { it.isDigit() }.toIntOrNull()
        } ?: return null

        val epa = obj.getAsJsonObject("epa") ?: return TeamMatchEpa(
            matchKey = matchKey, matchNum = matchNum,
            autoEpa = 0.0, autonClimbEpa = 0.0, teleopEpa = 0.0, teleopClimbEpa = 0.0, totalEpa = 0.0
        )

        val breakdown = epa.getAsJsonObject("breakdown")
        val totalEpa = getDoubleFromElement(epa.get("total_points")) ?: 0.0
        val autoEpa = getDoubleFromElement(breakdown?.get("auto_points")) ?: 0.0
        val teleopEpa = getDoubleFromElement(breakdown?.get("teleop_points")) ?: 0.0
        val endgameEpa = getDoubleFromElement(breakdown?.get("endgame_points")) ?: 0.0
        val autonClimbEpa = getDoubleFromElement(breakdown?.get("auto_climb_points"))
            ?: getDoubleFromElement(breakdown?.get("auto_cage_points")) ?: 0.0

        return TeamMatchEpa(
            matchKey = matchKey,
            matchNum = matchNum,
            autoEpa = autoEpa,
            autonClimbEpa = autonClimbEpa,
            teleopEpa = teleopEpa,
            teleopClimbEpa = endgameEpa,
            totalEpa = totalEpa
        )
    }

    /** Handles both a bare Double and a {"mean": X, ...} object. */
    private fun getDoubleFromElement(element: com.google.gson.JsonElement?): Double? {
        if (element == null || element.isJsonNull) return null
        return if (element.isJsonPrimitive) element.asDouble
        else if (element.isJsonObject) element.asJsonObject.get("mean")?.asDouble
        else null
    }

    private fun parseTeamEventEpa(json: String): TeamEventEpa? {
        val obj = gson.fromJson(json, JsonObject::class.java)

        val team = obj.get("team")?.asInt ?: return null
        val teamName = obj.get("team_name")?.asString ?: "Team $team"

        // EPA breakdown - structure may vary by year
        val epa = obj.getAsJsonObject("epa") ?: return TeamEventEpa(
            team = team,
            teamName = teamName,
            totalEpa = 0.0,
            autoEpa = 0.0,
            teleopEpa = 0.0,
            endgameEpa = 0.0
        )

        val breakdown = epa.getAsJsonObject("breakdown")

        // Try to get component EPAs
        val autoEpa = breakdown?.get("auto_points")?.asDouble
            ?: epa.get("auto")?.asDouble
            ?: 0.0

        val teleopEpa = breakdown?.get("teleop_points")?.asDouble
            ?: epa.get("teleop")?.asDouble
            ?: 0.0

        val endgameEpa = breakdown?.get("endgame_points")?.asDouble
            ?: epa.get("endgame")?.asDouble
            ?: 0.0

        val totalEpa = epa.get("total")?.asDouble
            ?: epa.get("mean")?.asDouble
            ?: (autoEpa + teleopEpa + endgameEpa)

        return TeamEventEpa(
            team = team,
            teamName = teamName,
            totalEpa = totalEpa,
            autoEpa = autoEpa,
            teleopEpa = teleopEpa,
            endgameEpa = endgameEpa
        )
    }

    private fun parseTeamYearEpa(json: String): TeamEventEpa? {
        val obj = gson.fromJson(json, JsonObject::class.java)

        val team = obj.get("team")?.asInt ?: return null
        val teamName = obj.get("team_name")?.asString ?: "Team $team"

        val epa = obj.getAsJsonObject("epa") ?: return TeamEventEpa(
            team = team,
            teamName = teamName,
            totalEpa = 0.0,
            autoEpa = 0.0,
            teleopEpa = 0.0,
            endgameEpa = 0.0
        )

        val breakdown = epa.getAsJsonObject("breakdown")

        val autoEpa = breakdown?.get("auto_points")?.asDouble
            ?: epa.get("auto")?.asDouble
            ?: 0.0

        val teleopEpa = breakdown?.get("teleop_points")?.asDouble
            ?: epa.get("teleop")?.asDouble
            ?: 0.0

        val endgameEpa = breakdown?.get("endgame_points")?.asDouble
            ?: epa.get("endgame")?.asDouble
            ?: 0.0

        val totalEpa = epa.get("total")?.asDouble
            ?: epa.get("mean")?.asDouble
            ?: (autoEpa + teleopEpa + endgameEpa)

        return TeamEventEpa(
            team = team,
            teamName = teamName,
            totalEpa = totalEpa,
            autoEpa = autoEpa,
            teleopEpa = teleopEpa,
            endgameEpa = endgameEpa
        )
    }
}

data class TeamEventEpa(
    val team: Int,
    val teamName: String,
    val totalEpa: Double,
    val autoEpa: Double,
    val teleopEpa: Double,
    val endgameEpa: Double
)

data class TeamMatchEpa(
    val matchKey: String,
    val matchNum: Int,
    val autoEpa: Double,
    val autonClimbEpa: Double,
    val teleopEpa: Double,
    val teleopClimbEpa: Double,
    val totalEpa: Double
)
