package com.example.vectorstrat26.ui.strategy.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.example.vectorstrat26.R
import com.example.vectorstrat26.data.model.Alliance
import com.example.vectorstrat26.data.model.DrawingStroke
import com.example.vectorstrat26.data.model.RobotPosition
import kotlin.math.sqrt

private const val FIELD_ASPECT_RATIO = 2146f / 1168f

private val RED_COLORS = listOf(
    Color(0xFFFF0000),
    Color(0xFFCC0000),
    Color(0xFF990000)
)
private val BLUE_COLORS = listOf(
    Color(0xFF0066FF),
    Color(0xFF0044CC),
    Color(0xFF002299)
)

// Int versions for stroke color storage
private val RED_COLOR_INTS = listOf(0xFFFF0000.toInt(), 0xFFCC0000.toInt(), 0xFF990000.toInt())
private val BLUE_COLOR_INTS = listOf(0xFF0066FF.toInt(), 0xFF0044CC.toInt(), 0xFF002299.toInt())

private fun getRobotColorInt(pos: RobotPosition): Int =
    if (pos.alliance == Alliance.RED)
        RED_COLOR_INTS.getOrElse(pos.alliancePosition - 1) { RED_COLOR_INTS[0] }
    else
        BLUE_COLOR_INTS.getOrElse(pos.alliancePosition - 1) { BLUE_COLOR_INTS[0] }

private const val ROBOT_SIZE = 90f
private const val ROBOT_SNAP_RADIUS = 120f  // px — snap stroke start to robot center
private const val STROKE_SNAP_RADIUS = 60f  // px — snap stroke start to existing stroke endpoint

@Composable
fun FieldCanvas(
    robotPositions: List<RobotPosition>,
    drawingStrokes: List<DrawingStroke>,
    currentColor: Int,
    currentStrokeWidth: Float,
    onRobotPositionChange: (Int, Float, Float) -> Unit,
    onAddStroke: (DrawingStroke) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fieldBitmap = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.field_2026_cropped)
            ?.asImageBitmap()
    }

    // rememberUpdatedState so pointerInput(Unit) always sees fresh values without restart
    val latestRobotPositions by rememberUpdatedState(robotPositions)
    val latestDrawingStrokes by rememberUpdatedState(drawingStrokes)
    val latestOnRobotPositionChange by rememberUpdatedState(onRobotPositionChange)
    val latestOnAddStroke by rememberUpdatedState(onAddStroke)
    val latestColor by rememberUpdatedState(currentColor)
    val latestStrokeWidth by rememberUpdatedState(currentStrokeWidth)

    var currentStrokePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var draggedRobot by remember { mutableStateOf<Int?>(null) }
    // Color resolved at drag-start (may be snapped to robot/stroke color)
    var activeStrokeColor by remember { mutableStateOf(0) }

    // aspectRatio enforces correct field proportions so image is never distorted.
    // The outer modifier (from StrategyScreen) positions this block inside the layout.
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(FIELD_ASPECT_RATIO)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            // First check: are we on a robot box?
                            val hitRobot = latestRobotPositions.find { pos ->
                                val rx = pos.x * size.width
                                val ry = pos.y * size.height
                                val half = ROBOT_SIZE / 2
                                offset.x in (rx - half)..(rx + half) &&
                                        offset.y in (ry - half)..(ry + half)
                            }

                            if (hitRobot != null) {
                                draggedRobot = hitRobot.team
                            } else {
                                // Drawing mode — determine snap target & color

                                // 1. Nearest robot center
                                val nearestRobot = latestRobotPositions.minByOrNull { pos ->
                                    val dx = offset.x - pos.x * size.width
                                    val dy = offset.y - pos.y * size.height
                                    dx * dx + dy * dy
                                }
                                val robotDist = nearestRobot?.let { pos ->
                                    val dx = offset.x - pos.x * size.width
                                    val dy = offset.y - pos.y * size.height
                                    sqrt(dx * dx + dy * dy)
                                } ?: Float.MAX_VALUE

                                if (nearestRobot != null && robotDist <= ROBOT_SNAP_RADIUS) {
                                    // Snap to robot — use robot's color
                                    activeStrokeColor = getRobotColorInt(nearestRobot)
                                    currentStrokePoints =
                                        listOf(Pair(nearestRobot.x, nearestRobot.y))
                                } else {
                                    // 2. Nearest existing stroke endpoint
                                    // Collect all start and end points with their stroke color
                                    val endpoints = latestDrawingStrokes.flatMap { stroke ->
                                        buildList {
                                            stroke.points.firstOrNull()?.let {
                                                add(Triple(it.first, it.second, stroke.color))
                                            }
                                            if (stroke.points.size > 1) {
                                                stroke.points.lastOrNull()?.let {
                                                    add(Triple(it.first, it.second, stroke.color))
                                                }
                                            }
                                        }
                                    }
                                    val nearestEp = endpoints.minByOrNull { ep ->
                                        val dx = offset.x - ep.first * size.width
                                        val dy = offset.y - ep.second * size.height
                                        dx * dx + dy * dy
                                    }
                                    val epDist = nearestEp?.let { ep ->
                                        val dx = offset.x - ep.first * size.width
                                        val dy = offset.y - ep.second * size.height
                                        sqrt(dx * dx + dy * dy)
                                    } ?: Float.MAX_VALUE

                                    if (nearestEp != null && epDist <= STROKE_SNAP_RADIUS) {
                                        // Snap to stroke endpoint — inherit that stroke's color
                                        activeStrokeColor = nearestEp.third
                                        currentStrokePoints =
                                            listOf(Pair(nearestEp.first, nearestEp.second))
                                    } else {
                                        // No snap — free draw with current color
                                        activeStrokeColor = latestColor
                                        currentStrokePoints = listOf(
                                            Pair(offset.x / size.width, offset.y / size.height)
                                        )
                                    }
                                }
                            }
                        },
                        onDrag = { change, _ ->
                            if (draggedRobot != null) {
                                val newX = (change.position.x / size.width).coerceIn(0f, 1f)
                                val newY = (change.position.y / size.height).coerceIn(0f, 1f)
                                latestOnRobotPositionChange(draggedRobot!!, newX, newY)
                            } else {
                                currentStrokePoints = currentStrokePoints + Pair(
                                    change.position.x / size.width,
                                    change.position.y / size.height
                                )
                            }
                        },
                        onDragEnd = {
                            if (draggedRobot != null) {
                                draggedRobot = null
                            } else if (currentStrokePoints.size > 1) {
                                latestOnAddStroke(
                                    DrawingStroke(
                                        points = currentStrokePoints,
                                        color = activeStrokeColor,
                                        strokeWidth = latestStrokeWidth
                                    )
                                )
                                currentStrokePoints = emptyList()
                            }
                        },
                        onDragCancel = {
                            draggedRobot = null
                            currentStrokePoints = emptyList()
                        }
                    )
                }
        ) {
            // Field image — canvas is already correctly sized by aspectRatio modifier
            if (fieldBitmap != null) {
                drawImage(
                    image = fieldBitmap,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt())
                )
            } else {
                // Fallback placeholder
                drawRect(color = Color(0xFF333333), size = size)
                drawLine(
                    color = Color.White.copy(alpha = 0.3f),
                    start = Offset(size.width / 2, 0f),
                    end = Offset(size.width / 2, size.height),
                    strokeWidth = 2f
                )
                drawRect(
                    color = Color.Red.copy(alpha = 0.1f),
                    topLeft = Offset.Zero,
                    size = Size(size.width * 0.2f, size.height)
                )
                drawRect(
                    color = Color.Blue.copy(alpha = 0.1f),
                    topLeft = Offset(size.width * 0.8f, 0f),
                    size = Size(size.width * 0.2f, size.height)
                )
            }

            // Completed strokes
            drawingStrokes.forEach { stroke ->
                if (stroke.points.size > 1) {
                    val path = Path()
                    stroke.points.forEachIndexed { index, point ->
                        val x = point.first * size.width
                        val y = point.second * size.height
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = Color(stroke.color),
                        style = Stroke(width = stroke.strokeWidth)
                    )
                }
            }

            // Stroke in progress
            if (currentStrokePoints.size > 1) {
                val path = Path()
                currentStrokePoints.forEachIndexed { index, point ->
                    val x = point.first * size.width
                    val y = point.second * size.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = Color(activeStrokeColor),
                    style = Stroke(width = latestStrokeWidth)
                )
            }

            // Robot squares
            robotPositions.forEach { pos ->
                val color = if (pos.alliance == Alliance.RED)
                    RED_COLORS.getOrElse(pos.alliancePosition - 1) { RED_COLORS[0] }
                else
                    BLUE_COLORS.getOrElse(pos.alliancePosition - 1) { BLUE_COLORS[0] }

                val x = pos.x * size.width
                val y = pos.y * size.height
                val half = ROBOT_SIZE / 2

                drawRect(
                    color = color,
                    topLeft = Offset(x - half, y - half),
                    size = Size(ROBOT_SIZE, ROBOT_SIZE)
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(x - half, y - half),
                    size = Size(ROBOT_SIZE, ROBOT_SIZE),
                    style = Stroke(width = 2f)
                )
                drawContext.canvas.nativeCanvas.apply {
                    val paint = android.graphics.Paint().apply {
                        this.color = android.graphics.Color.WHITE
                        textSize = 30f
                        textAlign = android.graphics.Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    drawText(pos.team.toString(), x, y + 8f, paint)
                }
            }
        }
    }
}
