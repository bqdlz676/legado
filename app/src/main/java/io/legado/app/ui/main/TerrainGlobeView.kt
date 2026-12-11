package io.legado.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import io.legado.app.core.globe.FieldBuildResult
import io.legado.app.core.globe.GlobeCameraContract
import io.legado.app.core.globe.GlobeCameraPose
import io.legado.app.core.globe.GlobeLodPolicy
import io.legado.app.core.globe.GlobeLodState
import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeProjectionTransform
import io.legado.app.core.globe.GlobeProjectedPoint
import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.globe.HillshadeResult
import io.legado.app.core.globe.ShadeCell
import io.legado.app.core.globe.TerrainElevationField
import io.legado.app.core.globe.TerrainHillshade
import io.legado.app.core.globe.TerrainMeshResult
import io.legado.app.core.globe.TerrainMeshTiling
import io.legado.app.core.globe.scene.GlobeSpheroid
import io.legado.app.ui.components.ComponentTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 3D 地形目标点：由地图页两条分支（world 世界地名 / local D3 命中）归一后传入。
 *
 * @param lat 中心纬度（度，[-90,90]）
 * @param lng 中心经度（度，(-180,180]）
 * @param zoom 点位缩放档（沿用 WebView payload 口径：world 5、点位 8、面 / 色块 6）
 * @param label 中心地名标注
 * @param worldBranch true = 世界历史地名分支；false = D3 地名栈命中分支
 */
data class TerrainTarget(
    val lat: Double,
    val lng: Double,
    val zoom: Int,
    val label: String,
    val worldBranch: Boolean,
)

/**
 * 页内图层互斥档：同一时刻只有一层附着到视图，两套手势不并存。
 * - [WEB_SANDBOX]：既有 WebView 二维沙盘（默认），手势归 WebView；
 * - [TERRAIN_3D]：原生 Compose 3D 地形层，手势归本层 Canvas；WebView 移出组合。
 */
enum class TerrainLayerMode {
    WEB_SANDBOX,
    TERRAIN_3D,
}

/** 地形网格装配快照：几何 / 晕渲 / 高程齐备，渲染层只做投影与上色。 */
private data class TerrainMeshModel(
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
)

/** 装配结果：可用带模型；不可用带可读原因，交上层回落二维沙盘。 */
private sealed interface TerrainBuildOutcome {
    data class Ready(val model: TerrainMeshModel) : TerrainBuildOutcome()
    data class Unavailable(val reason: String) : TerrainBuildOutcome()
}

/**
 * 3D 地形地球仪 Compose 层：core/globe 高程场 → 三角网格 → 球面投影 → 晕渲上色。
 *
 * 管线（全部消费 core 公开 API，不在本层抄第二份投影 / 高程口径）：
 *  1. [TerrainDemSource] 取采样器，按补丁半宽在后台采 N×N 真实高程（米）；
 *  2. [TerrainElevationField.create] 建高度场（空 / 非法落不可用分支，不造半残场）；
 *  3. [TerrainMeshTiling.build] 出顶点 / 三角索引；
 *  4. [TerrainHillshade.shade] 出逐格受光系数；
 *  5. [GlobeProjectionTransform] 按相机姿态把「方向 ×(1+隆起)」投到屏幕。
 *
 * 兜底：装配异常 / 空场 / 全链缺瓦 → [onUnavailable] 回传原因，父层切回 WebView 二维沙盘；
 * 本层不出白屏、不崩。手势只在本层附着时由 [pointerInput] 接管，与 WebView 互斥。
 */
@Composable
fun TerrainGlobeView(
    target: TerrainTarget,
    modifier: Modifier = Modifier,
    onUnavailable: (String) -> Unit,
) {
    var model by remember(target) { mutableStateOf<TerrainMeshModel?>(null) }
    var notice by remember(target) { mutableStateOf<String?>(null) }
    var camera by remember(target) {
        mutableStateOf(GlobeCameraContract.focusOn(GlobeCameraPose.DEFAULT, target.lat, target.lng))
    }
    var lod by remember(target) { mutableStateOf(GlobeLodState.initial()) }

    val shortSideDp = minOf(
        LocalConfiguration.current.screenWidthDp,
        LocalConfiguration.current.screenHeightDp,
    ).toFloat()

    LaunchedEffect(target) {
        val outcome = withContext(Dispatchers.Default) {
            runCatching { buildModel(target, shortSideDp) }.getOrElse {
                TerrainBuildOutcome.Unavailable(it.message ?: "地形初始化异常")
            }
        }
        when (outcome) {
            is TerrainBuildOutcome.Ready -> model = outcome.model
            is TerrainBuildOutcome.Unavailable -> notice = outcome.reason
        }
    }

    // 不可用侧效：模型为空 / 全缺瓦 / 装配失败都回传原因，由父层回落二维沙盘。
    LaunchedEffect(model, notice) {
        val reason = notice
            ?: if (model == null || model!!.missingAll) "高程数据缺失，已回落二维沙盘" else null
        if (reason != null) onUnavailable(reason)
    }

    Box(modifier) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(target) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        // 拖动 → 偏航 / 俯仰迁移；捏合 → 距离比缩放；夹取全走相机契约纯函数。
                        camera = GlobeCameraContract.rotate(
                            camera,
                            pan.x * ROTATE_DEG_PER_PX,
                            pan.y * ROTATE_DEG_PER_PX,
                        )
                        camera = GlobeCameraContract.zoom(camera, zoom)
                    }
                },
        ) {
            drawRect(ComponentTokens.bgPage)
            val mesh = model ?: return@Canvas

            // LOD 每帧推进：迟滞换档 + morph 帧计数全走 core 策略，本层不自造档位抖动抑制。
            lod = GlobeLodPolicy.advance(GlobeLodPolicy.select(lod, camera.distanceRatio.toDouble()))

            val radiusPx = minOf(size.width, size.height) * GLOBE_RADIUS_RATIO
            val transform = GlobeProjectionTransform(
                viewportWidth = size.width,
                viewportHeight = size.height,
                radiusPx = radiusPx,
                yawDeg = camera.yawDeg,
                pitchDeg = camera.pitchDeg,
            )

            val projected = mesh.vertices.map { v ->
                val lng = mesh.west + v.x * (mesh.east - mesh.west)
                val lat = mesh.north - v.y * (mesh.north - mesh.south)
                val dir = GlobeProjection.direction(lat, lng)
                // 径向隆起：z 归一化隆起 × 垂直夸张系数，再换算到球半径相对量；高度与方位均来自真实 DEM。
                val lift = v.z * VERTICAL_EXAGGERATION / GlobeSpheroid.R_EARTH_KM
                transform.project(dir * (1.0 + lift))
            }

            drawTerrainMesh(mesh, projected)

            // 中心地名标记：暖金辉光 + 金描边，压在补丁中心投影点上。
            val center = transform.project(GlobeProjection.direction(target.lat, target.lng))
            if (center.visible) {
                val glowRadius = CENTER_MARK_RADIUS_DP.dp.toPx() * 1.9f
                drawCircle(ComponentTokens.colorGlow, center, glowRadius, alpha = 0.55f)
                drawCircle(
                    ComponentTokens.brandGold,
                    center,
                    CENTER_MARK_RADIUS_DP.dp.toPx(),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

/** 逐三角填充：受光系数三顶点平均 → 绢帛底色到暖金的插值；背面三角跳过。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTerrainMesh(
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
        val path = Path().apply {
            moveTo(pa.x, pa.y)
            lineTo(pb.x, pb.y)
            lineTo(pc.x, pc.y)
            close()
        }
        drawPath(path, reliefColor(coeff))
    }
}

/** 顶点 → 格点受光系数：u/v 回行列序号，钳到格内；三顶点取平均。 */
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

/** 晕渲系数 → 颜色：0 暗部绢帛面，1 受光暖金；中段过渡不跳色。 */
private fun reliefColor(coeff: Double): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    return Color.lerp(ComponentTokens.bgSurface, ComponentTokens.brandGold, t)
}

/**
 * 后台装配地形模型：采样 → 高度场 → 网格 → 晕渲，任一环节不可用返回原因。
 * 预算闸：按设备档位取初始格数，[TerrainBudget] 超预算降档时把步长调粗（算法细化退避），
 * 不砍晕渲 / 隆起 / 辉光效果；连远档都超则钳到远档格数。
 */
private fun buildModel(target: TerrainTarget, shortSideDp: Float): TerrainBuildOutcome {
    val sampler = TerrainDemSource.sampler()
    val half = TerrainDemSource.patchHalfDeg(target.zoom)
    val west = target.lng - half
    val east = target.lng + half
    val north = target.lat + half
    val south = target.lat - half
    val zoomZ = TerrainDemSource.sampleZoom(half)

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
        ),
    )
}

/** 拖动折算灵敏度：1px 拖动 → 0.4° 偏航 / 俯仰。 */
private const val ROTATE_DEG_PER_PX: Float = 0.4f

/** 地球仪屏幕半径相对短边的比例。 */
private const val GLOBE_RADIUS_RATIO: Float = 0.42f

/** 垂直夸张系数：归一化隆起放大到球半径相对量的展示倍率；仅展示层拉伸，水平位置与高程取数不变。 */
private const val VERTICAL_EXAGGERATION: Double = 60.0

/** 中心标记半径（dp）。 */
private const val CENTER_MARK_RADIUS_DP: Int = 7
