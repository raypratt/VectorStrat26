package com.example.vectorstrat26.ui.heatmap

import androidx.compose.ui.geometry.Offset

/**
 * Scale factor mapping the shoot-location half-field image onto the full field.
 * Derived from the load-zone data: the scoring area (alliance wall → neutral zone
 * boundary) covers about 0.311 of the full field width per alliance side.
 */
const val SHOOT_SCALE = 0.311f

// ---------------------------------------------------------------------------
// Zone shape types
// ---------------------------------------------------------------------------

sealed class HeatZone(val label: String)

data class HalfCircleHeatZone(
    val zoneLabel: String,
    val centerX: Float, val centerY: Float,
    val radiusX: Float, val radiusY: Float,
    val startAngle: Float, val sweepAngle: Float
) : HeatZone(zoneLabel)

data class AnnularHeatZone(
    val zoneLabel: String,
    val centerX: Float, val centerY: Float,
    val innerRadiusX: Float, val innerRadiusY: Float,
    val outerRadiusX: Float, val outerRadiusY: Float,
    val startAngle: Float, val sweepAngle: Float
) : HeatZone(zoneLabel)

data class RectArcHeatZone(
    val zoneLabel: String,
    val centerX: Float, val centerY: Float,
    val innerRadiusX: Float, val innerRadiusY: Float,
    val startAngle: Float, val sweepAngle: Float,
    val topLeft: Offset, val topRight: Offset,
    val bottomRight: Offset, val bottomLeft: Offset
) : HeatZone(zoneLabel)

data class RectHeatZone(
    val zoneLabel: String,
    val left: Float, val top: Float,
    val right: Float, val bottom: Float
) : HeatZone(zoneLabel)

// ---------------------------------------------------------------------------
// Coordinate transform helpers
// ---------------------------------------------------------------------------

// Red alliance: shoot image sits on the LEFT of the full field
private fun redX(halfX: Float) = halfX * SHOOT_SCALE

// Blue alliance: shoot image sits on the RIGHT of the full field
private fun blueX(halfX: Float) = (1f - SHOOT_SCALE) + halfX * SHOOT_SCALE

// Radius x-values scale by SHOOT_SCALE for both alliances
private fun scaleRx(rx: Float) = rx * SHOOT_SCALE

// ---------------------------------------------------------------------------
// Shoot zones (H, R1, L1, R2, L2)
// Ported from VectorScout26 ShootLocationSelector zone definitions.
// Red uses the LEFT image variant (reef on right side of their half-field).
// Blue uses the RIGHT image variant (reef on left side of their half-field).
// ---------------------------------------------------------------------------

fun getShootZones(isRedAlliance: Boolean): List<HeatZone> {
    val innerRy = 51f / 280f
    val outerRy = 107f / 280f
    val innerRxFull = scaleRx(51f / 191f)
    val outerRxFull = scaleRx(107f / 191f)

    return if (isRedAlliance) {
        // LEFT variant: reef center at (0.811, 0.507) in half-field space
        val cx = redX((191f - 36f) / 191f)
        val cy = (280f - 138f) / 280f
        listOf(
            HalfCircleHeatZone("H", cx, cy, innerRxFull, innerRy, 90f, 180f),
            AnnularHeatZone("R1", cx, cy, innerRxFull, innerRy, outerRxFull, outerRy, 90f, 90f),
            AnnularHeatZone("L1", cx, cy, innerRxFull, innerRy, outerRxFull, outerRy, 180f, 90f),
            RectArcHeatZone(
                "R2",
                redX(151f / 191f), 143f / 280f, outerRxFull, outerRy, 180f, -90f,
                Offset(redX(44f / 191f), 143f / 280f),
                Offset(redX(9f / 191f), 143f / 280f),
                Offset(redX(9f / 191f), 265f / 280f),
                Offset(redX(150f / 191f), 265f / 280f)
            ),
            RectArcHeatZone(
                "L2",
                redX(151f / 191f), 137f / 280f, outerRxFull, outerRy, 180f, 90f,
                Offset(redX(44f / 191f), 137f / 280f),
                Offset(redX(9f / 191f), 137f / 280f),
                Offset(redX(9f / 191f), 15f / 280f),
                Offset(redX(150f / 191f), 15f / 280f)
            )
        )
    } else {
        // RIGHT variant: reef center at (0.189, 0.493) in half-field space
        val cx = blueX(36f / 191f)
        val cy = 138f / 280f
        listOf(
            HalfCircleHeatZone("H", cx, cy, innerRxFull, innerRy, -90f, 180f),
            AnnularHeatZone("R1", cx, cy, innerRxFull, innerRy, outerRxFull, outerRy, -90f, 90f),
            AnnularHeatZone("L1", cx, cy, innerRxFull, innerRy, outerRxFull, outerRy, 0f, 90f),
            RectArcHeatZone(
                "R2",
                blueX(36f / 191f), 138f / 280f, outerRxFull, outerRy, -90f, 90f,
                Offset(blueX(36f / 191f), 19f / 280f),
                Offset(blueX(166f / 191f), 19f / 280f),
                Offset(blueX(166f / 191f), 141f / 280f),
                Offset(blueX(134f / 191f), 142f / 280f)
            ),
            RectArcHeatZone(
                "L2",
                blueX(36f / 191f), 138f / 280f, outerRxFull, outerRy, 0f, 90f,
                Offset(blueX(134f / 191f), 142f / 280f),
                Offset(blueX(166f / 191f), 141f / 280f),
                Offset(blueX(166f / 191f), 263f / 280f),
                Offset(blueX(36f / 191f), 264f / 280f)
            )
        )
    }
}

// ---------------------------------------------------------------------------
// Load zones (Neutral, Depot, Outpost, Alliance, Opponent)
// Coordinates are already in full-field normalized space (from VectorScout26
// field_blue_right.png which is the same layout as field_2026_cropped.png).
// ---------------------------------------------------------------------------

fun getLoadZones(isRedAlliance: Boolean): List<RectHeatZone> = if (isRedAlliance) listOf(
    RectHeatZone("Alliance", 0.048f, 0.061f, 0.269f, 0.939f),
    RectHeatZone("Depot",    0.048f, 0.211f, 0.115f, 0.396f),
    RectHeatZone("Outpost",  0.007f, 0.821f, 0.099f, 0.939f),
    RectHeatZone("Neutral",  0.311f, 0.061f, 0.695f, 0.939f),
    RectHeatZone("Opponent", 0.734f, 0.061f, 0.952f, 0.939f)
) else listOf(
    RectHeatZone("Alliance", 0.734f, 0.061f, 0.952f, 0.939f),
    RectHeatZone("Depot",    0.887f, 0.621f, 0.952f, 0.807f),
    RectHeatZone("Outpost",  0.908f, 0.086f, 0.995f, 0.186f),
    RectHeatZone("Neutral",  0.311f, 0.061f, 0.695f, 0.939f),
    RectHeatZone("Opponent", 0.048f, 0.061f, 0.269f, 0.939f)
)

// ---------------------------------------------------------------------------
// Ferry zones (Alliance, Outpost, Neutral)
// ---------------------------------------------------------------------------

fun getFerryZones(isRedAlliance: Boolean): List<RectHeatZone> = if (isRedAlliance) listOf(
    RectHeatZone("Alliance", 0.048f, 0.061f, 0.269f, 0.939f),
    RectHeatZone("Outpost",  0.007f, 0.821f, 0.099f, 0.939f),
    RectHeatZone("Neutral",  0.311f, 0.061f, 0.695f, 0.939f)
) else listOf(
    RectHeatZone("Alliance", 0.734f, 0.061f, 0.952f, 0.939f),
    RectHeatZone("Outpost",  0.908f, 0.086f, 0.995f, 0.186f),
    RectHeatZone("Neutral",  0.311f, 0.061f, 0.695f, 0.939f)
)
