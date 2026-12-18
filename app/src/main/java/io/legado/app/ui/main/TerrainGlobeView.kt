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
import io.legado.app.ui.map.sandbox.SandboxFrameBudget
import io.legado.app.ui.map.sandbox.SandboxQualityTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 3D 地形目标点：由地图页两条分支（world 世界地名 / local D3 命中）归一后传入。
 *
 * @param lat 中心纬度（度，[-90,90]）
 * @param lng 中心经度（度，(-180,180]）
 * @param zoom 点位缩放档（沿用 WebView payload 口径：world 5、点位 8、面 / 色块 6）
 * @param label 中心地名标注
 * @param worldBranch true = 世界历史地名分支；false = D3 地名栈命中分支
 * @param campaignId 战役 slug（战役瓦片层用；null / 空白 = 不挂战役标注，不编数据）
 * @param year 接口年份（公元纪年，负值 = 公元前）；null = 回落共享纪年锚点，供水系分期切换
 */
data class TerrainTarget(
    val lat: Double,
    val lng: Double,
    val zoom: Int,
    val label: String,
    val worldBranch: Boolean,
    val campaignId: String? = null,
    val year: Int? = null,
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
    /** 高度场实例：路线 / 标签遮挡 / 粒子贴地采样统一走它，壳层不另抄高程内插口径。 */
    val field: TerrainElevationField,
)

/** 装配结果：可用带模型；不可用带可读原因，交上层回落二维沙盘。 */
private sealed interface TerrainBuildOutcome {
    data class Ready(val model: TerrainMeshModel) : TerrainBuildOutcome
    data class Unavailable(val reason: String) : TerrainBuildOutcome
}

/**
 * 3D 地形地球仪 Compose 层：core/globe 高程场 → 三角网格 → 球面投影 → 晕渲 + 法线光照。
 *
 * 管线（全部消费 core 公开 API，不在本层抄第二份投影 / 高程口径）：
 *  1. [TerrainDemSource] 取采样器（战役 slug 挂 BATTLE 局部片，缺片回落 WORLD），按补丁半宽
 *     在后台采 N×N 真实高程（米）；
 *  2. [TerrainElevationField.create] 建高度场（空 / 非法落不可用分支，不造半残场）；
 *  3. [TerrainMeshTiling.build] 出顶点 / 三角索引；
 *  4. [TerrainHillshade.shade] 出逐格受光系数；
 *  5. [GlobeProjectionTransform] 按相机姿态把「方向 ×(1+隆起)」投到屏幕；
 *  6. 法线光照复用晕渲格点的坡度 / 坡向重建局部法线（不二次差分梯度），斜射光 + 环境光叠加。
 *
 * 战役瓦片层：[TerrainCampaignOverlay] 取真实战役记录出标注点；缺数据落显式标注，不编点位。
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
    var overlay by remember(target) { mutableStateOf<CampaignOverlayOutcome?>(null) }
    /** 水系叠层快照：独立于地形 / 战役装配；缺数据只挂提示，不连带回落沙盘。 */
    var water by remember(target) { mutableStateOf<WaterSnapshot?>(null) }
    /** 水系点选高亮：当前命中的水系记录 id；null = 无选中。 */
    var selectedWaterId by remember(target) { mutableStateOf<String?>(null) }
    /** 点选回执：《水经注》词条回链定位结果；空 = 不显示。 */
    var tapNotice by remember(target) { mutableStateOf<String?>(null) }
    /** 模型就绪首爆是否已发：避免每帧重复起批，首爆后只由点选 / 新目标触发。 */
    var centerSpawned by remember(target) { mutableStateOf(false) }
    var camera by remember(target) {
        mutableStateOf(GlobeCameraContract.focusOn(GlobeCameraPose.DEFAULT, target.lat, target.lng))
    }
    var lod by remember(target) { mutableStateOf(GlobeLodState.initial()) }

    val shortSideDp = minOf(
        LocalConfiguration.current.screenWidthDp,
        LocalConfiguration.current.screenHeightDp,
    ).toFloat()
    // dp→px 必须在 Composable / Density 作用域换算；纯几何函数拿不到 Density 接收器，
    // 这里先折成 px 容差，再以 Float 形参下传给水系命中测试。
    val tapTolerancePx = with(LocalDensity.current) { TAP_HIT_TOLERANCE_DP.dp.toPx() }
    val tier = TerrainDemSource.deviceTier(shortSideDp)
    val burstBudget = ParticleBudget.forTier(tier)
    val burst = remember(target) { InkBurstController(bounds = placeholderBounds(), budget = burstBudget) }
    // 帧预算：与既有 remember(target) 同寿命，换目标即重建预算、档位回 FULL（对应 budget.reset() 语义）。
    val frameBudget = remember(target) { SandboxFrameBudget() }
    // 质量档位提为 Compose 状态：budget 是普通对象，绘制直接读它不订阅；只在档位真变时写，避免自激重绘。
    var qualityTier by remember(target) { mutableStateOf(SandboxQualityTier.FULL) }
    // 档位派生开关：remember(qualityTier) 在档位变化时重算；绘制层只读，不在 onDraw 里回写状态。
    val meshReduced = remember(qualityTier) { frameBudget.meshReduced() }
    val labelsReduced = remember(qualityTier) { frameBudget.labelsReduced() }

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
        // 战役层装配独立于地形成败：缺数据只挂标注，不连带回落沙盘；异常归一为 NoData。
        overlay = withContext(Dispatchers.Default) {
            runCatching { TerrainCampaignOverlay.load(target.campaignId) }.getOrNull()
                ?: CampaignOverlayOutcome.NoData("战役层装配异常，按缺数据兜底")
        }
        // 水系层同口径独立装配：读取 / 解析全在 crossing/water 包，异常归一 null，不抛穿透。
        water = withContext(Dispatchers.Default) {
            runCatching { TerrainDemSource.waterOverlay().load(target.year) }.getOrNull()
        }
    }

    // 不可用侧效：模型为空 / 全缺瓦 / 装配失败都回传原因，由父层回落二维沙盘。
    LaunchedEffect(model, notice) {
        val reason = notice
            ?: if (model == null || model!!.missingAll) "高程数据缺失，已回落二维沙盘" else null
        if (reason != null) onUnavailable(reason)
    }

    // 帧循环：驱动墨爆积分推进并触发重绘；离场随组合销毁，空帧提前返回不做无效遍历。
    LaunchedEffect(target, model) {
        var lastFrameMs = System.currentTimeMillis()
        while (isActive) {
            withFrameNanos { }
            val now = System.currentTimeMillis()
            // 记账喂未钳真值：<=0 首帧 / 坏帧样本由 budget.record 自身丢弃；大跳帧只钳喂 burst 的 dt，墨爆语义不动。
            val rawFrameMs = now - lastFrameMs
            lastFrameMs = now
            frameBudget.record(rawFrameMs)
            val dt = rawFrameMs.coerceIn(0L, BURST_MAX_FRAME_MS)
            burst.step(dt)
            // 档位只在真变化时写状态：每帧无条件写同一值会自激重绘；onDraw 与手势回调里只读不写。
            val currentTier = frameBudget.tier
            if (currentTier != qualityTier) qualityTier = currentTier
        }
    }

    val overlayNotice = when (val o = overlay) {
        is CampaignOverlayOutcome.NoData -> o.reason
        is CampaignOverlayOutcome.Ready -> buildList {
            if (o.degraded) {
                add("战役记录残缺：" + (o.warnings.firstOrNull() ?: "部分字段按默认值兜底"))
            }
            // 路线缺数据显式留痕：在册战役但 routes.tsv 无有效折线，不画假线，文案如实标注。
            if (o.routes.isEmpty()) add("无路线数据，未绘制行军折线")
        }.joinToString("；").ifBlank { null }
        null -> null
    }

    // 水系降级留痕：缺片清单 + 未解析 / 退化段警告；无内容不出提示行。
    val waterNotice = water?.let { ws ->
        buildList {
            if (ws.missing.isNotEmpty()) add("水系缺片：" + ws.missing.joinToString("、"))
            addAll(ws.warnings)
        }.joinToString("；").ifBlank { null }
    }
    val combinedNotice = listOfNotNull(overlayNotice, waterNotice, tapNotice).joinToString("；").ifBlank { null }

    Box(modifier) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(target) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        // 拖动 → 偏航 / 俯仰迁移；捏合 → 距离比缩放；夹取全走相机契约纯函数。
                        camera = GlobeCameraContract.rotate(
                            camera,
                            pan.x.toDouble() * ROTATE_DEG_PER_PX.toDouble(),
                            pan.y.toDouble() * ROTATE_DEG_PER_PX.toDouble(),
                        )
                        camera = GlobeCameraContract.zoom(camera, zoom)
                    }
                }
                .pointerInput(target) {
                    detectTapGestures { offset ->
                        // 点选爆散：触点为墨爆发出生点；粒子受力 / 寿命由积分器真实推进。
                        burst.setBounds(size.width.toDouble(), size.height.toDouble())
                        val anchor = resolveGroundAnchor(globeTransform(size, camera), model?.field, offset.x, offset.y)
                        burst.spawn(offset.x.toDouble(), offset.y.toDouble(), reducedBurstCount(burstBudget.perBurst, qualityTier.level), anchor)
                        // 水系回链：触点最近水系段命中 → 定位高亮并回挂《水经注》词条；未命中保留「点位待补」。
                        water?.let { snapshot ->
                            val hit = hitTestWater(globeTransform(size, camera), snapshot, offset, tapTolerancePx)
                            if (hit != null) {
                                selectedWaterId = hit.id
                                val entry = snapshot.entries.firstOrNull { it.matchId == hit.id }
                                val centroid = centroidOf(hit.rings)
                                if (centroid != null) {
                                    camera = GlobeCameraContract.focusOn(camera, centroid.lat, centroid.lng)
                                }
                                tapNotice = if (entry != null) {
                                    "《水经注》${entry.reach}：${entry.ancientName} → ${entry.modernName}，已定位 ${hit.name.ifBlank { hit.id }}"
                                } else {
                                    "已定位水系：${hit.name.ifBlank { hit.id }}"
                                }
                            } else {
                                tapNotice = "点位待补"
                            }
                        }
                    }
                },
        ) {
            drawRect(ComponentTokens.bgPage)
            val mesh = model ?: return@Canvas

            burst.setBounds(size.width.toDouble(), size.height.toDouble())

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

            drawTerrainMesh(mesh, projected, meshReduced)

            // 水系叠层：河网 / 湖面 / 岸线 / 古水道压在地形晕渲之上、战役标注之下；
            // 投影复用 core/globe 同一 Transform，缺数据 / 全空不叠空层。
            water?.let { snapshot ->
                if (!snapshot.isEmpty) {
                    with(WaterLayerRenderer) { drawWaterLayer(transform, snapshot, selectedWaterId) }
                }
            }

            // 中心地名标记：暖金辉光 + 金描边，压在补丁中心投影点上。
            val center = transform.project(GlobeProjection.direction(target.lat, target.lng))
            if (center.visible) {
                val centerOffset = Offset(center.x, center.y)
                val glowRadius = CENTER_MARK_RADIUS_DP.dp.toPx() * 1.9f
                drawCircle(ComponentTokens.colorGlow, radius = glowRadius, center = centerOffset, alpha = 0.55f)
                drawCircle(
                    ComponentTokens.brandGold,
                    radius = CENTER_MARK_RADIUS_DP.dp.toPx(),
                    center = centerOffset,
                    style = Stroke(width = 2.dp.toPx()),
                )
                // 模型就绪首爆：中心标记处起一批墨爆；后续只由点选 / 新目标触发，不每帧重复起批。
                if (!centerSpawned) {
                    val anchor = anchorAtLatLng(target.lat, target.lng, mesh.field)
                    burst.spawn(center.x.toDouble(), center.y.toDouble(), reducedBurstCount(burstBudget.perBurst, qualityTier.level), anchor)
                    centerSpawned = true
                }
            }

            // 战役标注层：真实战役记录的阵营 / 棋子 / 目标点叠加在地形投影上。
            (overlay as? CampaignOverlayOutcome.Ready)?.let { ready ->
                drawCampaignRoutes(transform, mesh.field, ready.routes)
                val labelInputs = ready.markers.mapNotNull { marker ->
                    val point = transform.project(GlobeProjection.direction(marker.lat, marker.lng))
                    if (!point.visible) return@mapNotNull null
                    TerrainLabelInput(
                        id = "${marker.kind.name}:${marker.sideId}:${marker.label}",
                        name = marker.label,
                        kind = marker.kind,
                        anchor = Offset(point.x, point.y),
                        baseWidth = marker.label.length * LABEL_CHAR_DP.dp.toPx().toDouble(),
                        baseHeight = LABEL_TEXT_SP.sp.toPx().toDouble(),
                        color = markerColor(marker.sideId, marker.sideOrdinal, marker.kind),
                    )
                }
                // 最低档压标注密度：主标注（中心 / 目标）全留，军队标签隔条抽半；不整层删，主标注仍在。
                val denseLabels = if (labelsReduced) {
                    labelInputs.filterIndexed { index, input ->
                        input.kind != CampaignMarkerKind.ARMY || index % 2 == 0
                    }
                } else {
                    labelInputs
                }
                val placed = TerrainLabelLayer.plan(denseLabels, size.width, size.height, target.zoom)
                drawCampaignMarkers(transform, ready.markers)
                drawCampaignLabels(placed)
            }

            // 战役 / 水系缺数据 / 残缺提示：不显白屏，文案压在地形层左上。
            combinedNotice?.let { noticeText ->
                drawNotice(noticeText)
            }

            // 墨爆粒子：在地形与标注之上叠印墨色 / 金辉颗粒，寿命随积分推进淡出；锚点粒子贴地吸附坡面。
            drawInkBurst(burst, transform, mesh.field)
        }
    }
}

/** 逐三角填充：既有晕渲系数 × 法线光照系数三顶点平均；背面三角跳过。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTerrainMesh(
    mesh: TerrainMeshModel,
    projected: List<GlobeProjectedPoint>,
    meshReduced: Boolean,
) {
    // 降档只压三角面密度：隔一个三角跳画；visible 判定与着色 / 光照口径原样保留，不改投影。
    val stride = if (meshReduced) 6 else 3
    // 帧内复用同一个三角 Path：每帧只建一次，循环内 reset 后重建几何。
    // drawPath 落笔时几何已栅进画布（画布持像素、不持 Path 引用），随后 reset 不会擦掉已画三角。
    val triPath = Path()
    for (i in mesh.indices.indices step stride) {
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
        triPath.reset()
        triPath.moveTo(pa.x, pa.y)
        triPath.lineTo(pb.x, pb.y)
        triPath.lineTo(pc.x, pc.y)
        triPath.close()
        drawPath(triPath, reliefColor(combined))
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

/**
 * 顶点 → 法线光照系数：复用晕渲格点的坡度 / 坡向重建局部法线（东 X / 南 Y / 上 Z），
 * 与斜射太阳光点积得 Lambert 受光，再叠环境光；不二次做高度差分，梯度口径沿用 [TerrainHillshade]。
 */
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

/** 格点法线 → 斜射光 Lambert + 环境光；背光面压到环境光底，不翻成受光。 */
private fun normalLight(cell: ShadeCell): Double {
    val normal = shadeNormal(cell)
    val dot = normal.x * LIGHT_EAST + normal.y * (-LIGHT_NORTH) + normal.z * LIGHT_UP
    val lambert = dot.coerceAtLeast(0.0)
    return AMBIENT_LIGHT + (1.0 - AMBIENT_LIGHT) * lambert
}

/** 由坡度 / 坡向重建单位法线：口径对齐晕渲内核法线 (-gx, -gy, 1) 归一，不重算梯度。 */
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

/** 战役标注投影上屏：中心金环、阵营棋子、目标金环；越界 / 背面点跳过。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCampaignMarkers(
    transform: GlobeProjectionTransform,
    markers: List<CampaignMarker>,
) {
    markers.forEach { marker ->
        val dir = GlobeProjection.direction(marker.lat, marker.lng)
        val p = transform.project(dir)
        if (!p.visible) return@forEach
        val sideColor = markerColor(marker.sideId, marker.sideOrdinal, marker.kind)
        val pos = Offset(p.x, p.y)
        when (marker.kind) {
            CampaignMarkerKind.CENTER -> {
                drawCircle(ComponentTokens.brandGold, radius = CENTER_MARK_RADIUS_DP.dp.toPx() * 0.8f, center = pos, alpha = 0.9f)
            }
            CampaignMarkerKind.OBJECTIVE -> {
                drawCircle(
                    ComponentTokens.brandGold,
                    radius = OBJECTIVE_RING_DP.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.6.dp.toPx()),
                    alpha = 0.95f,
                )
                drawCircle(sideColor, radius = ARMY_DOT_RADIUS_DP.dp.toPx(), center = pos)
            }
            CampaignMarkerKind.ARMY -> {
                drawCircle(sideColor, radius = ARMY_DOT_RADIUS_DP.dp.toPx(), center = pos, alpha = 0.92f)
            }
        }
    }
}

/**
 * 行军路线上屏：真实 tsv 折线按高度场隆起投影，阵营 token 色；逐段做背面 / 深处遮挡与透明度。
 * 路线折线规划走 core 公开内核 [RoutePolyline]（节点合法性 / 退化判定 / 候选位），壳层不抄几何口径。
 * 站点 <2 或内核判数据不足的路线整条不画；缺数据由外层通知显式标注，不补假线。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCampaignRoutes(
    transform: GlobeProjectionTransform,
    field: TerrainElevationField,
    routes: List<CampaignRoute>,
) {
    routes.forEach { route ->
        val projected = route.waypoints.map { wp ->
            val lift = groundLift(field, wp.lat, wp.lng)
            transform.project(GlobeProjection.direction(wp.lat, wp.lng) * (1.0 + lift))
        }
        val nodes = projected.mapIndexed { i, p ->
            RouteNode(
                id = "${route.routeId}#$i",
                x = p.x.toDouble(),
                y = p.y.toDouble(),
                label = route.waypoints.getOrNull(i)?.label,
            )
        }
        // 内核闸门：节点不足 / 坐标退化 / 数据不足的路线整条不画；合法折线才进逐段遮挡绘制。
        when (RoutePolyline.plan(nodes)) {
            is RouteResult.InsufficientData -> return@forEach
            else -> Unit
        }
        val color = if (route.sideOrdinal < 0) {
            TerrainFactionPalette.neutralColor()
        } else {
            TerrainFactionPalette.colorOf(route.sideId, route.sideOrdinal)
        }
        val strokeWidth = ROUTE_STROKE_DP.dp.toPx()
        val effect = if (route.retreat) {
            PathEffect.dashPathEffect(floatArrayOf(ROUTE_DASH_ON_DP.dp.toPx(), ROUTE_DASH_OFF_DP.dp.toPx()), 0f)
        } else {
            null
        }
        // 逐段遮挡：端点任一背面不可见跳过；深处（深度均值偏低）压透明度，不与前排线抢视觉。
        // 同一路线内复用一个段 Path：reset 清上段几何再重建；drawPath 已落笔到画布，复用不回画已画线。
        val segmentPath = Path()
        projected.zipWithNext { pa, pb ->
            if (!pa.visible || !pb.visible) return@zipWithNext
            val depthAvg = ((pa.depth + pb.depth) / 2f).toDouble()
            val alpha = if (depthAvg > ROUTE_FACE_DEPTH) ROUTE_ALPHA else ROUTE_FADED_ALPHA
            segmentPath.reset()
            segmentPath.moveTo(pa.x, pa.y)
            segmentPath.lineTo(pb.x, pb.y)
            drawPath(segmentPath, color, alpha = alpha, style = Stroke(width = strokeWidth, pathEffect = effect))
        }
    }
}

/**
 * 标注文字上屏：底衬茶玻 + 势力色细描边 + 纸白描字，保证起伏地形上可读；
 * 避让矩形 / 候选位由 [TerrainLabelLayer] 内核排出，本件只负责描字与底衬。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCampaignLabels(
    placed: List<TerrainLabelPlaced>,
) {
    // Paint 顶层复用：颜色 / 对齐为常量不重写；字号随密度换算，仅在缓存值变化时回填。
    val paint = labelTextPaint
    val labelTextSize = with(this@drawCampaignLabels) { LABEL_TEXT_SP.sp.toPx() }
    if (labelTextSize != labelTextSizePx) {
        paint.textSize = labelTextSize
        labelTextSizePx = labelTextSize
    }
    placed.forEach { label ->
        val width = label.rectRight - label.rectLeft
        val height = label.rectBottom - label.rectTop
        if (width <= 0f || height <= 0f) return@forEach
        val topLeft = Offset(label.rectLeft, label.rectTop)
        val size = Size(width, height)
        val corner = LABEL_CORNER_DP.dp.toPx()
        val cornerRadius = CornerRadius(corner, corner)
        drawRoundRect(color = ComponentTokens.bgOverlay, topLeft = topLeft, size = size, cornerRadius = cornerRadius)
        drawRoundRect(
            color = label.color,
            topLeft = topLeft,
            size = size,
            cornerRadius = cornerRadius,
            style = Stroke(width = LABEL_BORDER_DP.dp.toPx()),
        )
        val centerX = (label.rectLeft + label.rectRight) / 2f
        val centerY = (label.rectTop + label.rectBottom) / 2f
        val baseline = centerY - (paint.descent() + paint.ascent()) / 2f
        drawContext.canvas.nativeCanvas.drawText(label.displayName, centerX, baseline, paint)
    }
}

/**
 * 墨爆粒子叠印：墨色颗粒为主，高活力粒带金辉芯；寿命进度驱动半径与透明度淡出。
 * 带地面锚点的粒子按高度场采样回贴坡面，积分位移只作坡面之上的局部偏移，不浮在平面上；
 * 锚点缺记（高程场空 / 采样失败）退回屏幕空间积分，不崩不抛。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInkBurst(
    controller: InkBurstController,
    transform: GlobeProjectionTransform,
    field: TerrainElevationField,
) {
    controller.aliveParticles().forEach { ink ->
        val p = ink.particle
        val lifeTotal = (p.lifeMs + p.ageMs).coerceAtLeast(1L)
        val fade = (p.lifeMs.toDouble() / lifeTotal).coerceIn(0.0, 1.0).toFloat()
        val radius = (PARTICLE_BASE_RADIUS_DP + PARTICLE_ENERGY_RADIUS_DP * ink.energy.toFloat()) * fade
        if (radius <= 0.5f) return@forEach
        val pos = groundParticlePosition(ink, transform, field)
        drawCircle(INK_COLOR, radius = radius, center = pos, alpha = 0.85f * fade)
        if (ink.energy > 0.78) {
            drawCircle(ComponentTokens.brandGold, radius = radius * 0.45f, center = pos, alpha = 0.6f * fade)
        }
    }
}

/**
 * 粒子落点解析：锚点非空 → 锚点经纬度按高度场隆起重新投影，叠加积分局部偏移；
 * 锚点为空 → 直接取积分屏幕坐标。局部偏移 = 积分位置 − 出生点，保证爆散方向不被贴地抹掉。
 */
private fun groundParticlePosition(
    ink: InkParticle,
    transform: GlobeProjectionTransform,
    field: TerrainElevationField,
): Offset {
    val p = ink.particle
    val anchor = ink.anchor ?: return Offset(p.x.toFloat(), p.y.toFloat())
    val lift = groundLift(field, anchor.lat, anchor.lng)
    val ground = transform.project(GlobeProjection.direction(anchor.lat, anchor.lng) * (1.0 + lift))
    val offsetX = (p.x - ink.originX).toFloat()
    val offsetY = (p.y - ink.originY).toFloat()
    return Offset(ground.x + offsetX, ground.y + offsetY)
}

/** 锚点经纬度 → 高度场径向抬顶位移（归一化隆起口径，与网格顶点 z 同一来源）；采样失败回落 0。 */
private fun groundLift(field: TerrainElevationField, lat: Double, lng: Double): Double {
    val sample = field.sampleAt(lat, lng)
    val height = (sample as? TerrainSample.Sampled)?.height ?: return 0.0
    return when (val disp = field.reliefDisplacement(height)) {
        is DisplacementResult.Ok -> disp.displacement
        is DisplacementResult.InsufficientData -> 0.0
    }
}

/** 屏幕触点反投影 → 地面锚点；反投影失败 / 高程场空 / 采样不足回落 null。 */
private fun resolveGroundAnchor(
    transform: GlobeProjectionTransform,
    field: TerrainElevationField?,
    x: Float,
    y: Float,
): GroundAnchor? {
    if (field == null) return null
    val dir = transform.unproject(x, y) ?: return null
    val (lat, lng) = GlobeProjection.latLng(dir)
    return anchorAtLatLng(lat, lng, field)
}

/** 经纬度 → 地面锚点；越界采样夹到边界点，空场 / 数据不足回落 null。 */
private fun anchorAtLatLng(lat: Double, lng: Double, field: TerrainElevationField): GroundAnchor? {
    return when (val sample = field.sampleAt(lat, lng)) {
        is TerrainSample.Sampled -> GroundAnchor(lat, lng)
        is TerrainSample.OutOfBounds -> GroundAnchor(sample.clampedPoint.first, sample.clampedPoint.second)
        TerrainSample.EmptyField, is TerrainSample.InsufficientData -> null
    }
}

/**
 * 水系点选命中：触点到各折线段的屏幕距离取最近；容差内返回该河段，否则 null。
 * 只做纯几何最近邻，不读台账 / 词条；未命中交界面提示「点位待补」，不假跳。
 */
private fun hitTestWater(
    transform: GlobeProjectionTransform,
    snapshot: WaterSnapshot,
    offset: Offset,
    tolerancePx: Float,
): WaterLine? {
    val tolerance = tolerancePx
    var best: WaterLine? = null
    var bestDist = Float.MAX_VALUE
    val candidates = snapshot.rivers + snapshot.ancientRivers +
        snapshot.coastlines + snapshot.lakeCenterlines
    candidates.forEach { line ->
        line.rings.forEach { ring ->
            ring.zipWithNext { a, b ->
                val pa = transform.project(GlobeProjection.direction(a.lat, a.lng))
                val pb = transform.project(GlobeProjection.direction(b.lat, b.lng))
                if (!pa.visible || !pb.visible) return@zipWithNext
                val d = segmentScreenDistance(offset.x, offset.y, pa.x, pa.y, pb.x, pb.y)
                if (d < bestDist) {
                    bestDist = d
                    best = line
                }
            }
        }
    }
    return if (bestDist <= tolerance) best else null
}

/** 点到线段屏幕距离（px）；线段退化时点到端点距离。 */
private fun segmentScreenDistance(
    px: Float, py: Float,
    ax: Float, ay: Float, bx: Float, by: Float,
): Float {
    val abx = bx - ax
    val aby = by - ay
    val len2 = abx * abx + aby * aby
    if (len2 <= 0f) return kotlin.math.hypot(px - ax, py - ay).toFloat()
    val t = ((px - ax) * abx + (py - ay) * aby) / len2
    val clamped = t.coerceIn(0f, 1f)
    val cx = ax + clamped * abx
    val cy = ay + clamped * aby
    return kotlin.math.hypot(px - cx, py - cy).toFloat()
}

/** 折线首环重心：相机定位锚点；空环返回 null。 */
private fun centroidOf(rings: List<List<WaterLatLng>>): WaterLatLng? {
    val ring = rings.firstOrNull() ?: return null
    if (ring.isEmpty()) return null
    return WaterLatLng(
        lat = ring.map { it.lat }.average(),
        lng = ring.map { it.lng }.average(),
    )
}

/** 按视口尺寸 + 相机姿态建投影器；手势与绘制同一口径，不自造第二份半径 / 变换。 */
private fun globeTransform(
    size: androidx.compose.ui.unit.IntSize,
    camera: GlobeCameraPose,
): GlobeProjectionTransform {
    val radiusPx = minOf(size.width.toFloat(), size.height.toFloat()) * GLOBE_RADIUS_RATIO
    return GlobeProjectionTransform(
        viewportWidth = size.width.toFloat(),
        viewportHeight = size.height.toFloat(),
        radiusPx = radiusPx,
        yawDeg = camera.yawDeg,
        pitchDeg = camera.pitchDeg,
    )
}

/** 顶层提示文案：缺数据 / 残缺说明，压在地形层左上，不遮挡中心标记。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNotice(text: String) {
    // Paint 顶层复用：颜色为常量不重写；字号随密度换算，仅在缓存值变化时回填。
    val paint = noticeTextPaint
    val noticeTextSize = with(this@drawNotice) { NOTICE_TEXT_SP.sp.toPx() }
    if (noticeTextSize != noticeTextSizePx) {
        paint.textSize = noticeTextSize
        noticeTextSizePx = noticeTextSize
    }
    drawContext.canvas.nativeCanvas.drawText(text, NOTICE_PAD_DP.dp.toPx(), NOTICE_PAD_DP.dp.toPx(), paint)
}

/** 晕渲系数 → 颜色：0 暗部绢帛面，1 受光暖金；中段过渡不跳色。 */
private fun reliefColor(coeff: Double): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    return lerp(ComponentTokens.bgSurface, ComponentTokens.brandGold, t)
}

/**
 * 标注势力色：中心取暖金；阵营棋子 / 目标走统一 token 表 [TerrainFactionPalette]，
 * 未登记阵营回落中性灰褐；壳层不散落 hex，不随阵营 id 猜色。
 */
private fun markerColor(sideId: String, sideOrdinal: Int, kind: CampaignMarkerKind): Color =
    when (kind) {
        CampaignMarkerKind.CENTER -> ComponentTokens.brandGold
        else -> if (sideOrdinal < 0) {
            TerrainFactionPalette.neutralColor()
        } else {
            TerrainFactionPalette.colorOf(sideId, sideOrdinal)
        }
    }

/** 占位边界：控制器首轮 bounds 由绘制层按视口回填，避免空边界构造非法。 */
private fun placeholderBounds(): io.legado.app.core.inkburst.field.RectBounds =
    io.legado.app.core.inkburst.field.RectBounds(0.0, 0.0, 1.0, 1.0)

/**
 * 按质量档位折减单批墨爆粒数：level>=2 减半、level>=4 再压到 1/4；整数、至少 1。
 * 只折减调用点请求粒数，不改 [ParticleBudget.perBurst] 并发口径；寿命 / 初速 / 画法逐项不动。
 */
private fun reducedBurstCount(base: Int, level: Int): Int {
    val factor = when {
        level >= 4 -> 0.25
        level >= 2 -> 0.5
        else -> 1.0
    }
    return (base * factor).roundToInt().coerceAtLeast(1)
}

/**
 * 后台装配地形模型：采样 → 高度场 → 网格 → 晕渲，任一环节不可用返回原因。
 * 预算闸：按设备档位取初始格数，[TerrainBudget] 超预算降档时把步长调粗（算法细化退避），
 * 不砍晕渲 / 隆起 / 辉光效果；连远档都超则钳到远档格数。
 */
private fun buildModel(target: TerrainTarget, shortSideDp: Float): TerrainBuildOutcome {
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

/** 拖动折算灵敏度：1px 拖动 → 0.4° 偏航 / 俯仰。 */
private const val ROTATE_DEG_PER_PX: Float = 0.4f

/** 地球仪屏幕半径相对短边的比例。 */
private const val GLOBE_RADIUS_RATIO: Float = 0.42f

/** 垂直夸张系数：归一化隆起放大到球半径相对量的展示倍率；仅展示层拉伸，水平位置与高程取数不变。 */
private const val VERTICAL_EXAGGERATION: Double = 60.0

/** 中心标记半径（dp）。 */
private const val CENTER_MARK_RADIUS_DP: Int = 7

/** 战役目标金环半径（dp）。 */
private const val OBJECTIVE_RING_DP: Int = 10

/** 阵营棋子圆点半径（dp）。 */
private const val ARMY_DOT_RADIUS_DP: Int = 4

/** 标注标签字号（sp）、单字估算宽（dp）、底衬圆角（dp）与描边宽（dp）。 */
private const val LABEL_TEXT_SP: Int = 11
private const val LABEL_CHAR_DP: Int = 6
private const val LABEL_CORNER_DP: Int = 4
private const val LABEL_BORDER_DP: Int = 1

/** 行军路线线宽（dp）、退却虚线实 / 虚段（dp）。 */
private const val ROUTE_STROKE_DP: Int = 2
private const val ROUTE_DASH_ON_DP: Int = 7
private const val ROUTE_DASH_OFF_DP: Int = 5

/** 路线可见段 / 深处段透明度；深度均值高于 [ROUTE_FACE_DEPTH] 判正面段。 */
private const val ROUTE_ALPHA: Float = 0.85f
private const val ROUTE_FADED_ALPHA: Float = 0.40f
private const val ROUTE_FACE_DEPTH: Double = 0.12

/** 墨粒基础半径（dp）与活力附加半径（dp）。 */
private const val PARTICLE_BASE_RADIUS_DP: Float = 1.8f
private const val PARTICLE_ENERGY_RADIUS_DP: Float = 1.6f

/** 墨色颗粒：正文墨色 token（12 色出口），压在绢帛底色上叠印；壳层不另造墨色 hex。 */
private val INK_COLOR: Color = ComponentTokens.textPrimary

/**
 * 标注 / 提示文字 Paint 复用件：颜色、对齐为 token 常量，进程内只读复用，不在绘制回调里改写；
 * textSize 随密度（sp→px）换算，密度变化时按缓存像素值回填。
 * 绘制回调在主线程串行执行；标注与提示各持一件，互不串色。
 */
private val labelTextPaint: android.graphics.Paint by lazy {
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = ComponentTokens.bgPage.toArgb()
        textAlign = android.graphics.Paint.Align.CENTER
    }
}
/** 标注字号缓存像素：-1 哨兵表示尚未回填，首帧必写。 */
private var labelTextSizePx: Float = -1f
private val noticeTextPaint: android.graphics.Paint by lazy {
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = ComponentTokens.textSecondary.toArgb()
    }
}
/** 提示字号缓存像素：-1 哨兵表示尚未回填，首帧必写。 */
private var noticeTextSizePx: Float = -1f

/** 环境光底：背光面不压黑，保留绢帛面可读层次。 */
private const val AMBIENT_LIGHT: Double = 0.38

/** 斜射光方位角（度，顺时针自正北）：240° 西北侧光，与晕渲默认 315° 错开补光。 */
private const val SUN_AZIMUTH_DEG: Double = 240.0

/** 斜射光高度角（度，自地平线仰角）：35° 低侧光，坡面反差明显。 */
private const val SUN_ALTITUDE_DEG: Double = 35.0

/** 太阳光分量（东向 / 北向 / 上向），局部帧东 X / 南 Y / 上 Z；进程启动时算定一份。 */
private val LIGHT_EAST: Double = sin(Math.toRadians(SUN_AZIMUTH_DEG)) * cos(Math.toRadians(SUN_ALTITUDE_DEG))
private val LIGHT_NORTH: Double = cos(Math.toRadians(SUN_AZIMUTH_DEG)) * cos(Math.toRadians(SUN_ALTITUDE_DEG))
private val LIGHT_UP: Double = sin(Math.toRadians(SUN_ALTITUDE_DEG))

/** 墨爆单帧步长上限（ms）：掉帧钳到 50ms，寿命不一帧倒扣光。 */
private const val BURST_MAX_FRAME_MS: Long = 50L

/** 提示文案字号（sp）与边距（dp）。 */
private const val NOTICE_TEXT_SP: Int = 12
private const val NOTICE_PAD_DP: Int = 14

/** 水系点选命中容差（dp）：触点折线段屏幕距离内判命中。 */
private const val TAP_HIT_TOLERANCE_DP: Int = 12
