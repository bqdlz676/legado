package io.legado.app.ui.main.battle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.No3DRuntimeState
import io.legado.app.help.config.NoParticleRuntimeState
import io.legado.app.core.globe.DisplacementResult
import io.legado.app.core.globe.FieldBuildResult
import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.globe.HillshadeResult
import io.legado.app.core.globe.ShadeCell
import io.legado.app.core.globe.TerrainElevationField
import io.legado.app.core.globe.TerrainHillshade
import io.legado.app.core.globe.TerrainMeshResult
import io.legado.app.core.globe.TerrainMeshTiling
import io.legado.app.core.globe.TerrainSample
import io.legado.app.core.inkburst.field.RectBounds
import io.legado.app.R
import io.legado.app.ui.components.InkActionButton
import io.legado.app.ui.main.CampaignMarkerKind
import io.legado.app.ui.main.CampaignOverlayOutcome
import io.legado.app.ui.main.GroundAnchor
import io.legado.app.ui.main.InkBurstController
import io.legado.app.ui.main.ParticleBudget
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui.main.TerrainCampaignOverlay
import io.legado.app.ui.main.TerrainDemSource
import io.legado.app.ui.main.TerrainFactionPalette
import io.legado.app.ui.main.TerrainLabelInput
import io.legado.app.ui.main.TerrainLabelLayer
import io.legado.app.ui.main.TerrainLabelPlaced
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 战役沙盘 Compose 侧 Canvas 立体地形层（ui/main/battle 独占）。
 *
 * 地形管线复用 X32 地形件：[TerrainDemSource] 采样器（战役 slug 挂 BATTLE 局部片，缺片回落
 * WORLD）→ [TerrainElevationField] 高度场 → [TerrainMeshTiling] 三角网格 → [TerrainHillshade]
 * 逐格晕渲；光照口径复用 X32：晕渲系数 × 格点法线 Lambert 受光 + 环境光，背光面压到环境光底。
 * 投影为斜俯视正交：经纬按聚焦范围归一上屏，高程沿屏幕上向抬升，呈 3D 隆起沙盘。
 *
 * 回合态势：当前回合落点 / 推进段由 [BattleSandboxModel] 按回合数据折取；回合切换只换态势，
 * 不恒定在首末帧。势力色走 [TerrainFactionPalette] 12 色 token；标签避让走 [TerrainLabelLayer]；
 * 墨爆粒子复用 [InkBurstController] 积分器，并发按设备档位预算，不靠减粒子换帧率。
 *
 * 降级：高程全缺 / 场装配失败 → 平面沙盘（绢帛底 + 态势平投）；名册缺坐标 → 不落点并显式标注；
 * 回合帧表为空 → 不绘部队，留显式空态文案；任一环节不崩、不留白块。
 */
@Composable
fun BattleSandboxCanvas(
    def: CampaignDefinition?,
    deck: ReplayDeck,
    modifier: Modifier = Modifier,
) {
    val shortSideDp = minOf(
        LocalConfiguration.current.screenWidthDp,
        LocalConfiguration.current.screenHeightDp,
    ).toFloat()
    val tier = TerrainDemSource.deviceTier(shortSideDp)
    val budget = ParticleBudget.forTier(tier)
    // R14 关 3D：订阅实时态，设置页切换后已打开的沙盘当场跟随；初值取持久化偏好。
    val threeDDisabled by No3DRuntimeState.no3DState.collectAsState(initial = AppConfig.no3D)
    // 关粒子实时订阅：偏好落盘后已组合的墨爆层当场跳过，不待重组合；档位预算口径见 [ParticleBudget]。
    val noParticle by NoParticleRuntimeState.particleDisabledState.collectAsState(initial = AppConfig.noParticle)

    // 皮肤色板组合期读一次：取色束不可变下沉给 DrawScope 私有助手；助手非组合期不能直读 CompositionLocal。
    val palette = LocalSkin.current.palette
    val skinColors = SandboxSkinColors(
        paperBase = Color(palette.paperBase),
        paperRaised = Color(palette.paperRaised),
        surfaceOverlay = Color(palette.surfaceOverlay),
        gold2 = Color(palette.gold2),
        particleInk = Color(palette.particleInk),
        particleGold = Color(palette.particleGold),
        textSecondary = Color(palette.textSecondary),
    )

    var overlay by remember(def?.id) { mutableStateOf<CampaignOverlayOutcome?>(null) }
    var terrain by remember(def?.id) { mutableStateOf<SandboxTerrain?>(null) }
    var terrainNotice by remember(def?.id) { mutableStateOf<String?>(null) }
    var currentTurn by remember { mutableStateOf(deck.cards.lastOrNull()?.turn ?: 0) }
    // 命中选中标记：点在部队 / 目标 / 聚焦中心上只置选中环，不在标记上压墨爆；点空地才爆墨。
    var selectedLabel by remember { mutableStateOf<String?>(null) }
    val burst = remember(def?.id) {
        InkBurstController(bounds = RectBounds(0.0, 0.0, 1.0, 1.0), budget = budget)
    }

    LaunchedEffect(def?.id) {
        overlay = withContext(Dispatchers.Default) {
            runCatching { TerrainCampaignOverlay.load(def?.id) }.getOrNull()
                ?: CampaignOverlayOutcome.NoData("战役层装配异常，按缺数据兜底")
        }
    }

    val model = remember(def, deck, overlay) {
        def?.let { BattleSandboxModel.assemble(it, deck, overlay) }
    }

    LaunchedEffect(def?.id, threeDDisabled) {
        // 关 3D：不挂三角网格 / 晕渲隆起管线，地形留空走既有平面兜底分支；切回标准模式后按战役重建。
        if (threeDDisabled) {
            terrain = null
            terrainNotice = "关 3D · 平面沙盘"
            return@LaunchedEffect
        }
        // def 可空：effect 键只取 def?.id，def 置空后 threeDDisabled 变化重启时不得走到强解包；
        // 空战役直接早返，地形留空走既有平面兜底分支。
        val currentDef = def ?: return@LaunchedEffect
        val outcome = withContext(Dispatchers.Default) {
            runCatching { buildTerrain(currentDef, shortSideDp) }.getOrElse {
                SandboxTerrainResult.Unavailable(it.message ?: "地形初始化异常")
            }
        }
        when (outcome) {
            is SandboxTerrainResult.Ready -> {
                terrain = outcome.model
                terrainNotice = null
            }
            is SandboxTerrainResult.Unavailable -> terrainNotice = outcome.reason
        }
    }

    // 帧循环：驱动墨爆积分推进并触发重绘；离场随组合销毁，空帧提前返回不做无效遍历。
    // 地形不在帧循环键内：terrain 由 null→model 到达不重启循环、不重置计时基准；帧内只读 burst 积分器。
    LaunchedEffect(def?.id) {
        var lastFrameMs = System.currentTimeMillis()
        while (isActive) {
            withFrameNanos { }
            val now = System.currentTimeMillis()
            val dt = (now - lastFrameMs).coerceIn(0L, BURST_MAX_FRAME_MS)
            lastFrameMs = now
            burst.step(dt)
        }
    }

    val turns = model?.turns.orEmpty()
    val lastIndex = (turns.size - 1).coerceAtLeast(0)
    val snapshot = turns.getOrNull(currentTurn.coerceIn(0, lastIndex))

    Box(modifier) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(def?.id, currentTurn) {
                    detectTapGestures { offset ->
                        burst.setBounds(size.width.toDouble(), size.height.toDouble())
                        // 先做命中判定：点在部队 / 目标 / 聚焦中心上只置选中环；空地才爆墨。
                        val hit = findHitPlacement(
                            model, snapshot, terrain,
                            size.width.toFloat(), size.height.toFloat(), offset,
                            density = this,
                        )
                        selectedLabel = hit
                        // 关粒子偏好下点空地不落墨爆；选中标记反馈不受影响（G-14 预算收敛）。
                        if (hit == null && !noParticle) {
                            val anchor = model?.let { projAnchor(it, size.width.toFloat(), size.height.toFloat(), offset) }
                            burst.spawn(offset.x.toDouble(), offset.y.toDouble(), budget.perBurst, anchor)
                        }
                    }
                },
        ) {
            drawSandbox(model, snapshot, terrain, terrainNotice, burst, skinColors, selectedLabel, !noParticle)
        }

        // 回合切换条：顶置磨砂小条，上一 / 下一回合矢量钮切换当前回合态势；无回合记录时收口为占位文案。
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(10.dp)
                .battlePanelGlass(battlePanelShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InkActionButton(
                label = "上一回合",
                iconRes = R.drawable.ic_skip_previous,
                enabled = currentTurn > 0,
                onClick = { currentTurn-- },
            )
            BattleBodyLine(
                "第 ${(currentTurn + 1).coerceAtMost(turns.size)} / ${turns.size} 回合",
                color = Color(palette.textPrimary),
            )
            InkActionButton(
                label = "下一回合",
                iconRes = R.drawable.ic_skip_next,
                enabled = currentTurn < turns.size - 1,
                onClick = { currentTurn++ },
            )
        }
    }
}

// ── 地形模型装配（复用 X32 地形件管线）─────────────────────────────────────

/** 地形装配结果：可用带模型；不可用带可读原因，交平面兜底分支。 */
private sealed interface SandboxTerrainResult {
    data class Ready(val model: SandboxTerrain) : SandboxTerrainResult
    data class Unavailable(val reason: String) : SandboxTerrainResult
}

/** 沙盘地形网格快照：几何 / 晕渲 / 高程齐备，渲染层只做投影与上色。 */
private data class SandboxTerrain(
    val cols: Int,
    val rows: Int,
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
    val heights: List<List<Double>>,
    val cells: List<List<ShadeCell>>,
    val vertices: List<GlobeVec3>,
    val indices: List<Int>,
    val degraded: Boolean,
    val missingAll: Boolean,
    val field: TerrainElevationField,
)

/**
 * 沙盘取色束：组合期从 [LocalSkin] 读一次后不可变下沉给 DrawScope 私有助手。
 * 为什么不走助手内直读：DrawScope 扩展函数不在组合期，读 CompositionLocal 非法；
 * 色值随皮肤换肤重组时重建本束，几何 / 粒子预算 / 高程采样一律不动。
 */
private data class SandboxSkinColors(
    val paperBase: Color,
    val paperRaised: Color,
    val surfaceOverlay: Color,
    val gold2: Color,
    val particleInk: Color,
    val particleGold: Color,
    val textSecondary: Color,
)

/**
 * 后台装配地形模型：采样 → 高度场 → 网格 → 晕渲，任一环节不可用返回原因。
 * 预算闸：按设备档位取初始格数，[TerrainDemSource.budget] 超预算降档时把步长调粗
 * （算法细化退避），不砍晕渲 / 隆起 / 辉光效果。
 */
private fun buildTerrain(def: CampaignDefinition, shortSideDp: Float): SandboxTerrainResult {
    val sampler = TerrainDemSource.sampler(def.id)
    val half = (def.focus.radiusKm * 1000.0 / METERS_PER_DEG).coerceIn(HALF_DEG_MIN, HALF_DEG_MAX)
    val west = def.focus.center.lng - half
    val east = def.focus.center.lng + half
    val north = def.focus.center.lat + half
    val south = def.focus.center.lat - half
    // 战役层：挂 BATTLE 局部 z10 成片，缺片由采样器顶替链回落 z9 / WORLD 全球片。
    val zoomZ = TerrainDemSource.battleZoom()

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
        FieldBuildResult.EmptyField -> return SandboxTerrainResult.Unavailable("高程网格为空，无地形可渲染")
        is FieldBuildResult.InsufficientData -> return SandboxTerrainResult.Unavailable(fieldResult.reason)
    }

    val meshResult = TerrainMeshTiling.build(field)
    val mesh = when (meshResult) {
        is TerrainMeshResult.MeshBuilt -> meshResult
        is TerrainMeshResult.Clipped -> meshResult.partial
        TerrainMeshResult.EmptyField -> return SandboxTerrainResult.Unavailable("地形网格为空")
        is TerrainMeshResult.InsufficientData -> return SandboxTerrainResult.Unavailable(meshResult.reason)
    }

    val shadeResult = TerrainHillshade.shade(heights)
    val cells = when (shadeResult) {
        is HillshadeResult.Shaded -> shadeResult.cells
        is HillshadeResult.Smoothed -> shadeResult.cells
        is HillshadeResult.Degraded -> shadeResult.cells
        is HillshadeResult.InsufficientData ->
            return SandboxTerrainResult.Unavailable(shadeResult.reason.name)
    }

    return SandboxTerrainResult.Ready(
        SandboxTerrain(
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

// ── 投影与绘制 ────────────────────────────────────────────────────────────

/** 斜俯视正交投影：经纬归一上屏，高程沿屏幕上向抬升。 */
private class SandboxProjection(
    val width: Float,
    val height: Float,
    val centerLat: Double,
    val centerLng: Double,
    val halfDeg: Double,
) {
    private val scale: Float = run {
        val mapW = width
        val mapH = height * MAP_HEIGHT_RATIO
        minOf(mapW, mapH) / (2f * halfDeg.toFloat())
    }

    fun project(lat: Double, lng: Double, lift: Double): Offset {
        val x = width / 2f + ((lng - centerLng) * scale).toFloat()
        // lift 为 Double、LIFT_PX 为 Float：乘积是 Double，Offset 纵坐标要求 Float；
        // 显式 toFloat 收口到 Float，不在表达式里混宽双精度。
        val y = height * MAP_VERTICAL_RATIO - ((lat - centerLat) * scale).toFloat() - (lift * LIFT_PX).toFloat()
        return Offset(x, y)
    }

    /** 屏幕点反投影到经纬度锚点；越界返 null，交粒子退回屏幕空间积分。 */
    fun unproject(offset: Offset): GroundAnchor? {
        val lat = centerLat - (offset.y - height * MAP_VERTICAL_RATIO) / scale.toDouble()
        val lng = centerLng + (offset.x - width / 2f) / scale.toDouble()
        return if (lat in -90.0..90.0 && lng in -180.0..180.0) GroundAnchor(lat, lng) else null
    }
}

private fun projAnchor(
    model: BattleSandboxModel.SandboxModel,
    width: Float,
    height: Float,
    offset: Offset,
): GroundAnchor? {
    val half = (model.focusRadiusKm * 1000.0 / METERS_PER_DEG).coerceIn(HALF_DEG_MIN, HALF_DEG_MAX)
    return SandboxProjection(width, height, model.focusLat, model.focusLng, half).unproject(offset)
}

/**
 * 点击命中判定：把部队落点 / 胜负目标 / 聚焦中心按同一投影折算到屏幕，
 * 落点距标记半径 + 命中余量内记为命中，返回标记名；空地返 null，交墨爆分支。
 */
private fun findHitPlacement(
    model: BattleSandboxModel.SandboxModel?,
    snapshot: BattleSandboxModel.SandboxTurn?,
    terrain: SandboxTerrain?,
    width: Float,
    height: Float,
    offset: Offset,
    density: Density,
): String? = with(density) {
    // 顶层纯函数无 DrawScope/PointerInputScope 接收者，Dp.toPx 必须显式带 Density 作用域。
    val half = ((model?.focusRadiusKm ?: DEFAULT_FOCUS_RADIUS_KM) * 1000.0 / METERS_PER_DEG)
        .coerceIn(HALF_DEG_MIN, HALF_DEG_MAX)
    val proj = SandboxProjection(
        width, height,
        model?.focusLat ?: 0.0,
        model?.focusLng ?: 0.0,
        half,
    )
    val slack = HIT_SLACK_DP.dp.toPx()
    snapshot?.placements?.forEach { placement ->
        if (!placement.hasCoordinate) return@forEach
        val lat = placement.lat ?: return@forEach
        val lng = placement.lng ?: return@forEach
        val lift = groundLift(terrain?.field, lat, lng)
        val pos = proj.project(lat, lng, lift)
        val radius = ARMY_DOT_RADIUS_DP.dp.toPx() +
            (placement.strengthAfter.coerceAtLeast(0.0).toFloat() / 100f) * 3.dp.toPx()
        if ((pos - offset).getDistance() <= radius + slack) return placement.label
    }
    model?.let {
        val center = proj.project(it.focusLat, it.focusLng, 0.0)
        if ((center - offset).getDistance() <= CENTER_RADIUS_DP.dp.toPx() + slack) return it.title
        val oLat = it.objectiveLat
        val oLng = it.objectiveLng
        if (oLat != null && oLng != null) {
            val objective = proj.project(oLat, oLng, 0.0)
            if ((objective - offset).getDistance() <= OBJECTIVE_RING_DP.dp.toPx() + slack) return "胜负目标"
        }
    }
    return null
}

/** 沙盘一帧总绘：底衬 → 隆起地形 → 路线 → 落点 → 标签 → 墨爆 → 降级提示。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSandbox(
    model: BattleSandboxModel.SandboxModel?,
    snapshot: BattleSandboxModel.SandboxTurn?,
    terrain: SandboxTerrain?,
    terrainNotice: String?,
    burst: InkBurstController,
    colors: SandboxSkinColors,
    selectedLabel: String? = null,
    particlesEnabled: Boolean = true,
) {
    drawRect(colors.paperBase)
    val half = ((model?.focusRadiusKm ?: DEFAULT_FOCUS_RADIUS_KM) * 1000.0 / METERS_PER_DEG)
        .coerceIn(HALF_DEG_MIN, HALF_DEG_MAX)
    val proj = SandboxProjection(
        size.width,
        size.height,
        model?.focusLat ?: 0.0,
        model?.focusLng ?: 0.0,
        half,
    )

    if (terrain != null && !terrain.missingAll) {
        drawRelief(terrain, proj, colors)
    } else {
        // 平面兜底：浮起纸底 wash + 聚焦圈，不露白；高程缺件不绘隆起三角。
        drawCircle(
            colors.paperRaised,
            center = Offset(size.width / 2f, size.height * MAP_VERTICAL_RATIO),
            radius = size.minDimension * 0.32f,
            alpha = 0.6f,
        )
    }

    // 聚焦中心金环。
    if (model != null) {
        val center = proj.project(model.focusLat, model.focusLng, 0.0)
        drawCircle(colors.gold2, center = center, radius = CENTER_RADIUS_DP.dp.toPx() * 0.8f, alpha = 0.9f)
    }

    // 胜负目标金环。
    val objectiveLat = model?.objectiveLat
    val objectiveLng = model?.objectiveLng
    if (objectiveLat != null && objectiveLng != null) {
        val objective = proj.project(objectiveLat, objectiveLng, 0.0)
        drawCircle(
            colors.gold2,
            center = objective,
            radius = OBJECTIVE_RING_DP.dp.toPx(),
            style = Stroke(width = 1.6.dp.toPx()),
            alpha = 0.95f,
        )
    }

    snapshot?.routes?.forEach { route -> drawRoute(route, terrain?.field, proj) }

    val labels = ArrayList<TerrainLabelInput>()
    snapshot?.placements?.forEach { placement ->
        if (!placement.hasCoordinate) return@forEach
        // hasCoordinate 跨属性不能 smart cast：先落局部非空 lat/lng，去掉经纬度强解包。
        val lat = placement.lat ?: return@forEach
        val lng = placement.lng ?: return@forEach
        val color = TerrainFactionPalette.colorOf(placement.sideId, placement.ordinal)
        val lift = groundLift(terrain?.field, lat, lng)
        val pos = proj.project(lat, lng, lift)
        val radius = ARMY_DOT_RADIUS_DP.dp.toPx() +
            (placement.strengthAfter.coerceAtLeast(0.0).toFloat() / 100f) * 3.dp.toPx()
        if (placement.dead) {
            drawCircle(color, center = pos, radius = radius, alpha = 0.35f, style = Stroke(width = 1.dp.toPx()))
        } else {
            drawCircle(color, center = pos, radius = radius, alpha = 0.92f)
        }
        // 命中选中：金虚环包一圈，不改变部队本色，只标出当前点中的标记。
        if (placement.label == selectedLabel) {
            drawCircle(
                colors.gold2,
                center = pos,
                radius = radius + 6.dp.toPx(),
                style = Stroke(
                    width = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
                ),
            )
        }
        labels += TerrainLabelInput(
            id = "army:${placement.sideId}:${placement.label}",
            name = placement.label,
            kind = CampaignMarkerKind.ARMY,
            anchor = pos,
            baseWidth = placement.label.length * LABEL_CHAR_DP.dp.toPx().toDouble(),
            baseHeight = LABEL_TEXT_SP.sp.toPx().toDouble(),
            color = color,
        )
    }

    if (model != null) {
        labels += TerrainLabelInput(
            id = "center:${model.title}",
            name = model.title,
            kind = CampaignMarkerKind.CENTER,
            anchor = proj.project(model.focusLat, model.focusLng, 0.0),
            baseWidth = model.title.length * LABEL_CHAR_DP.dp.toPx().toDouble(),
            baseHeight = LABEL_TEXT_SP.sp.toPx().toDouble(),
            color = colors.gold2,
        )
    }
    val placed = TerrainLabelLayer.plan(labels, size.width, size.height, SANDBOX_ZOOM)
    drawLabels(placed, colors)

    if (particlesEnabled) {
        drawBurst(burst, terrain?.field, proj, colors)
    }

    val notices = buildList {
        terrainNotice?.let { add(it) }
        when {
            model?.turns.isNullOrEmpty() -> add("无回合推演记录，沙盘按名册初始态势绘制")
            snapshot?.placements?.none { it.hasCoordinate } == true -> add("名册缺部队坐标，未绘部队点位")
        }
        addAll(model?.degraded.orEmpty())
    }
    notices.take(NOTICE_MAX_LINES).forEachIndexed { index, notice -> drawNotice(notice, index, colors) }
}

/** 逐三角填充：晕渲系数 × 法线光照系数三顶点平均；背面三角跳过。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRelief(
    terrain: SandboxTerrain,
    proj: SandboxProjection,
    colors: SandboxSkinColors,
) {
    val projected = terrain.vertices.map { v ->
        val lng = terrain.west + v.x * (terrain.east - terrain.west)
        val lat = terrain.north - v.y * (terrain.north - terrain.south)
        proj.project(lat, lng, v.z)
    }
    for (i in terrain.indices.indices step 3) {
        val a = terrain.indices[i]
        val b = terrain.indices[i + 1]
        val c = terrain.indices[i + 2]
        val pa = projected[a]
        val pb = projected[b]
        val pc = projected[c]
        val coeff = shadeCoefficient(terrain, a, b, c)
        val lit = shadeLighting(terrain, a, b, c)
        val combined = (coeff * lit).coerceIn(0.0, 1.0)
        val path = Path().apply {
            moveTo(pa.x, pa.y)
            lineTo(pb.x, pb.y)
            lineTo(pc.x, pc.y)
            close()
        }
        drawPath(path, reliefColor(combined, colors))
    }
}

/** 行军路线：全程淡线打底，已推进段亮线；退却线虚线；缺坐标点列由上层折线装配层剔除。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRoute(
    route: BattleSandboxModel.SandboxRoute,
    field: TerrainElevationField?,
    proj: SandboxProjection,
) {
    val pts = route.waypoints.map { wp ->
        val lift = groundLift(field, wp.lat, wp.lng)
        proj.project(wp.lat, wp.lng, lift)
    }
    if (pts.size < 2) return
    val color = if (route.sideOrdinal < 0) {
        TerrainFactionPalette.neutralColor()
    } else {
        TerrainFactionPalette.colorOf(route.sideId, route.sideOrdinal)
    }
    val effect = if (route.retreat) {
        PathEffect.dashPathEffect(
            floatArrayOf(ROUTE_DASH_ON_DP.dp.toPx(), ROUTE_DASH_OFF_DP.dp.toPx()),
            0f,
        )
    } else {
        null
    }
    pts.zipWithNext { a, b ->
        drawPath(
            Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y) },
            color,
            alpha = ROUTE_FADED_ALPHA,
            style = Stroke(width = ROUTE_STROKE_DP.dp.toPx(), pathEffect = effect),
        )
    }
    val reached = route.reachedIndex.coerceIn(0, pts.size - 1)
    for (i in 0 until reached) {
        drawPath(
            Path().apply { moveTo(pts[i].x, pts[i].y); lineTo(pts[i + 1].x, pts[i + 1].y) },
            color,
            alpha = ROUTE_ALPHA,
            style = Stroke(width = ROUTE_STROKE_DP.dp.toPx(), pathEffect = effect),
        )
    }
}

/** 标注文字上屏：底衬茶玻 + 势力色细描边 + 纸白描字，起伏地形上可读；避让由内核排出。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabels(
    placed: List<TerrainLabelPlaced>,
    colors: SandboxSkinColors,
) {
    val paint = android.graphics.Paint().apply {
        color = colors.paperBase.toArgb()
        textSize = with(this@drawLabels) { LABEL_TEXT_SP.sp.toPx() }
        isAntiAlias = true
        textAlign = android.graphics.Paint.Align.CENTER
    }
    placed.forEach { label ->
        val width = label.rectRight - label.rectLeft
        val height = label.rectBottom - label.rectTop
        if (width <= 0f || height <= 0f) return@forEach
        val topLeft = Offset(label.rectLeft, label.rectTop)
        val size = androidx.compose.ui.geometry.Size(width, height)
        drawRoundRect(
            color = colors.surfaceOverlay,
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(LABEL_CORNER_DP.dp.toPx()),
        )
        drawRoundRect(
            color = label.color,
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(LABEL_CORNER_DP.dp.toPx()),
            style = Stroke(width = LABEL_BORDER_DP.dp.toPx()),
        )
        val centerX = (label.rectLeft + label.rectRight) / 2f
        val centerY = (label.rectTop + label.rectBottom) / 2f
        val baseline = centerY - (paint.descent() + paint.ascent()) / 2f
        drawContext.canvas.nativeCanvas.drawText(label.displayName, centerX, baseline, paint)
    }
}

/** 墨爆粒子叠印：墨色颗粒为主，高活力粒带金辉芯；锚点粒子按高度场贴地吸附坡面。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBurst(
    burst: InkBurstController,
    field: TerrainElevationField?,
    proj: SandboxProjection,
    colors: SandboxSkinColors,
) {
    burst.aliveParticles().forEach { ink ->
        val p = ink.particle
        val lifeTotal = (p.lifeMs + p.ageMs).coerceAtLeast(1L)
        val fade = (p.lifeMs.toDouble() / lifeTotal).coerceIn(0.0, 1.0)
        val radius = ((PARTICLE_BASE_RADIUS_DP + PARTICLE_ENERGY_RADIUS_DP * ink.energy) * fade).toFloat()
        if (radius <= 0.5f) return@forEach
        // 锚点非空 → 锚点经纬度按高度场隆起重新投影，叠加积分局部偏移；锚点为空取屏幕积分坐标。
        val anchor = ink.anchor
        val pos = if (anchor == null) {
            Offset(p.x.toFloat(), p.y.toFloat())
        } else {
            val lift = groundLift(field, anchor.lat, anchor.lng)
            val ground = proj.project(anchor.lat, anchor.lng, lift)
            Offset(ground.x + (p.x - ink.originX).toFloat(), ground.y + (p.y - ink.originY).toFloat())
        }
        drawCircle(colors.particleInk, center = pos, radius = radius, alpha = (0.85f * fade).toFloat())
        if (ink.energy > 0.78) {
            drawCircle(colors.particleGold, center = pos, radius = radius * 0.45f, alpha = (0.6f * fade).toFloat())
        }
    }
}

/** 锚点经纬度 → 高度场归一隆起位移；采样失败回落 0。 */
private fun groundLift(field: TerrainElevationField?, lat: Double, lng: Double): Double {
    field ?: return 0.0
    val sample = field.sampleAt(lat, lng)
    val height = (sample as? TerrainSample.Sampled)?.height ?: return 0.0
    return when (val disp = field.reliefDisplacement(height)) {
        is DisplacementResult.Ok -> disp.displacement
        is DisplacementResult.InsufficientData -> 0.0
    }
}

// ── 光照口径（复用 X32 晕渲 × Lambert + 环境光）─────────────────────────────

/** 顶点 → 格点受光系数：u/v 回行列序号，钳到格内；三顶点取平均。 */
private fun shadeCoefficient(terrain: SandboxTerrain, vararg ids: Int): Double {
    var sum = 0.0
    ids.forEach { id ->
        val v = terrain.vertices[id]
        val col = (v.x * (terrain.cols - 1)).roundToInt().coerceIn(0, terrain.cols - 1)
        val row = (v.y * (terrain.rows - 1)).roundToInt().coerceIn(0, terrain.rows - 1)
        val cell = terrain.cells.getOrElse(row) { emptyList() }.getOrElse(col) { null }
        sum += cell?.coefficient ?: 0.5
    }
    return sum / ids.size
}

/** 顶点 → 法线光照系数：复用晕渲格点坡度 / 坡向重建局部法线，与斜射太阳光点积得 Lambert。 */
private fun shadeLighting(terrain: SandboxTerrain, vararg ids: Int): Double {
    var sum = 0.0
    ids.forEach { id ->
        val v = terrain.vertices[id]
        val col = (v.x * (terrain.cols - 1)).roundToInt().coerceIn(0, terrain.cols - 1)
        val row = (v.y * (terrain.rows - 1)).roundToInt().coerceIn(0, terrain.rows - 1)
        val cell = terrain.cells.getOrElse(row) { emptyList() }.getOrElse(col) { null }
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

/** 晕渲系数 → 颜色：0 暗部浮起纸面，1 受光暖金；中段过渡不跳色。 */
private fun reliefColor(coeff: Double, colors: SandboxSkinColors): Color {
    val t = coeff.coerceIn(0.0, 1.0).toFloat()
    return lerp(colors.paperRaised, colors.gold2, t)
}

/** 顶层提示文案：缺数据 / 残缺说明，压在地形层左上，不遮挡中心标记。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNotice(
    text: String,
    index: Int,
    colors: SandboxSkinColors,
) {
    val paint = android.graphics.Paint().apply {
        color = colors.textSecondary.toArgb()
        textSize = NOTICE_TEXT_SP.sp.toPx()
        isAntiAlias = true
    }
    val y = NOTICE_PAD_DP.dp.toPx() + index * NOTICE_LINE_SP.sp.toPx()
    drawContext.canvas.nativeCanvas.drawText(text, NOTICE_PAD_DP.dp.toPx(), y, paint)
}

// ── 口径常量（与 X32 地形件同档）───────────────────────────────────────────

/** 一纬度弧长（米）：111.32km，聚焦半径换算用（对齐 TerrainSampler 口径）。 */
private const val METERS_PER_DEG: Double = 111_320.0

/** 聚焦半径换算半宽（度）上下钳制：防极窄 / 极宽补丁把网格压退化。 */
private const val HALF_DEG_MIN: Double = 0.2
private const val HALF_DEG_MAX: Double = 12.0

/** 默认聚焦半径（公里）：名册 focus 缺记时的兜底视野。 */
private const val DEFAULT_FOCUS_RADIUS_KM: Double = 50.0

/** 沙盘投影地图高占比与纵向中心比。 */
private const val MAP_HEIGHT_RATIO: Float = 0.7f
private const val MAP_VERTICAL_RATIO: Float = 0.56f

/** 高程隆起展示倍率（dp）：归一化位移上屏抬升量，仅展示层拉伸，水平位置与高程取数不变。 */
private const val LIFT_PX: Float = 56f

/** 中心标记 / 目标金环 / 阵营棋子圆点半径（dp）。 */
private const val CENTER_RADIUS_DP: Int = 7
private const val OBJECTIVE_RING_DP: Int = 10
private const val ARMY_DOT_RADIUS_DP: Int = 4

/** 标记命中余量（dp）：手指落点与标记圆心的容差，大于标记半径，避免要点正中才选中。 */
private const val HIT_SLACK_DP: Int = 12

/** 标注标签字号（sp）、单字估算宽（dp）、底衬圆角（dp）与描边宽（dp）。 */
private const val LABEL_TEXT_SP: Int = 11
private const val LABEL_CHAR_DP: Int = 6
private const val LABEL_CORNER_DP: Int = 4
private const val LABEL_BORDER_DP: Int = 1

/** 行军路线线宽（dp）、退却虚线实 / 虚段（dp）。 */
private const val ROUTE_STROKE_DP: Int = 2
private const val ROUTE_DASH_ON_DP: Int = 7
private const val ROUTE_DASH_OFF_DP: Int = 5

/** 路线已推进段 / 全程打底透明度。 */
private const val ROUTE_ALPHA: Float = 0.85f
private const val ROUTE_FADED_ALPHA: Float = 0.22f

/** 墨粒基础半径（dp）与活力附加半径（dp）。 */
private const val PARTICLE_BASE_RADIUS_DP: Float = 1.8f
private const val PARTICLE_ENERGY_RADIUS_DP: Float = 1.6f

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

/** 提示文案字号（sp）、行高（sp）与边距（dp）。 */
private const val NOTICE_TEXT_SP: Int = 12
private const val NOTICE_LINE_SP: Int = 16
private const val NOTICE_PAD_DP: Int = 14
private const val NOTICE_MAX_LINES: Int = 4

/** 沙盘标签排布缩放档：战役近场视野档，军队标签不被阈值压制。 */
private const val SANDBOX_ZOOM: Int = 8
