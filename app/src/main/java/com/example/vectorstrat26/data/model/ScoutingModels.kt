package com.example.vectorstrat26.data.model

/**
 * Match summary from MatchSummary sheet
 */
data class MatchSummary(
    val event: String,
    val match: Int,
    val robot: String,
    val scout: String,
    val team: Int,
    val startPos: String,
    val loaded: Boolean,
    val noShow: Boolean
)

/**
 * Action detail from ActionDetails sheet
 */
data class ActionDetail(
    val event: String,
    val match: Int,
    val team: Int,
    val actionNum: Int,
    val phase: String,
    val actionType: String,
    val durationMs: Long,
    val shootLocation: String,
    val loadLocation: String,
    val ferryType: String,
    val ferryDelivery: String,
    val climbResult: String,
    val defenseTypes: String,
    val targetRobot: String,
    val foulType: String,
    val damagedComponents: String
)

/**
 * Pit scout data from PitScout sheet
 */
data class PitScout(
    val event: String,
    val team: Int,
    val drivetrain: String,
    val preferredRole: String,
    val preferredPath: String
)

/**
 * Auto path from AutonPath sheet
 */
data class AutonPath(
    val event: String,
    val team: Int,
    val pathName: String,
    val pathText: String
)

/**
 * Aggregated team data for display
 */
data class TeamData(
    val team: Int,
    val event: String,
    // Pit data
    val drivetrain: String? = null,
    val preferredRole: String? = null,
    val preferredPath: String? = null,
    val autoPaths: List<AutonPath> = emptyList(),
    // Match stats
    val matchesPlayed: Int = 0,
    val totalShoots: Int = 0,
    val totalLoads: Int = 0,
    val climbSuccesses: Int = 0,
    val climbAttempts: Int = 0,
    // Climb level breakdown (TELEOP: L1, L2, L3, Fail)
    val climbL1Count: Int = 0,
    val climbL2Count: Int = 0,
    val climbL3Count: Int = 0,
    val climbFailCount: Int = 0,
    val avgClimbTimeMs: Double = 0.0,
    // Calculated
    val avgShootsPerMatch: Float = 0f,
    val climbSuccessRate: Float = 0f
)

/**
 * Team stats for strategy table
 */
data class TeamStats(
    val team: Int,
    val teamName: String,
    val alliance: Alliance,
    // EPA from Statbotics
    val autoEpa: Double = 0.0,
    val teleopEpa: Double = 0.0,
    val endgameEpa: Double = 0.0,
    val totalEpa: Double = 0.0,
    // Custom stats from scouting (per match averages)
    val autoPointsPerShot: Double = 0.0,
    val autoPointsPerLoad: Double = 0.0,
    val autoClimbSuccessRate: Double = 0.0,
    val teleopPointsPerShot: Double = 0.0,
    val teleopPointsPerLoad: Double = 0.0,
    val reliabilityScore: Double = 0.0,
    // Endgame climb breakdown (from scouting data)
    val climbAttempts: Int = 0,
    val climbL1Pct: Double = 0.0,
    val climbL2Pct: Double = 0.0,
    val climbL3Pct: Double = 0.0,
    val climbFailPct: Double = 0.0,
    val avgClimbTimeSec: Double = 0.0,
    // Defense stats (from scouting data)
    val defenseCount: Int = 0,
    val pinCount: Int = 0,
    val alteredShotCount: Int = 0,
    val blockCount: Int = 0,
    val suppressionPerMatch: Double = 0.0   // avg pts/match taken from opponents when defending
)

enum class Alliance {
    RED, BLUE
}

enum class HeatmapLayer { SHOOT, LOAD, FERRY }
enum class HeatmapPhase { AUTON, ALL, TELEOP }
enum class HeatmapScope { EVENT, LAST_4 }
enum class TeamReportViewMode { AVERAGE, PER_MATCH }

/**
 * Per-team statistics row for the Stats tab (all teams at selected event)
 */
data class EventTeamStat(
    val teamNumber: Int,
    val teamName: String,
    // Statbotics EPA (per match) — displayed in blue
    val epaPerMatch: Double,
    val autonEpaPerMatch: Double,
    val teleopEpaPerMatch: Double,
    // Scouting-derived — displayed in red
    val autonClimbPtsPerMatch: Double,      // avg auton climb pts/match  (L1=15)
    val teleopClimbPtsPerMatch: Double,     // avg teleop climb pts/match (L1=10, L2=20, L3=30)
    val totalIncapSec: Double,              // total seconds of Damaged actions across all matches
    val pctMatchesUp: Double,              // matches with 0 incap / total matches (0-1)
    val totalFoulPoints: Int,               // raw sum of all penalty point values
    val penaltyCount: Int,                  // count of Foul actions
    val cycleAvg: Double,                  // total shots / matches played
)

/**
 * Robot position on the strategy field
 */
data class RobotPosition(
    val team: Int,
    val alliance: Alliance,
    val alliancePosition: Int,  // 1, 2, or 3
    var x: Float,  // Normalized 0-1
    var y: Float   // Normalized 0-1
)

/**
 * Drawing stroke for strategy annotations
 */
data class DrawingStroke(
    val points: List<Pair<Float, Float>>,  // Normalized coordinates
    val color: Int,
    val strokeWidth: Float
)
