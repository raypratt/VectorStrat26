package com.example.vectorstrat26.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.example.vectorstrat26.data.model.EventTeamStat

// Column source categories for color coding
private enum class ColSource { NEUTRAL, STATBOTICS, SCOUTING }

private enum class SortCol {
    TEAM_NUM, TEAM_NAME,
    EPA, AUTON_EPA, TELEOP_EPA,
    AUTON_CLIMB, TELEOP_CLIMB,
    TOTAL_INCAP, PCT_UP,
    FOUL_PTS, PENALTIES,
    CYCLE_AVG
}

// Column widths
private val W_NUM       = 56.dp
private val W_NAME      = 108.dp
private val W_EPA       = 70.dp
private val W_AEPA      = 70.dp
private val W_TEPA      = 70.dp
private val W_ACLMB     = 66.dp
private val W_TCLMB     = 66.dp
private val W_INCAP     = 70.dp
private val W_UP        = 58.dp
private val W_FOUL_PTS  = 64.dp
private val W_PENALTIES = 66.dp
private val W_CYCLES    = 66.dp

// Header background tints
private val BG_STATBOTICS = Color(0x331565C0)   // blue tint
private val BG_SCOUTING   = Color(0x33CC0000)   // red tint

@Composable
fun StatsScreen(
    stats: List<EventTeamStat>,
    onSavePdf: (List<EventTeamStat>, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortCol by remember { mutableStateOf(SortCol.EPA) }
    var sortAsc by remember { mutableStateOf(false) }

    val sorted = remember(stats, sortCol, sortAsc) {
        val c: Comparator<EventTeamStat> = when (sortCol) {
            SortCol.TEAM_NUM     -> compareBy { it.teamNumber }
            SortCol.TEAM_NAME    -> compareBy { it.teamName }
            SortCol.EPA          -> compareBy { it.epaPerMatch }
            SortCol.AUTON_EPA    -> compareBy { it.autonEpaPerMatch }
            SortCol.TELEOP_EPA   -> compareBy { it.teleopEpaPerMatch }
            SortCol.AUTON_CLIMB  -> compareBy { it.autonClimbPtsPerMatch }
            SortCol.TELEOP_CLIMB -> compareBy { it.teleopClimbPtsPerMatch }
            SortCol.TOTAL_INCAP  -> compareBy { it.totalIncapSec }
            SortCol.PCT_UP       -> compareBy { it.pctMatchesUp }
            SortCol.FOUL_PTS     -> compareBy { it.totalFoulPoints }
            SortCol.PENALTIES    -> compareBy { it.penaltyCount }
            SortCol.CYCLE_AVG    -> compareBy { it.cycleAvg }
        }
        if (sortAsc) stats.sortedWith(c) else stats.sortedWith(c.reversed())
    }

    if (stats.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Select an event to view team statistics",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(sortCol, sortAsc) {
        scope.launch { listState.scrollToItem(0) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // PDF export + legend bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp, top = 4.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 8.dp)
            ) {
                LegendDot(BG_STATBOTICS, "Statbotics")
                LegendDot(BG_SCOUTING,   "Google Sheet")
            }
            OutlinedButton(
                onClick = { onSavePdf(sorted, sortCol.prettyName(), sortAsc) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text("Save PDF", fontSize = 11.sp)
            }
        }

        // Sticky header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(hScroll)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderCell("#",           W_NUM,       ColSource.NEUTRAL,    sortCol == SortCol.TEAM_NUM,     sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.TEAM_NUM)     !sortAsc else false; sortCol = SortCol.TEAM_NUM }
            HeaderCell("Team",        W_NAME,      ColSource.NEUTRAL,    sortCol == SortCol.TEAM_NAME,    sortAsc, TextAlign.Start) { sortAsc = if (sortCol == SortCol.TEAM_NAME)    !sortAsc else false; sortCol = SortCol.TEAM_NAME }
            HeaderCell("Total EPA",   W_EPA,       ColSource.STATBOTICS, sortCol == SortCol.EPA,          sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.EPA)          !sortAsc else false; sortCol = SortCol.EPA }
            HeaderCell("Auton EPA",   W_AEPA,      ColSource.STATBOTICS, sortCol == SortCol.AUTON_EPA,    sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.AUTON_EPA)    !sortAsc else false; sortCol = SortCol.AUTON_EPA }
            HeaderCell("Teleop EPA",  W_TEPA,      ColSource.STATBOTICS, sortCol == SortCol.TELEOP_EPA,   sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.TELEOP_EPA)   !sortAsc else false; sortCol = SortCol.TELEOP_EPA }
            HeaderCell("A.Clmb/M",   W_ACLMB,     ColSource.SCOUTING,   sortCol == SortCol.AUTON_CLIMB,  sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.AUTON_CLIMB)  !sortAsc else false; sortCol = SortCol.AUTON_CLIMB }
            HeaderCell("T.Clmb/M",   W_TCLMB,     ColSource.SCOUTING,   sortCol == SortCol.TELEOP_CLIMB, sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.TELEOP_CLIMB) !sortAsc else false; sortCol = SortCol.TELEOP_CLIMB }
            HeaderCell("Total Incap", W_INCAP,     ColSource.SCOUTING,   sortCol == SortCol.TOTAL_INCAP,  sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.TOTAL_INCAP)  !sortAsc else false; sortCol = SortCol.TOTAL_INCAP }
            HeaderCell("% Up",        W_UP,        ColSource.SCOUTING,   sortCol == SortCol.PCT_UP,       sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.PCT_UP)       !sortAsc else false; sortCol = SortCol.PCT_UP }
            HeaderCell("Foul Pts",    W_FOUL_PTS,  ColSource.SCOUTING,   sortCol == SortCol.FOUL_PTS,     sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.FOUL_PTS)     !sortAsc else false; sortCol = SortCol.FOUL_PTS }
            HeaderCell("Penalties",   W_PENALTIES, ColSource.SCOUTING,   sortCol == SortCol.PENALTIES,    sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.PENALTIES)    !sortAsc else false; sortCol = SortCol.PENALTIES }
            HeaderCell("Cycles/M",    W_CYCLES,    ColSource.SCOUTING,   sortCol == SortCol.CYCLE_AVG,    sortAsc, TextAlign.End)   { sortAsc = if (sortCol == SortCol.CYCLE_AVG)    !sortAsc else false; sortCol = SortCol.CYCLE_AVG }
        }

        HorizontalDivider()

        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            items(sorted, key = { it.teamNumber }) { stat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DataCell(stat.teamNumber.toString(),                     W_NUM,       TextAlign.End)
                    DataCell(stat.teamName,                                  W_NAME,      TextAlign.Start, ellipsis = true)
                    DataCell(fmt1(stat.epaPerMatch),                         W_EPA)
                    DataCell(fmt1(stat.autonEpaPerMatch),                    W_AEPA)
                    DataCell(fmt1(stat.teleopEpaPerMatch),                   W_TEPA)
                    DataCell(fmt1(stat.autonClimbPtsPerMatch),               W_ACLMB)
                    DataCell(fmt1(stat.teleopClimbPtsPerMatch),              W_TCLMB)
                    DataCell("%.0fs".format(stat.totalIncapSec),             W_INCAP)
                    DataCell("%.0f%%".format(stat.pctMatchesUp * 100),       W_UP)
                    DataCell(stat.totalFoulPoints.toString(),                W_FOUL_PTS)
                    DataCell(stat.penaltyCount.toString(),                   W_PENALTIES)
                    DataCell(fmt2(stat.cycleAvg),                            W_CYCLES)
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color.copy(alpha = 1f), shape = CircleShape)
        )
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HeaderCell(
    label: String,
    width: Dp,
    source: ColSource,
    active: Boolean,
    ascending: Boolean,
    align: TextAlign,
    onClick: () -> Unit
) {
    val bgColor = when (source) {
        ColSource.STATBOTICS -> BG_STATBOTICS
        ColSource.SCOUTING   -> BG_SCOUTING
        ColSource.NEUTRAL    -> Color.Transparent
    }
    val indicator = if (active) if (ascending) " ↑" else " ↓" else ""
    Text(
        text = label + indicator,
        modifier = Modifier
            .width(width)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        textAlign = align,
        maxLines = 1,
        color = MaterialTheme.colorScheme.onPrimaryContainer
    )
}

@Composable
private fun DataCell(
    value: String,
    width: Dp,
    align: TextAlign = TextAlign.End,
    ellipsis: Boolean = false
) {
    Text(
        text = value,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp),
        fontSize = 11.sp,
        textAlign = align,
        maxLines = 1,
        overflow = if (ellipsis) TextOverflow.Ellipsis else TextOverflow.Clip
    )
}

private fun fmt1(v: Double): String = "%.1f".format(v)
private fun fmt2(v: Double): String = "%.2f".format(v)

private fun SortCol.prettyName(): String = when (this) {
    SortCol.TEAM_NUM     -> "Team#"
    SortCol.TEAM_NAME    -> "Team Name"
    SortCol.EPA          -> "Total EPA"
    SortCol.AUTON_EPA    -> "Auton EPA"
    SortCol.TELEOP_EPA   -> "Teleop EPA"
    SortCol.AUTON_CLIMB  -> "Auton Climb/M"
    SortCol.TELEOP_CLIMB -> "Teleop Climb/M"
    SortCol.TOTAL_INCAP  -> "Total Incap"
    SortCol.PCT_UP       -> "% Matches Up"
    SortCol.FOUL_PTS     -> "Foul Points"
    SortCol.PENALTIES    -> "Penalties"
    SortCol.CYCLE_AVG    -> "Cycles/M"
}
