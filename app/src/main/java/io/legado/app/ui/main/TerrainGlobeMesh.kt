package io.legado.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.globe.FieldBuildResult
import io.legado.app.core.globe.GlobeCameraContract
import io.legado.app.core.globe.GlobeCameraPose
import io.legado.app.core.globe.GlobeLodPolicy
import io.legado.app.core.globe.GlobeLodState
import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeProjectionTransform
import io.legado.app.core.globe.GlobeProjectedPoint
import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.globe.DisplacementResult
import io.legado.app.core.globe.HillshadeResult
import io.legado.app.core.globe.RouteNode
import io.legado.app.core.globe.RoutePolyline
import io.legado.app.core.globe.RouteResult
import io.legado.app.core.globe.ShadeCell
import io.legado.app.core.globe.TerrainElevationField
import io.legado.app.core.globe.TerrainHillshade
import io.legado.app.core.globe.TerrainSample
import io.legado.app.core.globe.TerrainMeshResult
import io.legado.app.core.globe.TerrainMeshTiling
import io.legado.app.core.globe.scene.GlobeSpheroid
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.crossing.water.WaterLatLng
import io.legado.app.ui.map.crossing.water.WaterLayerRenderer
import io.legado.app.ui.map.crossing.water.WaterLine
import io.legado.app.ui.map.crossing.water.WaterSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class TerrainMeshModel(
    val cols: Int,
    val rows: Int,
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
    /** 原始高程（米），行 0 北缘、列 0 西缘。 */
    val heights: List<List<Double>>,
    /** 逐格晕渲系数表（core 口径）。 */
    val cells: List<List<ShadeCell>>,
    /** 网格顶点（u, v, z）：u 西→东、v 北→南、z 归一化隆起。 */
    val vertices: List<GlobeVec3>,
    /** 三角索引展平序列，每 3 个 int 一三角。 */
    val indices: List<Int>,
    /** 源网格 / 抽稀 / 缺瓦任一降级过 = true。 */
    val degraded: Boolean,
    /** 是否整片无真实高程（采样全链缺瓦）。 */
    val missingAll: Boolean,
    /** 高度场实例：路线 / 标签遮挡 / 粒子贴地采样统一走它，壳层不另抄高程内插口径。 */
    val field: TerrainElevationField,
)

internal sealed interface TerrainBuildOutcome {
    data class Ready(val model: TerrainMeshModel) : TerrainBuildOutcome
    data class Unavailable(val reason: String) : TerrainBuildOutcome
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTerrainMesh(
    mesh: TerrainMeshModel,
    projected: List<GlobeProjectedPoint>,
) {
    for (i in mesh.indices.indices step 3) {
        val a = mesh.indices[i]
        val b = mesh.indices[i + 1]
        val c = mesh.indices[i + 2]
        val pa = projected[a]
        val pb = projected[b]
        val pc = projected[c]
        if (!pa.visible || !pb.visible || !pc.visible) continue

        val coeff = shadeCoefficient(mesh, a, b, c)
        val lit = shadeLighting(mesh, a, b, c)
        val combined = (coeff * lit).coerceIn(0.0, 1.0)
        val path = Path().apply {
            moveTo(pa.x, pa.y)
            lineTo(pb.x, pb.y)
            lineTo(pc.x, pc.y)
            close()
        }
        drawPath(path, reliefColor(combined))
    }
}

private fun shadeCoefficient(mesh: TerrainMeshModel, vararg ids: Int): Double {
    var sum = 0.0
    ids.forEach { id ->
        val v = mesh.vertices[id]
        val col = (v.x * (mesh.cols - 1)).roundToInt().coerceIn(0, mesh.cols - 1)
        val row = (v.y * (mesh.rows - 1)).roundToInt().coerceIn(0, mesh.rows - 1)
        val cell = mesh.cells.getOrElse(row) { emptyList() }.getOrElse(col) { null }
        sum += cell?.coefficient ?: 0.5
    }
    return sum / ids.size
}

private fun shadeLighting(mesh: TerrainMeshModel, vararg ids: Int): Double {
    var sum = 0.0
    ids.forEach { id ->
        val v = mesh.vertices[id]
        val col = (v.x * (mesh.cols - 1)).roundToInt().coerceIn(0, mesh.cols - 1)
        val row = (v.y * (mesh.rows - 1)).roundToInt().coerceIn(0, mesh.rows - 1)
        val cell = mesh.cells.getOrElse(row) { emptyList() }.getOrElse(col) { null }
        sum += cell?.let { normalLight(it) } ?: AMBIENT_LIGHT
    }
    return sum / ids.size
}

private fun normalLight(cell: ShadeCell): Double {
    val normal = shadeNormal(cell)
    val dot = normal.x * LIGHT_EAST + normal.y * (-LIGHT_NORTH) + normal.z * LIGHT_UP
    val lambert = dot.coerceAtLeast(0.0)
    return AMBIENT_LIGHT + (1.0 - AMBIENT_LIGHT) * lambert
}

private fun shadeNormal(cell: ShadeCell): GlobeVec3 {
    val slope = cell.slopeRad
    val aspect = cell.aspectRad
    val s = sin(slope)
    return GlobeVec3(
        x = -s * sin(aspect),
        y = s * cos(aspect),
        z = cos(slope),
    ).normalize()
}

internal fun reliefColor(coeff: Double): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    return lerp(ComponentTokens.bgSurface, ComponentTokens.brandGold, t)
}

internal fun placeholderBounds(): io.legado.app.core.inkburst.field.RectBounds =
    io.legado.app.core.inkburst.field.RectBounds(0.0, 0.0, 1.0, 1.0)

internal fun buildModel(target: TerrainTarget, shortSideDp: Float): TerrainBuildOutcome {
    val sampler = TerrainDemSource.sampler(target.campaignId)
    val half = TerrainDemSource.patchHalfDeg(target.zoom)
    val west = target.lng - half
    val east = target.lng + half
    val north = target.lat + half
    val south = target.lat - half
    val zoomZ = if (target.campaignId.isNullOrBlank()) {
        TerrainDemSource.sampleZoom(half)
    } else {
        // 战役层：挂 BATTLE 局部 z10 成片，缺片由采样器顶替链回落 z9 / WORLD 全球片。
        TerrainDemSource.battleZoom()
    }

    val tier = TerrainDemSource.deviceTier(shortSideDp)
    var steps = TerrainDemSource.gridSteps(tier)
    val allocation = TerrainDemSource.budget().allocate(
        TerrainDemSource.budgetTier(tier),
        steps * steps,
    )
    if (allocation.downgraded) {
        steps = when {
            allocation.allocatedCells >= 28 * 28 -> 28
            allocation.allocatedCells >= 18 * 18 -> 18
            else -> 12
        }
    }

    val heights = ArrayList<List<Double>>(steps)
    for (r in 0 until steps) {
        val row = ArrayList<Double>(steps)
        val lat = north - (r / (steps - 1.0)) * (north - south)
        for (c in 0 until steps) {
            val lng = west + (c / (steps - 1.0)) * (east - west)
            // 高程非负口径：core 高度场拒绝负高程，洋盆负米在此钳 0，抬升不内陷。
            val h = sampler.elevationAt(lng, lat, zoomZ).toDouble().coerceAtLeast(0.0)
            row += h
        }
        heights += row
    }
    val missingAll = sampler.missingTileCount >= steps * steps

    val maxHeight = heights.maxOfOrNull { it.maxOrNull() ?: 0.0 } ?: 0.0
    val fieldResult = TerrainElevationField.create(
        heights = heights,
        west = west,
        east = east,
        north = north,
        south = south,
        peaks = emptyList(),
        maxLift = 1.0,
        saturationHeight = maxHeight.coerceAtLeast(1.0),
    )
    val field = when (fieldResult) {
        is FieldBuildResult.Built -> fieldResult.field
        FieldBuildResult.EmptyField -> return TerrainBuildOutcome.Unavailable("高程网格为空，无地形可渲染")
        is FieldBuildResult.InsufficientData ->
            return TerrainBuildOutcome.Unavailable(fieldResult.reason)
    }

    val meshResult = TerrainMeshTiling.build(field)
    val mesh = when (meshResult) {
        is TerrainMeshResult.MeshBuilt -> meshResult
        is TerrainMeshResult.Clipped -> meshResult.partial
        TerrainMeshResult.EmptyField -> return TerrainBuildOutcome.Unavailable("地形网格为空")
        is TerrainMeshResult.InsufficientData ->
            return TerrainBuildOutcome.Unavailable(meshResult.reason)
    }

    val shadeResult = TerrainHillshade.shade(heights)
    val cells = when (shadeResult) {
        is HillshadeResult.Shaded -> shadeResult.cells
        is HillshadeResult.Smoothed -> shadeResult.cells
        is HillshadeResult.Degraded -> shadeResult.cells
        is HillshadeResult.InsufficientData ->
            return TerrainBuildOutcome.Unavailable(shadeResult.reason.name)
    }

    return TerrainBuildOutcome.Ready(
        TerrainMeshModel(
            cols = steps,
            rows = steps,
            west = west,
            east = east,
            north = north,
            south = south,
            heights = heights,
            cells = cells,
            vertices = mesh.vertices,
            indices = mesh.indices,
            degraded = mesh.degraded || field.degraded || sampler.missingTileCount > 0,
            missingAll = missingAll,
            field = field,
        ),
    )
}

