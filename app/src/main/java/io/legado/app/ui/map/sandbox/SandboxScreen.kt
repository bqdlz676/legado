package io.legado.app.ui.map.sandbox

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.MapShellEntry
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.CancellationException

/**
 * 3D 沙盘自绘壳（ui/map/sandbox 独占，切片-06）。
 *
 * 本层不包裹 MaterialTheme、不取 Material colorScheme，背景 / 线条 / 按钮色全部从
 * [LocalSkin.current] 色板取色，间距 / 圆角收口到 [ComponentTokens]；地形三维渲染由 GL / Canvas
 * 渲染 pass 消费 [SandboxScene] 的核算结果，本壳只负责手势映射、时间轴与悬浮信息层。
 *
 * 为什么状态类是普通 JVM 对象：配额核算、判点、相机钳制都在纯 JVM 层可单测；
 * 壳层用一个帧节拍 [tick] 驱动重读模型，不在模型里塞 Compose 快照类型。
 *
 * 视觉口径（对齐 MyProfile / Replay 换肤样板）：
 *  - 绢帛暗底取色板 paperBase；副文茶褐取 textSecondary，暖金饰件取 gold1，深金描线取 gold3，
 *    朱砂进度点取 warn，暗底上的浅字取 paperRaised；
 *  - 进场复用 [rememberSpringEnter] / [springEnter] spring 落定；可点件按压走
 *    [InkMotion.pressSpring] 微缩放 + 金辉泛色，`indication = null` 不挂 Material ripple。
 *
 * 名著场景挂载（GAP-P0-20261218-03 小单1）：[literature] 注入或按 [bookKey] 读内置 assets，
 * 经 [LiteratureSceneAdapter] 单向只读映射成点 / 贴片槽 / 信息卡；不合并两套模型，不接季节、不做 3D 模型。
 */
@Composable
fun SandboxScreenHost(
    scene: SandboxScene? = null,
    interaction: SandboxInteraction = remember { SandboxInteraction() },
    rig: CameraRig = remember { CameraRig(focus = LatLng(33.5, 117.2)) },
    literature: LiteratureScene? = null,
    bookKey: String = LiteratureSceneLoader.DEFAULT_BOOK_KEY,
    /** 「回原文」回调：地点卡点击时带地点主键 / 章节 / 原典引文交回宿主；缺省为空不崩。 */
    onReturnToSource: ((MapShellEntry.SourceReturnRoute) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0L) }

    val campaign = rememberCampaignTerrain()
    LaunchedEffect(campaign) { campaign?.let { rig.focus = it.focus } }
    // 外部注入场景（截图测试灌自定义高程/尾迹）优先；未注入时按战役→DEM→平面内部装配兜底。
    val fallbackScene = rememberSandboxScene(campaign)
    val activeScene = scene ?: fallbackScene
    val labelPaint = remember { Paint().apply { typeface = Typeface.SERIF } }

    // ── 名著场景只读挂载（小单1）──────────────────────────────────────────────────
    // 注入场景优先（截图测试 / 后续书景路由）；未注入时按 bookKey 读内置 assets。
    // 两套模型只经 [LiteratureSceneAdapter] 单向映射，战役场景 [activeScene] 不受影响。
    val literatureState = rememberLiteratureScene(context, literature, bookKey)
    val litMarks = remember(literatureState) { LiteratureSceneAdapter.marks(literatureState) }
    val litSlots = remember(literatureState) { LiteratureSceneAdapter.patchSlots(literatureState) }
    var selectedPlaceId by remember { mutableStateOf<String?>(null) }
    // 场景切换（换书 / 注入新场景）时收起旧卡，避免上一处人物事件留在新场景上。
    LaunchedEffect(literatureState) { selectedPlaceId = null }
    val litCard = remember(literatureState, selectedPlaceId) {
        LiteratureSceneAdapter.card(literatureState, selectedPlaceId)
    }

    // 网格只在高程 / 焦点 / 档位变化时重建；姿态变化只重投影。
    val shortSideDp = minOf(
        LocalConfiguration.current.screenWidthDp,
        LocalConfiguration.current.screenHeightDp,
    ).toFloat()
    var tier by remember { mutableStateOf(SandboxTerrainMeshBuilder.tierOf(shortSideDp)) }
    var slowFrames by remember { mutableStateOf(0) }
    val mesh = remember(activeScene.elevation, rig.focus, tier) {
        SandboxTerrainMeshBuilder.build(
            elevation = activeScene.elevation,
            focus = rig.focus,
            halfSpanDeg = SandboxConfig.TERRAIN_MESH_HALF_SPAN_DEG,
            tier = tier,
        )
    }

    // 页面进场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    // 单指拖动 → 旋转；双指捏合 → 缩放；双指同滑 → 平移并锁旋转。
                    val twoFinger = zoom != 1.0f
                    if (twoFinger) {
                        rig.pinchZoom(zoom.toDouble())
                        rig.panBy((pan.x * PAN_SPEED_KM).toDouble(), (pan.y * PAN_SPEED_KM).toDouble())
                    } else {
                        rig.rotateBy((pan.x * ROTATE_SPEED_DEG).toDouble(), (pan.y * ROTATE_SPEED_DEG).toDouble())
                    }
                    interaction.zoomDuringPlay()
                    tick++
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { rig.reset(); tick++ })
            },
    ) {
        // 绢帛暗底 + 势力面 + 河流贴地 + 地形隆起 + 城池光柱 + 战役路线叠加；[tick] 驱动帧节拍。
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameStart = System.nanoTime()
            with(MapSilkWeave) { drawDarkSilkBase() }
            drawSandboxPowers(activeScene, rig)
            drawSandboxRivers(activeScene, rig.focus)
            drawSandboxTerrain(mesh, rig)
            drawSandboxCities(activeScene, rig, System.currentTimeMillis(), labelPaint)
            drawSandboxTrails(activeScene, rig)

            val elapsedMs = (System.nanoTime() - frameStart) / 1_000_000.0
            if (elapsedMs > SandboxConfig.FRAME_BUDGET_MS.toDouble()) {
                slowFrames += 1
                if (slowFrames >= SLOW_FRAME_THRESHOLD && tier != SandboxMeshTier.LOW) {
                    tier = tier.downTier()
                    slowFrames = 0
                    tick++
                }
            } else {
                slowFrames = 0
            }
        }

        // 名著场景只读叠加层：地点点 + 贴片槽 + 人物/事件信息卡；无场景时整层不渲染。
        if (literatureState != null && literatureState.usable) {
            LiteratureOverlay(
                marks = litMarks,
                slots = litSlots,
                card = litCard,
                onMarkTap = { selectedPlaceId = it },
                onDismiss = { selectedPlaceId = null },
                onLongPressDetail = { id ->
                    selectedPlaceId = id
                    interaction.showDetail(id)
                },
                onReturnToSource = onReturnToSource,
                context = context,
            )
        }

        // 恒在「回原文」（MAP-ENTER-01 F4）：地点卡收起时仍常驻沙盘右上；未选中取场景默认锚点。
        // 宿主未接回调（onReturnToSource 为空）不渲染；剧场模式归入「退出剧场」唯一出口，不重复出口。
        val persistentReturnSource = onReturnToSource
        if (persistentReturnSource != null && !interaction.theaterMode) {
            val persistentRoute = SourceRouteSelector.resolve(litCard, literatureState, bookKey)
            PersistentReturnSourceButton(
                route = persistentRoute,
                onReturnToSource = persistentReturnSource,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(ComponentTokens.space2Xl),
            )
        }

        // 顶栏：无背景，字浮画面上方；标题取战役 JSON，夸张倍数与实测高程由 minEl/maxEl 读出。
        if (!interaction.theaterMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(ComponentTokens.spaceXl),
            ) {
                BasicText(
                    text = campaign?.title ?: "春秋沙盘",
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                campaign?.let { meta ->
                    BasicText(
                        text = "垂直夸张 ${SandboxConfig.CAMPAIGN_EXAGGERATION_TAG}× · " +
                            "实测 ${meta.minEl.toInt()}–${meta.maxEl.toInt()}m",
                        style = TextStyle(
                            color = Color(palette.gold1),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
            }
        }

        // 底部金线时间轴 + 阶段铜点；剧场模式下整层锁定隐藏。
        if (!interaction.theaterMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(ComponentTokens.spaceXl),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = "回合 ${interaction.turn.toInt()}",
                        style = TextStyle(
                            color = Color(palette.gold1),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                    Spacer(Modifier.width(ComponentTokens.spaceLg))
                    PhaseDots(interaction)
                }
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                TimelineLine(interaction.turn, campaignRounds = 30)
            }
        } else {
            // 剧场模式唯一出口：左下角半透明「退出剧场」；按压微缩放 + 金辉泛色，不挂 Material ripple。
            TheaterExitButton(
                interaction = interaction,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }

        // 悬浮信息卡：3 秒自动消失（超时回收由 interaction.update 驱动）。
        interaction.update()?.let { card ->
            BasicText(
                text = "${card.title}｜${card.body}",
                style = TextStyle(
                    color = Color(palette.paperRaised),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(ComponentTokens.spaceXl),
            )
        }
    }
}

/** 剧场退出按钮：按压走 [InkMotion.pressSpring] 微缩放 + 暖金辉泛色；点击回调仍为 [SandboxInteraction.exitTheater]。 */
@Composable
private fun TheaterExitButton(interaction: SandboxInteraction, modifier: Modifier) {
    val palette = LocalSkin.current.palette
    val exitSource = remember { MutableInteractionSource() }
    val exitPressed by exitSource.collectIsPressedAsState()
    val exitScale by animateFloatAsState(
        targetValue = if (exitPressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "sandbox-exit-press",
    )
    Box(
        modifier = modifier
            .padding(ComponentTokens.spaceXl)
            .clickable(
                interactionSource = exitSource,
                indication = null,
            ) {
                interaction.exitTheater()
            },
    ) {
        if (exitPressed) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.glowWarm)),
            )
        }
        BasicText(
            text = "退出剧场",
            style = TextStyle(
                color = Color(palette.gold1),
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.graphicsLayer(scaleX = exitScale, scaleY = exitScale),
        )
    }
}

/**
 * 恒在「回原文」悬浮控件（MAP-ENTER-01 F4）：不依附地点卡，无选中锚点时也常驻沙盘。
 * 视觉口径与剧场退出 / 地点卡内回原文一致：色板走 [LocalSkin]，间距走 [ComponentTokens]，
 * 按压走 [InkMotion.pressSpring] 微缩放 + 金辉泛色，`indication = null` 不挂 Material ripple。
 * 热区 ≥48dp；路由异常回落不崩，协程取消异常按 DemTerrainLoader 先例先重抛。
 */
@Composable
private fun PersistentReturnSourceButton(
    route: MapShellEntry.SourceReturnRoute,
    onReturnToSource: ((MapShellEntry.SourceReturnRoute) -> Unit)?,
    modifier: Modifier,
) {
    val palette = LocalSkin.current.palette
    val returnSourceInteraction = remember { MutableInteractionSource() }
    val returnSourcePressed by returnSourceInteraction.collectIsPressedAsState()
    val returnSourceScale by animateFloatAsState(
        targetValue = if (returnSourcePressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "sandbox-persistent-return-press",
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = returnSourceInteraction,
                indication = null,
            ) {
                onReturnToSource?.let { callback ->
                    try {
                        callback.invoke(route)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                        // kill switch：回跳路由异常回落不崩，留在沙盘页。
                    }
                }
            }
            .background(Color(palette.surfaceOverlay))
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        if (returnSourcePressed) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f)),
            )
        }
        BasicText(
            text = "回原文",
            style = TextStyle(
                color = Color(palette.gold1),
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.graphicsLayer(scaleX = returnSourceScale, scaleY = returnSourceScale),
        )
    }
}

@Composable
private fun PhaseDots(interaction: SandboxInteraction) {
    val palette = LocalSkin.current.palette
    // 阶段铜点由战役阶段驱动；沙盘种子阶段点在时间轴下方，当前阶段点亮暖金，其余暗。
    Row {
        repeat(4) { index ->
            val active = interaction.currentPhaseLabel != null && index == 0
            Spacer(Modifier.width(ComponentTokens.spaceMd))
            Canvas(Modifier.size(ComponentTokens.spaceMd)) {
                drawCircle(
                    Color(if (active) palette.gold1 else palette.gold3),
                )
            }
        }
    }
}

@Composable
private fun TimelineLine(turn: Double, campaignRounds: Int) {
    val palette = LocalSkin.current.palette
    Canvas(Modifier.fillMaxWidth().height(ComponentTokens.spaceXs)) {
        drawLine(
            color = Color(palette.gold3),
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1f,
        )
        val progress = if (campaignRounds <= 0) 0f else (turn / campaignRounds).toFloat()
        drawCircle(
            color = Color(palette.warn),
            radius = 4f,
            center = Offset(size.width * progress.coerceIn(0f, 1f), size.height / 2 - 2f),
        )
    }
}

/**
 * 名著场景只读叠加层（小单1）：贴片槽 + 地点点 + 信息卡。
 * 视觉口径与既有沙盘壳一致：色板走 [LocalSkin]，间距走 [ComponentTokens]，不写裸 hex / 裸 dp；
 * 本层不接战役地形、不做 3D 模型、不接季节预设。
 */
@Composable
private fun LiteratureOverlay(
    marks: List<LiteratureMark>,
    slots: List<LiteraturePatchSlot>,
    card: LiteraturePlaceCard?,
    onMarkTap: (String) -> Unit,
    onDismiss: () -> Unit,
    onLongPressDetail: (String) -> Unit,
    onReturnToSource: ((MapShellEntry.SourceReturnRoute) -> Unit)? = null,
    context: Context,
) {
    val palette = LocalSkin.current.palette
    val density = LocalDensity.current
    // 贴片位图按 patchRef 解码一次；缺件 / 解码失败留 null，画描金占位槽。
    val bitmaps = remember(slots) {
        slots.associate { slot ->
            slot.patchRef to LiteratureSceneLoader.patchBitmap(context, slot.patchRef)
        }
    }
    val labelPaint = remember { Paint().apply { typeface = Typeface.SERIF } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(marks) {
                // 四边 24dp 防误触带：壳层把 dp 换算成像素后注入仲裁件；带内丢弃选点 / 详情。
                val edgePadPx = with(density) { 24.dp.toPx() }
                val thresholds = SandboxGestureThresholds.DEFAULT.copy(edgePadPx = edgePadPx)
                detectTapGestures(
                    onTap = { offset ->
                        val rx = offset.x / size.width.toFloat().coerceAtLeast(1f)
                        val ry = offset.y / size.height.toFloat().coerceAtLeast(1f)
                        val hit = LiteratureSceneAdapter.hitMark(marks, rx, ry)
                        try {
                            val decision = SandboxGestureArbiter.resolve(
                                SandboxGestureInput(
                                    x = offset.x,
                                    y = offset.y,
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                    pointerCount = 1,
                                    elapsedMs = thresholds.tapMaxMs,
                                    dx = 0f,
                                    dy = 0f,
                                    hitMarkId = hit?.id,
                                ),
                                thresholds,
                            )
                            when (decision.channel) {
                                SandboxGestureChannel.TAP_SELECT -> decision.markId?.let(onMarkTap)
                                SandboxGestureChannel.EDGE_GUARDED -> Unit // 边缘带丢弃选点
                                SandboxGestureChannel.LONG_PRESS_DETAIL,
                                SandboxGestureChannel.PINCH_ZOOM,
                                SandboxGestureChannel.DRAG_ROTATE,
                                SandboxGestureChannel.IGNORED -> if (hit == null) onDismiss()
                            }
                        } catch (_: Throwable) {
                            // kill switch：仲裁异常回落既有直连口径，不新增崩溃路径。
                            if (hit != null) onMarkTap(hit.id) else onDismiss()
                        }
                    },
                    onLongPress = { offset ->
                        val rx = offset.x / size.width.toFloat().coerceAtLeast(1f)
                        val ry = offset.y / size.height.toFloat().coerceAtLeast(1f)
                        val hit = LiteratureSceneAdapter.hitMark(marks, rx, ry)
                        try {
                            val decision = SandboxGestureArbiter.resolve(
                                SandboxGestureInput(
                                    x = offset.x,
                                    y = offset.y,
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                    pointerCount = 1,
                                    elapsedMs = thresholds.longPressMs,
                                    dx = 0f,
                                    dy = 0f,
                                    hitMarkId = hit?.id,
                                ),
                                thresholds,
                            )
                            when (decision.channel) {
                                SandboxGestureChannel.LONG_PRESS_DETAIL ->
                                    decision.markId?.let(onLongPressDetail)
                                SandboxGestureChannel.EDGE_GUARDED -> Unit // 边缘带丢弃详情
                                else -> Unit
                            }
                        } catch (_: Throwable) {
                            // kill switch：仲裁异常回落既有直连口径，不新增崩溃路径。
                            hit?.id?.let(onLongPressDetail)
                        }
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val slotSide = with(density) { ComponentTokens.space2Xl.toPx() }
            val slotCorner = with(density) { ComponentTokens.spaceSm.toPx() }
            slots.forEach { slot ->
                val cx = slot.nx * size.width
                val cy = slot.ny * size.height
                val rect = Rect(
                    cx - slotSide / 2,
                    cy - slotSide / 2,
                    cx + slotSide / 2,
                    cy + slotSide / 2,
                )
                val bmp: ImageBitmap? = bitmaps[slot.patchRef]?.asImageBitmap()
                if (bmp != null) {
                    drawImage(
                        bmp,
                        dstOffset = IntOffset(rect.left.toInt(), rect.top.toInt()),
                        dstSize = IntSize(rect.width.toInt(), rect.height.toInt()),
                    )
                } else {
                    // 贴片缺件兜底：描金圆角占位槽，不崩、不空白。
                    drawRoundRect(
                        color = Color(palette.gold3),
                        topLeft = Offset(rect.left, rect.top),
                        size = Size(rect.width, rect.height),
                        cornerRadius = CornerRadius(slotCorner, slotCorner),
                    )
                }
            }
            marks.forEach { mark ->
                val cx = mark.nx * size.width
                val cy = mark.ny * size.height
                drawCircle(
                    color = Color(palette.gold1),
                    radius = with(density) { 6.dp.toPx() },
                    center = Offset(cx, cy),
                )
                drawIntoCanvas { canvas ->
                    labelPaint.textSize = with(density) { 12.sp.toPx() }
                    labelPaint.color = Color(palette.textSecondary).toArgb()
                    canvas.nativeCanvas.drawText(
                        mark.name,
                        cx,
                        cy - with(density) { 10.dp.toPx() },
                        labelPaint,
                    )
                }
            }
        }

        // 信息卡：地点 + 人物 + 事件 + 出处；回原文按钮位预留，跳转路由归小单2。
        card?.let { info ->
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(ComponentTokens.spaceXl)
                    .background(Color(palette.surfaceOverlay))
                    .padding(ComponentTokens.spaceMd),
            ) {
                BasicText(
                    text = info.name,
                    style = TextStyle(
                        color = Color(palette.textPrimary),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                val meta = buildList {
                    info.sourceChapter?.let { add("第 ${it} 回") }
                    info.sourceQuote?.let { add(it) }
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    BasicText(
                        text = meta,
                        style = TextStyle(
                            color = Color(palette.textSecondary),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                if (info.persons.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceSm))
                    BasicText(
                        text = "人物：" + info.persons.joinToString("、") { it.name },
                        style = TextStyle(
                            color = Color(palette.gold1),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                if (info.events.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceSm))
                    val eventText = info.events.joinToString("、") { event ->
                        event.name + (event.yearNote?.let { note -> "（$note）" } ?: "")
                    }
                    BasicText(
                        text = "事件：$eventText",
                        style = TextStyle(
                            color = Color(palette.textSecondary),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                // 回原文：地点卡选中时常驻可见；点击把地点主键 / 章节 / 原典引文交回宿主路由。
                // 宿主未接路由（回调为空）时按钮仍在，点击不动作、不崩；路由异常回落同样不崩。
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                val returnSource = onReturnToSource
                val returnSourceInteraction = remember { MutableInteractionSource() }
                val returnSourcePressed by returnSourceInteraction.collectIsPressedAsState()
                val returnSourceScale by animateFloatAsState(
                    targetValue = if (returnSourcePressed) 0.96f else 1f,
                    animationSpec = InkMotion.pressSpring(),
                    label = "sandbox-return-source-press",
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = returnSourceInteraction,
                            indication = null,
                        ) {
                            if (returnSource != null) {
                                try {
                                    returnSource.invoke(
                                        MapShellEntry.SourceReturnRoute(
                                            placeId = info.placeId,
                                            sourceChapter = info.sourceChapter,
                                            sourceQuote = info.sourceQuote,
                                        ),
                                    )
                                } catch (_: Throwable) {
                                    // kill switch：回跳路由异常回落不崩，留在沙盘页。
                                }
                            }
                        }
                        .padding(horizontal = ComponentTokens.spaceMd),
                ) {
                    BasicText(
                        text = "回原文",
                        style = TextStyle(
                            color = Color(palette.gold1),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                        modifier = Modifier.graphicsLayer(scaleX = returnSourceScale, scaleY = returnSourceScale),
                    )
                    if (returnSourcePressed) {
                        Box(
                            Modifier.matchParentSize()
                                .background(Color(palette.gold1).copy(alpha = 0.10f)),
                        )
                    }
                }
            }
        }
    }
}

/** 名著场景取值：注入非空优先（测试截图 / 后续路由灌自定义场景）；否则按 bookKey 读内置资产。 */
@Composable
private fun rememberLiteratureScene(
    context: Context,
    injected: LiteratureScene?,
    bookKey: String,
): LiteratureScene? {
    // remember 必须无条件调用：注入与兜底两条分支不能改变 remember 调用次序。
    val loaded = remember(bookKey) { LiteratureSceneLoader.load(context, bookKey) }
    return injected ?: loaded
}

/** 默认场景：战役 JSON 栅格优先；未读到时回落 DEM 缓存；首帧 Flat 兜底。 */
@Composable
private fun rememberSandboxScene(campaign: CampaignTerrain?): SandboxScene {
    val demElevation = rememberDemElevation()
    val elevation = campaign?.elevation ?: demElevation
    return remember(elevation, campaign) { defaultScene(elevation, campaign) }
}

/**
 * 订阅 DEM 缓存状态：组合期只读 [DemTerrainCache.peek]，不做同步解码；
 * 未命中时 [DemTerrainLoader.load] 在后台触发解码，写回后观察回调刷新本状态。
 */
@Composable
private fun rememberDemElevation(): TerrainElevation {
    val context = LocalContext.current
    var state by remember {
        mutableStateOf<TerrainElevation?>(DemTerrainCache.peek(DemTerrainLoader.ASSET_PATH))
    }
    DisposableEffect(context) {
        DemTerrainLoader.load(context)
        val unsubscribe = DemTerrainCache.observe(DemTerrainLoader.ASSET_PATH) { state = it }
        onDispose { unsubscribe() }
    }
    return state ?: TerrainElevation.Flat
}

private fun defaultScene(elevation: TerrainElevation, campaign: CampaignTerrain?): SandboxScene =
    SandboxScene(
        powers = PowerLayer(SeedSandbox.powers),
        cities = SeedSandbox.cities,
        rivers = campaign?.rivers?.takeIf { it.isNotEmpty() } ?: SeedSandbox.rivers,
        sites = SeedSandbox.sites,
        chokes = SeedSandbox.chokes,
        trails = emptyList(),
        elevation = elevation,
    )

/** 网格档位向下降采样一步：HIGH → MID → LOW；LOW 不再下探。 */
private fun SandboxMeshTier.downTier(): SandboxMeshTier = when (this) {
    SandboxMeshTier.HIGH -> SandboxMeshTier.MID
    SandboxMeshTier.MID -> SandboxMeshTier.LOW
    SandboxMeshTier.LOW -> SandboxMeshTier.LOW
}

private const val ROTATE_SPEED_DEG: Float = 0.2f
private const val PAN_SPEED_KM: Float = 0.05f

/** 连续超帧预算的帧数阈值：达到才降一档，避免单帧抖动触发网格重建。 */
private const val SLOW_FRAME_THRESHOLD: Int = 3
