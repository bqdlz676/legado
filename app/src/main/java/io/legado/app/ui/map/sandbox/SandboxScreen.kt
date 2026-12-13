package io.legado.app.ui.map.sandbox

// F-73 冻结：本模块无具体规格，暂停扩写与新派单；须先出 ≥2 份候选规格→独立选型→再重做（审计 表四#6，U10 沙盘，待 D17 壳吸收后定去留）

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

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
    scene: SandboxScene = rememberSandboxScene(),
    interaction: SandboxInteraction = remember { SandboxInteraction() },
    rig: CameraRig = remember { CameraRig(focus = LatLng(35.6, 112.0)) },
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    var tick by remember { mutableStateOf(0L) }

    // 地形网格装配：纯 JVM 同步函数，只在高程数据 / 焦点 / 档位变化时重建；
    // yaw / tilt / distance 变化只触发每帧重投影，不重建顶点与索引（性能预算见接线-3D 回执）。
    val shortSideDp = minOf(
        LocalConfiguration.current.screenWidthDp,
        LocalConfiguration.current.screenHeightDp,
    ).toFloat()
    val tier = remember(shortSideDp) { SandboxTerrainMeshBuilder.tierOf(shortSideDp) }
    val mesh = remember(scene.elevation, rig.focus, tier) {
        SandboxTerrainMeshBuilder.build(
            elevation = scene.elevation,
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
            },
    ) {
        // 绢帛暗底 + 河流贴地 pass + 地形隆起网格 + 战役路线叠加；读取 [tick] 作为帧节拍，
        // 手势 / 模型变更后驱动本层重读状态。
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 暗绢底：墨底 + 纸白经纬与暖金细点（MapSilkWeave 程序化生成，不叠大图）。
            // 成员扩展：分发接收者 MapSilkWeave 隐式化（with），扩展接收者为外层 DrawScope。
            with(MapSilkWeave) {
                drawDarkSilkBase()
            }
            // 河流贴地 pass：样条逐点取 DEM 高度，流向箭头沿河道落地表（JVM 软渲染自绘）。
            drawSandboxRivers(scene, rig.focus)
            // 地形隆起：纯 JVM 网格经相机姿态正交投影，画家算法排序后逐三角 Lambert 填色。
            drawSandboxTerrain(mesh, rig)
            // 战役路线：暖金尾迹折线贴地压在地形晕渲之上。
            drawSandboxTrails(scene, rig)
        }

        // 顶栏：无背景，字浮画面上方（切片-07 同款顶栏口径，沙盘沿用）。
        if (!interaction.theaterMode) {
            BasicText(
                text = "春秋沙盘",
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(ComponentTokens.spaceXl),
            )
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

/** 默认场景：DEM 栅格订阅单例缓存；首帧 Flat 兜底，后台解码完成重组拿真值。 */
@Composable
private fun rememberSandboxScene(): SandboxScene {
    val elevation = rememberDemElevation()
    return remember(elevation) { defaultScene(elevation) }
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

private fun defaultScene(elevation: TerrainElevation): SandboxScene = SandboxScene(
    powers = PowerLayer(SeedSandbox.powers),
    cities = SeedSandbox.cities,
    rivers = SeedSandbox.rivers,
    sites = SeedSandbox.sites,
    chokes = SeedSandbox.chokes,
    trails = emptyList(),
    elevation = elevation,
)

private const val ROTATE_SPEED_DEG: Float = 0.2f
private const val PAN_SPEED_KM: Float = 0.05f
