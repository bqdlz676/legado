package io.legado.app.ui.map.sandbox

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.delay
import kotlin.math.ln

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
 */
@Composable
fun SandboxScreenHost(
    scene: SandboxScene? = null,
    interaction: SandboxInteraction = remember { SandboxInteraction() },
    rig: CameraRig = remember { CameraRig(focus = LatLng(33.5, 117.2)) },
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    var tick by remember { mutableStateOf(0L) }
    // 帧驱动令牌：每次起惯性/转场自增一次，LaunchedEffect 据此启动一轮逐帧推进。
    var motionToken by remember { mutableStateOf(0) }
    // 心斋三境（庄子·人间世「唯道集虚。虚者，心斋也」）：醒 → 虚 → 忘 → 化，静置驱动。
    val xiaoyao = remember { XiaoyaoState() }
    var zhai by remember { mutableStateOf(ZhaiPhase.AWAKE) }
    // 任一触摸：心斋归零（模型计时清零），若正处虚 / 忘 / 化则立刻回「醒」——触物为春。
    val touchWake: () -> Unit = {
        xiaoyao.touch()
        if (zhai != ZhaiPhase.AWAKE) zhai = ZhaiPhase.AWAKE
    }
    // chrome 透明度：入「虚」即隐去顶栏 / 时间轴（无功无名），一触回暖。
    val chromeAlpha by animateFloatAsState(
        targetValue = if (zhai == ZhaiPhase.AWAKE) 1f else 0f,
        animationSpec = tween(durationMillis = CHROME_FADE_MS),
        label = "sandbox-chrome-fade",
    )

    val campaign = rememberCampaignTerrain()
    LaunchedEffect(campaign) { campaign?.let { rig.focus = it.focus } }
    // 外部注入场景（截图测试灌自定义高程/尾迹）优先；未注入时按战役→DEM→平面内部装配兜底。
    val fallbackScene = rememberSandboxScene(campaign)
    val activeScene = scene ?: fallbackScene
    val labelPaint = remember { Paint().apply { typeface = Typeface.SERIF } }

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

    // 帧驱动：只在惯性 / 转场期间逐帧推进，静止即退出，不做常驻空转（省电，也避免无谓重组）。
    LaunchedEffect(motionToken) {
        if (motionToken == 0) return@LaunchedEffect
        var last = 0L
        while (rig.isSettling) {
            withFrameNanos { now ->
                val dt = if (last == 0L) {
                    GESTURE_FALLBACK_DT
                } else {
                    ((now - last) / 1e9).toFloat().coerceIn(0f, 0.05f)
                }
                last = now
                if (dt > 0f) rig.update(dt.toDouble())
                tick++
            }
        }
    }

    // 心斋计时：每 500ms 向逍遥态问一次境（纯 JVM 计时；最粗的门槛 8s，半秒粒度足够）。
    LaunchedEffect(Unit) {
        while (true) {
            delay(XIAOYAO_POLL_MS)
            // 有己则不能化：还选着棋子（有待于己）时模型停在「忘」，不入物化。
            val p = xiaoyao.update(hasSelection = interaction.selectedPieceId != null)
            if (p != zhai) zhai = p
        }
    }

    // 物化（庄周梦蝶）：静置到「化」后镜头极慢自转；任一触摸把 zhai 打回「醒」即取消本 effect。
    LaunchedEffect(zhai) {
        if (zhai != ZhaiPhase.HUA) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9).toFloat().coerceIn(0f, 0.05f)
                last = now
                if (dt > 0f) rig.rotateBy(DRIFT_YAW_DEG_PER_SEC * dt.toDouble(), 0.0)
                tick++
            }
        }
    }

    // 页面进场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter)
            .pointerInput(Unit) {
                // 末段实测速度：EMA 滤抖，松手按这个速度起惯性（GOTY 手感层）。
                var lastNanos = 0L
                var vYaw = 0f
                var vTilt = 0f
                var vZoom = 0f
                detectTransformGestures { _, pan, zoom, _ ->
                    // 任一触摸：心斋归零。
                    touchWake()
                    val now = System.nanoTime()
                    val dt = if (lastNanos == 0L) {
                        GESTURE_FALLBACK_DT
                    } else {
                        ((now - lastNanos) / 1e9).toFloat().coerceIn(0.001f, 0.05f)
                    }
                    // 手指一落立刻掐掉惯性与转场：手感第一原则是永远听手指的。
                    rig.cancelMotion()
                    val twoFinger = zoom != 1.0f
                    if (twoFinger) {
                        // 双指捏合 → 缩放；双指同滑 → 平移并锁旋转。
                        rig.pinchZoom(zoom.toDouble())
                        rig.panBy((pan.x * PAN_SPEED_KM).toDouble(), (pan.y * PAN_SPEED_KM).toDouble())
                        val instZoom = (ln(zoom.toDouble()) / dt).toFloat()
                        vZoom = vZoom * (1 - VELOCITY_EMA) + instZoom * VELOCITY_EMA
                        vYaw = 0f
                        vTilt = 0f
                    } else {
                        // 单指拖动 → 旋转；1:1 跟手，任何平滑都会让手觉得画面黏在糖浆里。
                        rig.rotateBy((pan.x * ROTATE_SPEED_DEG).toDouble(), (pan.y * ROTATE_SPEED_DEG).toDouble())
                        val instYaw = pan.x * ROTATE_SPEED_DEG / dt
                        val instTilt = pan.y * ROTATE_SPEED_DEG / dt
                        vYaw = vYaw * (1 - VELOCITY_EMA) + instYaw * VELOCITY_EMA
                        vTilt = vTilt * (1 - VELOCITY_EMA) + instTilt * VELOCITY_EMA
                        vZoom = 0f
                    }
                    lastNanos = now
                    interaction.zoomDuringPlay()
                    tick++
                }
                // detectTransformGestures 返回即所有指针抬起——这里才是真正的「松手」时刻。
                if (lastNanos != 0L && (System.nanoTime() - lastNanos) / 1e9f < RELEASE_IDLE_SEC) {
                    if (vZoom != 0f) rig.flingZoom(vZoom.toDouble())
                    if (vYaw != 0f || vTilt != 0f) rig.flingRotate(vYaw.toDouble(), vTilt.toDouble())
                    motionToken++
                }
                // 双指平移会把旋转锁住，抬手必须解锁——否则此后单指旋转永久失效（旧实现漏了这步）。
                rig.endPan()
            }
            .pointerInput(Unit) {
                // 轻按 / 长按前按一并把心斋打回「醒」；双击空地走弹簧回默认位，不瞬移。
                detectTapGestures(
                    onPress = { touchWake() },
                    onTap = { touchWake() },
                    onDoubleTap = {
                        touchWake()
                        rig.resetAnimated()
                        motionToken++
                    },
                )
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

        // 顶栏：无背景，字浮画面上方；标题取战役 JSON，夸张倍数与实测高程由 minEl/maxEl 读出。
        if (!interaction.theaterMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .graphicsLayer { alpha = chromeAlpha }
                    .padding(ComponentTokens.spaceXl),
            ) {
                BasicText(
                    text = campaign?.title ?: "春秋沙盘",
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                campaign?.let { meta ->
                    BasicText(
                        text = "垂直夸张 ${SandboxConfig.CAMPAIGN_EXAGGERATION_TAG}× · " +
                            "实测 ${meta.minEl.toInt()}–${meta.maxEl.toInt()}m",
                        style = TextStyle(
                            color = Color(palette.gold1),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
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
                    .graphicsLayer { alpha = chromeAlpha }
                    .padding(ComponentTokens.spaceXl),
            ) {
                // 阶段点优先取战役 JSON `phases`；缺阶段定义时按总回合等分兜底，总回合缺失则不画伪点。
                val timelinePhases = campaign?.phases.orEmpty().ifEmpty {
                    SandboxTimeline.fallbackPhases(
                        totalRounds = campaign?.durationRounds ?: 0,
                        segmentCount = SandboxConfig.FALLBACK_PHASE_SEGMENTS,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = "回合 ${interaction.turn.toInt()}",
                        style = TextStyle(
                            color = Color(palette.gold1),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Spacer(Modifier.width(ComponentTokens.spaceLg))
                    PhaseDots(interaction, timelinePhases)
                }
                Spacer(Modifier.height(ComponentTokens.spaceMd))
                TimelineLine(interaction.turn, campaignRounds = campaign?.durationRounds ?: 0)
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
                    fontFamily = InkFonts.composeFamily,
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
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.graphicsLayer(scaleX = exitScale, scaleY = exitScale),
        )
    }
}

@Composable
private fun PhaseDots(interaction: SandboxInteraction, phases: List<CampaignPhase>) {
    val palette = LocalSkin.current.palette
    // 阶段铜点由战役阶段边界驱动：按当前回合派生点亮段，其余暗；空表不画点，金线时间轴保留。
    val activeIndex = SandboxTimeline.phaseIndexForTurn(interaction.turn, phases)
    Row {
        phases.forEachIndexed { index, _ ->
            val active = index == activeIndex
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
 * 默认场景：战役 JSON 栅格优先；未读到时回落 DEM 缓存。
 *
 * 首帧不阻塞：组合期只拿已就位的占位高程（无战役、缓存未命中即 [TerrainElevation.Flat]），
 * 战役栅格 / DEM 真值都走各自后台装载链路，回填后状态变更触发重组换高程；本函数不在
 * 组合期做同步解码。真实 DEM 解码链未闭合属已知项，不在本件改动。
 */
@Composable
private fun rememberSandboxScene(campaign: CampaignTerrain?): SandboxScene {
    val demElevation = rememberDemElevation(enabled = campaign == null)
    val elevation = campaign?.elevation ?: demElevation
    return remember(elevation, campaign) { defaultScene(elevation, campaign) }
}

/**
 * 订阅 DEM 缓存状态：组合期只读 [DemTerrainCache.peek]，不做同步解码；
 * 未命中时 [DemTerrainLoader.load] 在后台触发解码，写回后观察回调刷新本状态。
 *
 * [enabled] 为 false（战役栅格已就位）时不订阅、不触发后台解码，避免首帧与战役解析
 * 抢后台解码 / 内存；此时返回 Flat 占位，高程由战役栅格提供。
 */
@Composable
private fun rememberDemElevation(enabled: Boolean): TerrainElevation {
    val context = LocalContext.current
    var state by remember {
        mutableStateOf<TerrainElevation?>(
            if (enabled) DemTerrainCache.peek(DemTerrainLoader.ASSET_PATH) else null,
        )
    }
    DisposableEffect(context, enabled) {
        val unsubscribe = if (enabled) {
            DemTerrainLoader.load(context)
            DemTerrainCache.observe(DemTerrainLoader.ASSET_PATH) { state = it }
        } else {
            null
        }
        onDispose { unsubscribe?.invoke() }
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

/** 心斋入「虚」后 chrome 淡出时长：缓慢退场，不是「啪」地消失。 */
private const val CHROME_FADE_MS: Int = 900

/** 心斋轮询粒度：500ms 问一次模型当前境；只写变化值，不驱动重组。 */
private const val XIAOYAO_POLL_MS: Long = 500L

/** 物化自漂角速度：1.5°/s，一圈约四分钟——慢到看不出在转，才像天地自己在动。 */
private const val DRIFT_YAW_DEG_PER_SEC: Float = 1.5f

/** 末段测速的 EMA 系数：0.35 时约 3 帧收敛，既跟得上快甩又能滤掉单帧抖动。 */
private const val VELOCITY_EMA: Float = 0.35f

/** 首个手势事件没有上一帧时间戳，按一帧兜底折算速度，避免除零。 */
private const val GESTURE_FALLBACK_DT: Float = 1f / 60f

/** 松手判定：最后一个事件到抬手超过 80ms 视为停住再抬手，不起惯性，防止慢拖被甩飞。 */
private const val RELEASE_IDLE_SEC: Float = 0.08f
