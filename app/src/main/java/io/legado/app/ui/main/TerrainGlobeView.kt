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
        val currentModel = model
        val reason = notice
            ?: if (currentModel == null || currentModel.missingAll) "高程数据缺失，已回落二维沙盘" else null
        if (reason != null) onUnavailable(reason)
    }

    // 帧循环：驱动墨爆积分推进并触发重绘；离场随组合销毁，空帧提前返回不做无效遍历。
    LaunchedEffect(target, model) {
        var lastFrameMs = System.currentTimeMillis()
        while (isActive) {
            withFrameNanos { }
            val now = System.currentTimeMillis()
            val dt = (now - lastFrameMs).coerceIn(0L, BURST_MAX_FRAME_MS)
            lastFrameMs = now
            burst.step(dt)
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
                        burst.spawn(offset.x.toDouble(), offset.y.toDouble(), burstBudget.perBurst, anchor)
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

            drawTerrainMesh(mesh, projected)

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
                    burst.spawn(center.x.toDouble(), center.y.toDouble(), burstBudget.perBurst, anchor)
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
                val placed = TerrainLabelLayer.plan(labelInputs, size.width, size.height, target.zoom)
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

/** 拖动折算灵敏度：1px 拖动 → 0.4° 偏航 / 俯仰。 */
internal const val ROTATE_DEG_PER_PX: Float = 0.4f

/** 地球仪屏幕半径相对短边的比例。 */
internal const val GLOBE_RADIUS_RATIO: Float = 0.42f

/** 垂直夸张系数：归一化隆起放大到球半径相对量的展示倍率；仅展示层拉伸，水平位置与高程取数不变。 */
internal const val VERTICAL_EXAGGERATION: Double = 60.0

/** 中心标记半径（dp）。 */
internal const val CENTER_MARK_RADIUS_DP: Int = 7

/** 战役目标金环半径（dp）。 */
internal const val OBJECTIVE_RING_DP: Int = 10

/** 阵营棋子圆点半径（dp）。 */
internal const val ARMY_DOT_RADIUS_DP: Int = 4

/** 标注标签字号（sp）、单字估算宽（dp）、底衬圆角（dp）与描边宽（dp）。 */
internal const val LABEL_TEXT_SP: Int = 11
internal const val LABEL_CHAR_DP: Int = 6
internal const val LABEL_CORNER_DP: Int = 4
internal const val LABEL_BORDER_DP: Int = 1

/** 行军路线线宽（dp）、退却虚线实 / 虚段（dp）。 */
internal const val ROUTE_STROKE_DP: Int = 2
internal const val ROUTE_DASH_ON_DP: Int = 7
internal const val ROUTE_DASH_OFF_DP: Int = 5

/** 路线可见段 / 深处段透明度；深度均值高于 [ROUTE_FACE_DEPTH] 判正面段。 */
internal const val ROUTE_ALPHA: Float = 0.85f
internal const val ROUTE_FADED_ALPHA: Float = 0.40f
internal const val ROUTE_FACE_DEPTH: Double = 0.12

/** 墨粒基础半径（dp）与活力附加半径（dp）。 */
internal const val PARTICLE_BASE_RADIUS_DP: Float = 1.8f
internal const val PARTICLE_ENERGY_RADIUS_DP: Float = 1.6f

/** 墨色颗粒：正文墨色 token（12 色出口），压在绢帛底色上叠印；壳层不另造墨色 hex。 */
internal val INK_COLOR: Color = ComponentTokens.textPrimary

/** 环境光底：背光面不压黑，保留绢帛面可读层次。 */
internal const val AMBIENT_LIGHT: Double = 0.38

/** 斜射光方位角（度，顺时针自正北）：240° 西北侧光，与晕渲默认 315° 错开补光。 */
internal const val SUN_AZIMUTH_DEG: Double = 240.0

/** 斜射光高度角（度，自地平线仰角）：35° 低侧光，坡面反差明显。 */
internal const val SUN_ALTITUDE_DEG: Double = 35.0

/** 太阳光分量（东向 / 北向 / 上向），局部帧东 X / 南 Y / 上 Z；进程启动时算定一份。 */
internal val LIGHT_EAST: Double = sin(Math.toRadians(SUN_AZIMUTH_DEG)) * cos(Math.toRadians(SUN_ALTITUDE_DEG))
internal val LIGHT_NORTH: Double = cos(Math.toRadians(SUN_AZIMUTH_DEG)) * cos(Math.toRadians(SUN_ALTITUDE_DEG))
internal val LIGHT_UP: Double = sin(Math.toRadians(SUN_ALTITUDE_DEG))

/** 墨爆单帧步长上限（ms）：掉帧钳到 50ms，寿命不一帧倒扣光。 */
internal const val BURST_MAX_FRAME_MS: Long = 50L

/** 提示文案字号（sp）与边距（dp）。 */
internal const val NOTICE_TEXT_SP: Int = 12
internal const val NOTICE_PAD_DP: Int = 14

/** 水系点选命中容差（dp）：触点折线段屏幕距离内判命中。 */
internal const val TAP_HIT_TOLERANCE_DP: Int = 12
