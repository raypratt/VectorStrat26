package com.example.vectorstrat26.ui.picklist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vectorstrat26.data.model.EventTeamStat
import kotlin.math.roundToInt

// ──────────────────────────────────────────────────────────────────────────────
// Data classes
// ──────────────────────────────────────────────────────────────────────────────

enum class PickScenario(val label: String) {
    BALANCED("Balanced"),
    PROTECT_LEAD("Protect Lead"),
    UPSET_MODE("Upset Mode")
}

data class PickWeights(
    val totalEpa: Float = 30f,
    val autonEpa: Float = 20f,
    val teleopEpa: Float = 20f,
    val endgameEpa: Float = 15f,
    val climbPct: Float = 10f,
    val defense: Float = 5f,
    val foulPenalty: Float = 10f,
    val reliability: Float = 20f,
    val consistency: Float = 15f
)

enum class PickFlag(val label: String, val bgColor: Color, val fgColor: Color) {
    INCONSISTENT("INCONSISTENT", Color(0xFFB71C1C), Color.White),
    BREAKDOWN_RISK("BREAKDOWN RISK", Color(0xFFE64A19), Color.White),
    FOUL_PRONE("FOUL PRONE", Color(0xFFF57F17), Color.Black),
    STRONG_CLIMBER("STRONG CLIMBER", Color(0xFF1565C0), Color.White),
    STRONG_AUTO("STRONG AUTO", Color(0xFF2E7D32), Color.White),
}

data class RankedTeam(
    val stat: EventTeamStat,
    val score: Double,
    val flags: List<PickFlag>
)

// ──────────────────────────────────────────────────────────────────────────────
// Scoring engine (ported from PickListCalculator.jsx math)
// ──────────────────────────────────────────────────────────────────────────────

private fun norm(v: Double, lo: Double, hi: Double): Double =
    if (hi <= lo) 0.0 else ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0)

private fun computePickScore(
    stat: EventTeamStat,
    weights: PickWeights,
    scenario: PickScenario,
    maxEpa: Double,
    maxAutoEpa: Double,
    maxTeleopEpa: Double,
    maxEndgameEpa: Double,
    maxDefense: Double,
    maxFoul: Double
): Double {
    // Scenario multipliers per category
    val (epaM, autoM, teleopM, climbM, foulM, reliabM, consisM, defM) = when (scenario) {
        PickScenario.BALANCED     -> ScenarioBias(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0)
        PickScenario.PROTECT_LEAD -> ScenarioBias(0.8, 0.8, 0.8, 0.8, 2.0, 2.0, 2.0, 1.5)
        PickScenario.UPSET_MODE   -> ScenarioBias(1.5, 1.2, 1.5, 1.3, 0.5, 0.8, 0.7, 0.8)
    }

    var score = 0.0
    var totalWeight = 0.0

    fun add(normalized: Double, weight: Float, mult: Double) {
        val w = weight * mult
        score += normalized * w
        totalWeight += w
    }

    add(norm(stat.epaPerMatch, 0.0, maxEpa.coerceAtLeast(1.0)),              weights.totalEpa,    epaM)
    add(norm(stat.autonEpaPerMatch, 0.0, maxAutoEpa.coerceAtLeast(1.0)),     weights.autonEpa,    autoM)
    add(norm(stat.teleopEpaPerMatch, 0.0, maxTeleopEpa.coerceAtLeast(1.0)), weights.teleopEpa,   teleopM)
    add(norm(stat.teleopClimbPtsPerMatch, 0.0, maxEndgameEpa.coerceAtLeast(1.0)), weights.endgameEpa, climbM)
    add(norm(stat.teleopClimbPtsPerMatch, 0.0, maxEndgameEpa.coerceAtLeast(1.0)), weights.climbPct,    climbM)
    add(0.0,                                                                       weights.defense,     defM)
    // Fouls: lower is better → invert
    add(1.0 - norm(stat.totalFoulPoints.toDouble(), 0.0, maxFoul.coerceAtLeast(1.0)), weights.foulPenalty, foulM)
    add(stat.pctMatchesUp,                                                        weights.reliability, reliabM)
    add(stat.pctMatchesUp,                                                        weights.consistency, consisM)

    // Scenario ceiling bonus (Upset Mode): reward high-variance performers
    if (scenario == PickScenario.UPSET_MODE) {
        val ceiling = (stat.epaPerMatch + stat.teleopClimbPtsPerMatch) / maxEpa.coerceAtLeast(1.0)
        val bonusW = weights.totalEpa * 0.5
        score += ceiling * bonusW
        totalWeight += bonusW
    }

    // Scenario floor bonus (Protect Lead): reward floor / reliability
    if (scenario == PickScenario.PROTECT_LEAD) {
        val floor = stat.pctMatchesUp
        val bonusW = weights.reliability * 0.5
        score += floor * bonusW
        totalWeight += bonusW
    }

    return if (totalWeight > 0.0) (score / totalWeight) * 100.0 else 0.0
}

private data class ScenarioBias(
    val epa: Double, val auto: Double, val teleop: Double, val climb: Double,
    val foul: Double, val reliab: Double, val consis: Double, val defense: Double
)

private operator fun ScenarioBias.component1() = epa
private operator fun ScenarioBias.component2() = auto
private operator fun ScenarioBias.component3() = teleop
private operator fun ScenarioBias.component4() = climb
private operator fun ScenarioBias.component5() = foul
private operator fun ScenarioBias.component6() = reliab
private operator fun ScenarioBias.component7() = consis
private operator fun ScenarioBias.component8() = defense

private fun getPickFlags(stat: EventTeamStat): List<PickFlag> {
    val flags = mutableListOf<PickFlag>()
    if (stat.pctMatchesUp < 0.70)              flags += PickFlag.INCONSISTENT
    if (stat.pctMatchesUp < 0.85)              flags += PickFlag.BREAKDOWN_RISK
    if (stat.totalFoulPoints > 15)             flags += PickFlag.FOUL_PRONE
    if (stat.teleopClimbPtsPerMatch >= 20.0)   flags += PickFlag.STRONG_CLIMBER
    if (stat.autonEpaPerMatch >= 15.0 || stat.cycleAvg >= 8.0) flags += PickFlag.STRONG_AUTO
    return flags
}

// ──────────────────────────────────────────────────────────────────────────────
// Main composable
// ──────────────────────────────────────────────────────────────────────────────

@Composable
fun PickListScreen(
    stats: List<EventTeamStat>,
    modifier: Modifier = Modifier
) {
    if (stats.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Select an event to view the pick list",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var scenario by remember { mutableStateOf(PickScenario.BALANCED) }
    var weights  by remember { mutableStateOf(PickWeights()) }
    var weightsExpanded by remember { mutableStateOf(false) }
    // Set of team numbers that have been tapped/picked; preserved across scenario/weight changes
    var pickedTeams by remember { mutableStateOf(setOf<Int>()) }

    // Pre-compute event maxima for normalization
    val maxEpa       = remember(stats) { stats.maxOf { it.epaPerMatch }.coerceAtLeast(1.0) }
    val maxAutoEpa   = remember(stats) { stats.maxOf { it.autonEpaPerMatch }.coerceAtLeast(1.0) }
    val maxTeleopEpa = remember(stats) { stats.maxOf { it.teleopEpaPerMatch }.coerceAtLeast(1.0) }
    val maxEndgame   = remember(stats) { stats.maxOf { it.teleopClimbPtsPerMatch }.coerceAtLeast(1.0) }
    val maxDefense   = 1.0
    val maxFoul      = remember(stats) { stats.maxOf { it.totalFoulPoints.toDouble() }.coerceAtLeast(1.0) }

    val ranked = remember(stats, weights, scenario) {
        stats.map { stat ->
            RankedTeam(
                stat = stat,
                score = computePickScore(stat, weights, scenario, maxEpa, maxAutoEpa, maxTeleopEpa, maxEndgame, maxDefense, maxFoul),
                flags = getPickFlags(stat)
            )
        }.sortedByDescending { it.score }
    }

    // Partition: available teams in score order, then picked teams in score order at bottom
    val (available, picked) = remember(ranked, pickedTeams) {
        ranked.partition { it.stat.teamNumber !in pickedTeams }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // ── Controls row ──────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Scenario:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            PickScenario.entries.forEach { s ->
                FilterChip(
                    selected = scenario == s,
                    onClick = { scenario = s },
                    label = { Text(s.label, fontSize = 11.sp) },
                    modifier = Modifier.height(30.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (pickedTeams.isNotEmpty()) {
                OutlinedButton(
                    onClick = { pickedTeams = emptySet() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("Show All (${pickedTeams.size})", fontSize = 11.sp)
                }
                Spacer(Modifier.width(4.dp))
            }
            OutlinedButton(
                onClick = { weightsExpanded = !weightsExpanded },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(
                    if (weightsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null, modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Weights", fontSize = 11.sp)
            }
        }

        // ── Weights panel ────────────────────────────────────────────────────
        AnimatedVisibility(visible = weightsExpanded) {
            WeightsPanel(weights = weights, onWeightsChange = { weights = it })
        }

        HorizontalDivider()

        // ── Column header ────────────────────────────────────────────────────
        PickListHeader()

        HorizontalDivider(thickness = 1.dp)

        // ── Ranked list ───────────────────────────────────────────────────────
        LazyColumn(modifier = Modifier.weight(1f)) {
            // Available teams (ranked by score)
            itemsIndexed(available, key = { _, r -> r.stat.teamNumber }) { index, item ->
                PickListRow(
                    rank = index + 1,
                    item = item,
                    isPicked = false,
                    onTap = { pickedTeams = pickedTeams + item.stat.teamNumber }
                )
                HorizontalDivider(thickness = 0.5.dp)
            }
            // Divider + "Picked" label when any teams are dismissed
            if (picked.isNotEmpty()) {
                item(key = "picked_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f))
                        Text(
                            "Already Picked (${picked.size})",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f))
                    }
                }
                itemsIndexed(picked, key = { _, r -> "picked_${r.stat.teamNumber}" }) { _, item ->
                    PickListRow(
                        rank = null,
                        item = item,
                        isPicked = true,
                        onTap = { pickedTeams = pickedTeams - item.stat.teamNumber }
                    )
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Weights panel
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun WeightsPanel(weights: PickWeights, onWeightsChange: (PickWeights) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("Scoring Weights", fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp))
            // Two columns of sliders
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    WeightSlider("Total EPA", weights.totalEpa) { onWeightsChange(weights.copy(totalEpa = it)) }
                    WeightSlider("Auton EPA", weights.autonEpa) { onWeightsChange(weights.copy(autonEpa = it)) }
                    WeightSlider("Teleop EPA", weights.teleopEpa) { onWeightsChange(weights.copy(teleopEpa = it)) }
                    WeightSlider("Endgame EPA", weights.endgameEpa) { onWeightsChange(weights.copy(endgameEpa = it)) }
                    WeightSlider("Climb %", weights.climbPct) { onWeightsChange(weights.copy(climbPct = it)) }
                }
                Column(Modifier.weight(1f)) {
                    WeightSlider("Defense", weights.defense) { onWeightsChange(weights.copy(defense = it)) }
                    WeightSlider("Foul Penalty", weights.foulPenalty) { onWeightsChange(weights.copy(foulPenalty = it)) }
                    WeightSlider("Reliability", weights.reliability) { onWeightsChange(weights.copy(reliability = it)) }
                    WeightSlider("Consistency", weights.consistency) { onWeightsChange(weights.copy(consistency = it)) }
                    OutlinedButton(
                        onClick = { onWeightsChange(PickWeights()) },
                        modifier = Modifier.fillMaxWidth().height(30.dp).padding(top = 2.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) { Text("Reset", fontSize = 11.sp) }
                }
            }
        }
    }
}

@Composable
private fun WeightSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 10.sp, modifier = Modifier.width(80.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..50f,
            steps = 9,
            modifier = Modifier.weight(1f).height(28.dp)
        )
        Text("${value.roundToInt()}", fontSize = 10.sp, modifier = Modifier.width(24.dp), textAlign = TextAlign.End)
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// List header + row
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun PickListHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("#",        modifier = Modifier.width(28.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("Team",     modifier = Modifier.width(110.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("Score",    modifier = Modifier.width(100.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("EPA/M",    modifier = Modifier.width(56.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("A.EPA",    modifier = Modifier.width(50.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("T.EPA",    modifier = Modifier.width(50.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("Clmb%",    modifier = Modifier.width(50.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("Reliab",   modifier = Modifier.width(50.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("Flags",    modifier = Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun PickListRow(rank: Int?, item: RankedTeam, isPicked: Boolean, onTap: () -> Unit) {
    val stat = item.stat
    val rankBgColor = when (rank) {
        1 -> Color(0xFFFFD700)   // gold
        2 -> Color(0xFFC0C0C0)   // silver
        3 -> Color(0xFFCD7F32)   // bronze
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val rankTextColor = when (rank) {
        1, 2, 3 -> Color.Black
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPicked) 0.35f else 1f)
            .clickable(onClick = onTap)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rank badge (or dash for picked)
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (rank != null) rankBgColor else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                rank?.toString() ?: "—",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (rank != null) rankTextColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(4.dp))

        // Team number + name
        Column(modifier = Modifier.width(106.dp)) {
            Text(stat.teamNumber.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(stat.teamName, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Score bar + value
        Column(modifier = Modifier.width(100.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { (item.score / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = scoreColor(item.score),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Text("%.1f".format(item.score), fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(28.dp), textAlign = TextAlign.End)
            }
        }

        // Key stats
        Text("%.1f".format(stat.epaPerMatch),            modifier = Modifier.width(56.dp), fontSize = 11.sp, textAlign = TextAlign.End)
        Text("%.1f".format(stat.autonEpaPerMatch),        modifier = Modifier.width(50.dp), fontSize = 11.sp, textAlign = TextAlign.End)
        Text("%.1f".format(stat.teleopEpaPerMatch),       modifier = Modifier.width(50.dp), fontSize = 11.sp, textAlign = TextAlign.End)
        Text("%.1f".format(stat.teleopClimbPtsPerMatch),          modifier = Modifier.width(50.dp), fontSize = 11.sp, textAlign = TextAlign.End)
        Text("%.0f%%".format(stat.pctMatchesUp * 100),            modifier = Modifier.width(50.dp), fontSize = 11.sp, textAlign = TextAlign.End)

        // Flags
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            item.flags.forEach { flag ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(flag.bgColor)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(flag.label, fontSize = 8.sp, color = flag.fgColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun scoreColor(score: Double): Color = when {
    score >= 75.0 -> Color(0xFF2E7D32)
    score >= 55.0 -> Color(0xFF558B2F)
    score >= 40.0 -> Color(0xFFF9A825)
    else          -> Color(0xFFC62828)
}
