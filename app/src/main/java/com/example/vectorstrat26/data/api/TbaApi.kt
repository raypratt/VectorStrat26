package com.example.vectorstrat26.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.concurrent.TimeUnit

class TbaApiException(message: String, val httpCode: Int = -1) : Exception(message)

/**
 * The Blue Alliance API client
 * Get your API key at: https://www.thebluealliance.com/account
 */
class TbaApi(private val apiKey: String) {
    private val baseUrl = "https://www.thebluealliance.com/api/v3"
    private val gson = Gson()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .addHeader("X-TBA-Auth-Key", apiKey)
                .build()
            chain.proceed(request)
        }
        .build()

    private suspend fun fetch(endpoint: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl$endpoint")
            .build()
        val response = client.newCall(request).execute()
        if (response.isSuccessful) {
            response.body?.string() ?: throw TbaApiException("Empty response body")
        } else {
            throw TbaApiException("HTTP ${response.code} ${response.message}", response.code)
        }
    }

    /**
     * Get list of events for a year
     */
    suspend fun getEvents(year: Int): List<TbaEvent> {
        val json = fetch("/events/$year/simple")
        return try {
            val type = object : TypeToken<List<TbaEvent>>() {}.type
            gson.fromJson(json, type)
        } catch (e: TbaApiException) {
            throw e
        } catch (e: Exception) {
            throw TbaApiException("Failed to parse events response")
        }
    }

    /**
     * Get teams at an event
     */
    suspend fun getEventTeams(eventKey: String): List<TbaTeam> {
        val json = fetch("/event/$eventKey/teams/simple") ?: return emptyList()
        return try {
            val type = object : TypeToken<List<TbaTeam>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Get matches at an event
     */
    suspend fun getEventMatches(eventKey: String): List<TbaMatch> {
        val json = fetch("/event/$eventKey/matches/simple") ?: return emptyList()
        return try {
            val type = object : TypeToken<List<TbaMatch>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Get a specific match
     */
    suspend fun getMatch(matchKey: String): TbaMatch? {
        val json = fetch("/match/$matchKey/simple") ?: return null
        return try {
            gson.fromJson(json, TbaMatch::class.java)
        } catch (e: Exception) {
            null
        }
    }
}

// TBA Data Models

data class TbaDistrict(
    val abbreviation: String?,
    val display_name: String?,
    val key: String?,
    val year: Int?
)

data class TbaEvent(
    val key: String,
    val name: String,
    val event_code: String,
    val year: Int,
    val city: String?,
    val state_prov: String?,
    val country: String?,
    val start_date: String?,
    val end_date: String?,
    val event_type: Int,
    val district: TbaDistrict? = null
)

data class TbaTeam(
    val key: String,
    val team_number: Int,
    val nickname: String?,
    val city: String?,
    val state_prov: String?,
    val country: String?
)

data class TbaMatch(
    val key: String,
    val comp_level: String,  // qm, ef, qf, sf, f
    val match_number: Int,
    val set_number: Int,
    val alliances: TbaAlliances?,
    val winning_alliance: String?,
    val time: Long?
) {
    fun getDisplayName(): String {
        return when (comp_level) {
            "qm" -> "Q$match_number"
            "ef" -> "EF$set_number-$match_number"
            "qf" -> "QF$set_number-$match_number"
            "sf" -> "SF$set_number-$match_number"
            "f" -> "F$match_number"
            else -> key
        }
    }

    fun getSortOrder(): Int {
        val levelOrder = when (comp_level) {
            "qm" -> 0
            "ef" -> 1
            "qf" -> 2
            "sf" -> 3
            "f" -> 4
            else -> 5
        }
        return levelOrder * 1000000 + set_number * 1000 + match_number
    }

    fun getRedTeams(): List<Int> {
        return alliances?.red?.team_keys?.map {
            it.removePrefix("frc").toIntOrNull() ?: 0
        } ?: emptyList()
    }

    fun getBlueTeams(): List<Int> {
        return alliances?.blue?.team_keys?.map {
            it.removePrefix("frc").toIntOrNull() ?: 0
        } ?: emptyList()
    }

    fun hasTeam(teamNumber: Int): Boolean {
        val teamKey = "frc$teamNumber"
        return alliances?.red?.team_keys?.contains(teamKey) == true ||
               alliances?.blue?.team_keys?.contains(teamKey) == true
    }
}

data class TbaAlliances(
    val red: TbaAlliance?,
    val blue: TbaAlliance?
)

data class TbaAlliance(
    val team_keys: List<String>,
    val score: Int?
)
