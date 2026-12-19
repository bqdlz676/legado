package io.legado.app.ui.map.sandbox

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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.channels.Channel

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
 * 手感口径（GOTY 合流后）：相机手感唯一 owner 是 [SandboxCameraSpring]（目标值 / 渲染值分离，
 * 临界阻尼逼近 + 惯性滑行）；[rig] 只作既有 pass 的投影数值镜像，只读写其数值字段，
 * 不再调用任何 CameraRig 手感方法。拖动 1:1 跟手、抬手按实测速度注惯性、捏合按
 * [SandboxZoomAnchor] 锚定手指中点补偿；帧耗时交 [SandboxFrameBudget] 记账，五档降质只在
 * 档位真变时写 Compose 状态，绘制里只读。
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
    // 帧节拍令牌：绘制里读 frameTick，手势 / 帧循环改完相机姿态触发重绘。
    var tick by remember { mutableStateOf(0L) }

    // 相机手感唯一 owner：弹簧；rig 仅作既有 pass 的投影数值镜像（yaw/tilt/distance/focus/pan）。
    val spring = remember { SandboxCameraSpring(startFocus = LatLng(33.5, 117.2)) }
    // 帧预算守护：每帧记账，输出五档质量；决策只读，不触发重绘。
    val budget = remember { SandboxFrameBudget() }
    // 实时按下的手指数（观察者单记）：只看 zoom != 1 会把「双指平移不捏合」误判成单指旋转。
    val pointersDown = remember { intArrayOf(0) }

    val campaign = rememberCampaignTerrain()
    // 战役焦点跟随：只写弹簧目标值，渲染值由弹簧逼近，不回头不抖动。
    LaunchedEffect(campaign) { campaign?.let { spring.aim(focus = it.focus) } }
    // 外部注入场景（截图测试灌自定义高程/尾迹）优先；未注入时按战役→DEM→平面内部装配兜底。
    val fallbackScene = rememberSandboxScene(campaign)
    val activeScene = scene ?: fallbackScene
    // 空态分流：镜像 SandboxFallback.emptyReasonOf 的三档判定，输入取本壳持有的渲染模型；
    // 装载报告（report.dropped）不在本壳链路，FIELDS_DROPPED 档见下方 helper 注释说明。
    val emptyReason = sandboxEmptyReasonOf(activeScene)
    val labelPaint = remember { Paint().apply { typeface = Typeface.SERIF } }
    // 标签淡入淡出状态机：remember 跨帧持有不重建；场景切换时 clear 兜底旧标签残留。
    val labelFader = remember { SandboxLabelFader() }
    // 帧循环与 Canvas 共享的「本帧标签可见集」：帧循环算一次写入，draw 复用同一列表（不再各算一遍）。
    val labelFrame = remember { LabelFrameScratch() }
    // 粒子池：容量固定、槽位预分配；载体在 remember 时一次性配齐，稳态 acquire/release 循环不新建对象。
    val inkPool = remember { SandboxParticleRingPool<MutableInkParticle>(INK_POOL_CAPACITY) }
    val inkHolders = remember { Array(INK_POOL_CAPACITY) { MutableInkParticle() } }
    // 切场景 / 切书：清空 Fader 槽位与帧循环共享的标签可见集，避免上一场景的旧标签 / 旧可见集残留。
    LaunchedEffect(activeScene) {
        labelFader.clear()
        // 同口径清空墨爆池：上一场景的残墨不在新场景继续晕开；两件事都是场景切换的清理，合并在一个 effect。
        inkPool.clear()
        labelFrame.visibleIds = null
    }
    // 姿态 / 档位 / 平移提为 Compose 状态：网格缓存键与绘制要能订阅；只在值真变时写。
    var pose by remember { mutableStateOf(spring.pose) }
    var tier by remember { mutableStateOf(SandboxQualityTier.FULL) }
    var panEastKm by remember { mutableStateOf(0.0) }
    var panNorthKm by remember { mutableStateOf(0.0) }
    // 墨爆进行中才写 nowMs，静止不写避免自激重绘；墨粒存活态全部挂在 inkPool。
    var nowMs by remember { mutableStateOf(0L) }

    // 手势暂存、唤醒时刻、唤醒信号都是普通对象，不进 Compose 状态（手势逐事件写状态会白重组）。
    val scratch = remember { GestureScratch() }
    // 绘制热循环预分配暂存器：各 pass 跨帧复用投影缓冲/Path/排序数组，不在 Canvas 内 new。
    val renderScratch = remember { SandboxRenderScratch() }
    val wakeNanos = remember { LongArray(1) }
    val wake = remember { Channel<Unit>(Channel.CONFLATED) }

    // 唤醒帧循环：把唤醒时刻记作「上一帧」，首帧 dt 才是「唤醒到现在」而不是空闲了多久。
    fun wakeLoop() {
        wakeNanos[0] = System.nanoTime()
        wake.trySend(Unit)
    }

    // 网格档位跟着预算档位走（逐档口径在 SandboxQualityTier 注释里）。
    val meshTier = when {
        tier.meshSteps >= SandboxConfig.TERRAIN_MESH_STEPS_HIGH -> SandboxMeshTier.HIGH
        tier.meshSteps >= SandboxConfig.TERRAIN_MESH_STEPS_MID -> SandboxMeshTier.MID
        else -> SandboxMeshTier.LOW
    }
    // 降级开关判据仍只认 SandboxFrameBudget 一处；remember(tier) 让它们在档位变化时重算并订阅。
    val fogOn = remember(tier) { budget.fogEnabled() }
    val particlesOn = remember(tier) { !budget.particlesReduced() }
    // 标注压密度开关：与雾 / 粒子同口径，绘制层只读，不在绘制里反查 budget。
    val labelsReduced = remember(tier) { budget.labelsReduced() }

    // 焦点按 0.5° 取整做缓存键：连续拖动时每一帧都重建网格会直接卡死，按格子复用是必需取舍。
    val focusCellLat = Math.round(pose.focus.lat * 2.0) / 2.0
    val focusCellLng = Math.round(pose.focus.lng * 2.0) / 2.0
    val mesh = remember(activeScene.elevation, meshTier, focusCellLat, focusCellLng) {
        SandboxTerrainMeshBuilder.build(
            elevation = activeScene.elevation,
            focus = LatLng(focusCellLat, focusCellLng),
            halfSpanDeg = SandboxConfig.TERRAIN_MESH_HALF_SPAN_DEG,
            tier = meshTier,
        )
    }

    // 等高线线段：复用网格顶点已采样的高程栅格，不再第二遍 heightAt 采样；
    // 缓存键跟网格走——网格随高程 / 档位 / 焦点格重建时线段才重建，相机姿态（yaw/tilt/距离/平移）
    // 每帧变化不触发重算。栅格行优先、行 0 北缘，与 contours 入参口径一致。
    val contourSegments = remember(mesh) {
        val cols = mesh.cols
        val rows = mesh.rows
        val heights = FloatArray(mesh.vertices.size)
        var maxEl = 0f
        mesh.vertices.forEachIndexed { index, vertex ->
            val h = vertex.up.toFloat().coerceAtLeast(0f)
            heights[index] = h
            if (h > maxEl) maxEl = h
        }
        val step = SandboxContourLayer.levelStep(maxEl)
        SandboxContourLayer.contours(heights, cols, rows, step)
    }

    // 屏幕 dp 尺寸只读一次 Configuration（原实现三次 LocalConfiguration.current 分别取宽/高/短边）。
    // 短边 dp 只用于给墨爆一个保守的基准半径（与投影无关）；剧场退出热区边界按 dp 口径给出，
    // 点击落点是 px，进键位判定前在 pointerInput 内按 density 折回 dp，避免把 px 当 dp 比。
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.toFloat()
    val screenHeightDp = configuration.screenHeightDp.toFloat()
    val shortSideDp = minOf(screenWidthDp, screenHeightDp)

    // 帧循环：只在有东西在飞（弹簧未停稳 / 墨爆未结束 / 手势还在动）时跑，停稳即挂起睡，
    // 空闲时不占用帧钟。写状态只在值真的变了时发生，绘制只读。
    LaunchedEffect(Unit) {
        wakeLoop()
        // 标签淡变尾帧：可见集一变就把帧循环再续一段，覆盖 180ms 淡入 / 220ms 淡出走完；
        // 弹簧停稳后标签不会卡在中间透明度。闭包内普通变量，不进 Compose 快照。
        var lastLabelVisibleIds: List<String>? = null
        var labelAnimUntilNs = 0L
        while (true) {
            wake.receive()
            var prev = wakeNanos[0]
            var alive = true
            while (alive) {
                withFrameNanos { nanos ->
                    val dtNs = (nanos - prev).coerceIn(0L, 1_000_000_000L)
                    prev = nanos
                    val dtMs = dtNs / 1_000_000L
                    budget.record(dtMs)
                    val p = spring.advance(dtMs)
                    if (p != pose) pose = p
                    // 既有 pass 只认 CameraRig：每帧把弹簧渲染值与平移镜像进去，不另起一套投影口径。
                    rig.yawDeg = p.yawDeg
                    rig.tiltDeg = p.tiltDeg
                    rig.distance = p.distance
                    rig.focus = p.focus
                    rig.panEastKm = panEastKm
                    rig.panNorthKm = panNorthKm
                    // 标签 Fader：帧时间戳（nanos 折算 ms）推进；可见集与绘制层同一 helper，
                    // 压档被裁标签不计入 active。时钟倒退由 Fader 内部守卫兜底，这里不另判。
                    val labelVisibleIds = sandboxLabelVisibleIds(
                        activeScene, rig, labelsReduced, interaction.selectedPieceId,
                    )
                    labelFader.update(nanos / 1_000_000L, labelVisibleIds)
                    // 写入本帧可见集给 Canvas 复用：draw 不再第二次调 sandboxLabelVisibleIds。
                    // 同时记下生成这份列表时的压档 / 选中口径；口径不一致（如选中态 / 档位刚变）draw 会自算兜底，不读旧集。
                    labelFrame.visibleIds = labelVisibleIds
                    labelFrame.reduced = labelsReduced
                    labelFrame.selectedId = interaction.selectedPieceId
                    labelFrame.year = activeScene.year
                    if (labelVisibleIds != lastLabelVisibleIds) {
                        lastLabelVisibleIds = labelVisibleIds
                        labelAnimUntilNs = nanos + LABEL_FADE_TAIL_NS
                    }
                    val t = budget.tier
                    if (t != tier) tier = t
                    // 墨爆粒子推进：出生时刻首帧补齐；寿命到即 release 回池；池空才把 nowMs 归零。
                    val ms = nanos / 1_000_000L
                    var anyInkAlive = false
                    inkPool.forEachAlive { slot, particle ->
                        if (particle.birthMs == 0L) particle.birthMs = ms
                        if (ms - particle.birthMs >= BURST_LIFE_MS.toLong()) {
                            inkPool.release(slot)
                        } else {
                            anyInkAlive = true
                        }
                    }
                    nowMs = if (anyInkAlive) ms else 0L
                    alive = !p.settled || inkPool.size > 0 || nanos < labelAnimUntilNs
                    tick++
                }
                // 一帧内若又有手势/点按进来 → 继续跑；否则停稳即睡。
                if (!alive) alive = wake.tryReceive().isSuccess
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
                // 指针计数单独一路：Compose 的 zoom 只有真捏合才 ≠1，双指同滑时 zoom==1；
                // 只看 zoom 会把双指平移误判成单指旋转（隐藏资格），所以要数按住的手指数，并在
                // 全部抬手时把测得的速度交给惯性。
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val down = event.changes.count { it.pressed }
                        val wasDown = pointersDown[0]
                        pointersDown[0] = down
                        if (wasDown > 0 && down == 0) {
                            val vYaw = scratch.velYawDegPerSec
                            val vTilt = scratch.velTiltDegPerSec
                            val ageMs = (System.nanoTime() - scratch.lastPanNanos) / 1_000_000L
                            val wasTwoFinger = scratch.twoFingerInGesture
                            scratch.velYawDegPerSec = 0f
                            scratch.velTiltDegPerSec = 0f
                            scratch.lastPanNanos = 0L
                            scratch.twoFingerInGesture = false
                            // 只有单指旋转才带旋转惯性；手指停住超过窗口再抬手也不甩。
                            // 从未拖过（lastPanNanos=0）时 ageMs 是个天文数字，天然落在窗口外。
                            val flingable = !wasTwoFinger &&
                                ageMs in 0L..FLING_IDLE_WINDOW_MS &&
                                (abs(vYaw) >= FLING_MIN_YAW_DEG_PER_SEC ||
                                    abs(vTilt) >= FLING_MIN_TILT_DEG_PER_SEC)
                            if (flingable) {
                                spring.fling(vYaw.toDouble(), vTilt.toDouble())
                                wakeLoop()
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    // 视口尚未布局（高 0）时没有比例尺可言，宁可不响应也不要除出 NaN。
                    if (size.height <= 0f) return@detectTransformGestures
                    val twoFinger = pointersDown[0] >= 2 || zoom != 1f
                    // px/公里 与地形投影共用 SandboxRigProjection.scaleOf 一份公式：
                    // 各算各的会让锚点补偿差数量级，手指下那一点就锚不住。
                    val pxPerKm = SandboxRigProjection.scaleOf(size.height.toFloat(), pose.distance)
                    if (twoFinger) {
                        scratch.twoFingerInGesture = true
                        // 双指同滑平移：画面跟手（屏幕右移 → 视野向东的平移量减），按投影比例尺折公里。
                        panEastKm -= pan.x / pxPerKm
                        panNorthKm -= pan.y / pxPerKm
                        if (zoom != 1f) {
                            // Compose zoom>1 是两指张开＝放大＝拉近＝distance 变小，
                            // 与「factor>1 拉远」口径相反，传倒数。
                            val corr = SandboxZoomAnchor.correction(
                                focalDxPx = centroid.x - size.width * 0.5f,
                                focalDyPx = centroid.y - size.height * 0.5f,
                                pxPerKmEast = pxPerKm,
                                pxPerKmNorth = pxPerKm,
                                currentDistance = pose.distance,
                                rawFactor = 1.0 / zoom.toDouble(),
                            )
                            panEastKm += corr.eastKm
                            panNorthKm += corr.northKm
                            // 1:1 缩放（渲染与目标同步乘同一倍数）：只改目标的话，
                            // 连续捏合会一直拿落后的渲染值当基数，越捏越黏。
                            spring.zoomBy(corr.effectiveFactor)
                        }
                    } else {
                        scratch.twoFingerInGesture = false
                        // 单指：1:1 跟手直接改渲染值（dragBy 渲染与目标同步，不等弹簧追）；
                        // 顺手记速度（EMA），抬手时交给惯性，帧率无关按秒衰减。
                        spring.dragBy(
                            deltaYawDeg = (pan.x * ROTATE_SPEED_DEG).toDouble(),
                            deltaTiltDeg = (pan.y * TILT_SPEED_DEG).toDouble(),
                        )
                        val nowNs = System.nanoTime()
                        val dtSec = (nowNs - scratch.lastPanNanos) / 1_000_000_000f
                        if (scratch.lastPanNanos != 0L && dtSec in 1e-4f..0.08f) {
                            val instYaw = pan.x * ROTATE_SPEED_DEG / dtSec
                            val instTilt = pan.y * TILT_SPEED_DEG / dtSec
                            scratch.velYawDegPerSec +=
                                (instYaw - scratch.velYawDegPerSec) * VELOCITY_EMA
                            scratch.velTiltDegPerSec +=
                                (instTilt - scratch.velTiltDegPerSec) * VELOCITY_EMA
                        } else {
                            scratch.velYawDegPerSec = 0f
                            scratch.velTiltDegPerSec = 0f
                        }
                        scratch.lastPanNanos = nowNs
                    }
                    interaction.zoomDuringPlay()
                    wakeLoop()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        // 双击空地：回默认位，走弹簧过渡不瞬移；平移量清零。
                        panEastKm = 0.0
                        panNorthKm = 0.0
                        spring.aim(
                            yawDeg = CameraRig.DEFAULT_YAW_DEG,
                            tiltDeg = CameraRig.DEFAULT_TILT_DEG,
                            distance = CameraRig.DEFAULT_DISTANCE,
                        )
                        wakeLoop()
                    },
                    onPress = { offset ->
                        // 记录按下 / 抬起时刻与落点：Fact 的时长、位移只能在抬起后确定；
                        // 逐事件写普通暂存，不进 Compose 状态（手势事件里写状态会白重组）。
                        // foundation 的 onPress 形参只有 Offset；是否正常抬起由
                        // tryAwaitRelease() 的布尔返回——被拖动 / 长按等手势接管时为 false。
                        scratch.downNanos = System.nanoTime()
                        scratch.downX = offset.x
                        scratch.downY = offset.y
                        // 键位不探测区：仅剧场态且落点落在退出按钮热区内才算；按钮自身 clickable
                        // 先消费点击，这里是兜底双保险，不改按钮行为。非剧场恒 false。
                        val densitySafe = safeDensityValue(density)
                        val tapXd = offset.x / densitySafe
                        val tapYd = offset.y / densitySafe
                        // 零分配热区判定（原实现每次按下 new FloatArray(4) 走 theaterExitHitBounds）。
                        scratch.startInKeyRect = interaction.theaterMode &&
                            inTheaterExitHitRect(tapXd, tapYd, screenHeightDp)
                        val released = tryAwaitRelease()
                        if (released) {
                            scratch.upNanos = System.nanoTime()
                        }
                    },
                    onTap = { offset ->
                        // 点按起墨：在点击点周围按确定性方位角撒多粒墨；birthMs 置 0 由帧循环首帧补时基。
                        val baseRadiusPx = shortSideDp * 0.06f
                        val tapSeed = offset.hashCode()
                        for (i in 0 until INK_PARTICLES_PER_BURST) {
                            val slot = inkPool.acquire()
                            if (slot < 0) break // 池满：后续粒放弃，等存活粒释放后再分配，不崩不漏
                            val holder = inkHolders[slot]
                            val angle = (i / INK_PARTICLES_PER_BURST.toFloat()) * 6.2831855f
                            // 两圈散布：偶数粒外圈、奇数粒内圈，半径按圈型收放；纯确定性函数，不引 Random。
                            val ringScale = if (i and 1 == 0) 0.55f else 0.25f
                            val spread = baseRadiusPx * ringScale
                            holder.x = offset.x + cos(angle) * spread
                            holder.y = offset.y + sin(angle) * spread
                            holder.seed = (tapSeed * 31 + i) and Int.MAX_VALUE
                            holder.baseRadiusPx = baseRadiusPx * (0.75f + 0.25f * (i % 3) / 2f)
                            holder.birthMs = 0L
                            inkPool.put(slot, holder)
                        }
                        nowMs = 0L
                        wakeLoop()

                        // 手势仲裁：先把按下时长 / 位移组成 Fact 交 Arbiter，只有结论 Tap 才做命中；
                        // Drag / LongPress / Blocked 一律不选片，原有拖动 / 长按行为不被破坏。
                        val rawDurationMs = if (scratch.downNanos == 0L) 0L
                            else (scratch.upNanos - scratch.downNanos) / 1_000_000L
                        // 取消态不写 upNanos，残留旧值与新 downNanos 相减可能为负；Arbiter 对负
                        // 时长不会判长按（负值 < LONG_PRESS_MS），但负值是非法 Fact，这里兜底钳到 0，
                        // 守住 durationMs「按下到抬起」非负的契约。
                        val durationMs = rawDurationMs.coerceAtLeast(0L)
                        // Arbiter SLOP 口径是 dp（见 Arbiter SLOP 注释），这里把 px 位移折回 dp；
                        // density 做 0/NaN 防护，压不到 1 以下（与 onPress 共用同一 helper）。durationMs 口径不变。
                        val densitySafe = safeDensityValue(density)
                        val gesture = SandboxGestureArbiter.resolve(
                            durationMs = durationMs,
                            dx = (offset.x - scratch.downX) / densitySafe,
                            dy = (offset.y - scratch.downY) / densitySafe,
                            startInKeyRect = scratch.startInKeyRect,
                        )
                        if (gesture != SandboxGesture.Tap) return@detectTapGestures

                        val hitId = hitCitiesAt(
                            scene = activeScene,
                            rig = rig,
                            viewportW = size.width.toFloat(),
                            viewportH = size.height.toFloat(),
                            offset = offset,
                        )
                        if (hitId != null) {
                            // selectPiece 内部已守剧场模式：剧场态锁定，选中不生效。
                            interaction.selectPiece(hitId)
                        } else if (!interaction.theaterMode) {
                            // 点空地：按 Interaction 原文语义取消选中与预演虚线；剧场态不动既有选择。
                            interaction.clearSelection()
                        }
                    },
                )
            },
    ) {
        // 绢帛暗底 → 纸纹 → 地形隆起 → 势力面 → 河流贴地 → 尾迹 → 大气雾 → 城池光柱/标签；
        // [tick] 驱动帧节拍。地形是不透明填色面必须垫底：先前势力面/河流画在它前面，一有起伏就被整片盖没（层级倒置）。
        Canvas(modifier = Modifier.fillMaxSize()) {
            // tick 在这里被读：Compose 只重绘「读过且变了」的 State——此前 tick 只写不读，
            // 手势 / 惯性改完相机姿态画面纹丝不动。这一行把状态与画面接成一条线。
            @Suppress("UNUSED_VARIABLE")
            val frameTick = tick
            // 绢帛暗底：程序化墨底 + 经纬 + 暖金细点，不叠大图。
            with(MapSilkWeave) { drawDarkSilkBase() }
            // 绢帛纸纹：预算降到粒子档以下只画半强度，保住「纸感」但省掉一半描线。
            val paperIntensity = if (tier.level <= SandboxQualityTier.LIGHT_PARTICLE.level) 1f else 0.5f
            drawSandboxPaperWash(intensity = paperIntensity)
            drawSandboxTerrain(mesh, rig, renderScratch)
            // 等高线：压在隆起地形之上、势力面 / 河流 / 尾迹 / 城池之下；归一坐标在 pass 内映射回
            // 网格局部 km 域并按 rig 投影上屏，与地形隆起共用同一投影口径，线随坡面起伏贴地。
            drawSandboxContours(contourSegments, mesh, rig, scratch = renderScratch)
            drawSandboxPowers(activeScene, rig, renderScratch)
            drawSandboxRivers(activeScene, rig, renderScratch)
            drawSandboxTrails(activeScene, rig, renderScratch)
            // 大气雾：只在最高档开（降级第一顺位），把远景压进绢帛底，拉出空气透视。
            if (fogOn) {
                drawSandboxHaze(
                    depthTopUnits = pose.distance * 0.35,
                    depthBottomUnits = pose.distance * 1.8,
                    strength = 1f,
                )
            }
            drawSandboxCities(
                activeScene, rig, nowMs, labelPaint,
                labelsReduced = labelsReduced,
                selectedId = interaction.selectedPieceId,
                labelFader = labelFader,
                // 帧循环已算好的本帧可见集直接复用；尚未算过 / 压档或选中口径刚变（帧循环还没追上新状态）时
                // 传 null 让 draw 按当前口径自算兜底，避免闪一帧旧集。
                visibleLabelIds = labelFrame.visibleIds.takeIf {
                    labelFrame.reduced == labelsReduced &&
                        labelFrame.selectedId == interaction.selectedPieceId &&
                        // 同一 Scene 实例原地改 year 时帧循环可能还在睡：口径不含 year 就回退自算，不吃旧集。
                        labelFrame.year == activeScene.year
                },
                scratch = renderScratch,
            )
            // 墨爆粒子：池内存活粒逐粒画三层墨（芯/晕/雾）；进度按各粒出生时刻折算。
            if (particlesOn) {
                inkPool.forEachAlive { _, particle ->
                    drawSandboxInkParticle(
                        centerX = particle.x,
                        centerY = particle.y,
                        baseRadiusPx = particle.baseRadiusPx,
                        progress = inkParticleProgress(particle.birthMs, nowMs),
                        seed = particle.seed,
                        scratch = renderScratch,
                    )
                }
            }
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

        // 空态兜底文案：仅当分流出原因时居中压在最上层；正常态 reason 为 null 不挂节点，
        // 随 activeScene 重算，切场景后不残留旧文案。文案逐字取 emptyText 返回值，不改写不缩短。
        emptyReason?.let { reason ->
            BasicText(
                text = SandboxFallback.emptyText(reason),
                style = TextStyle(
                    color = Color(SandboxTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(ComponentTokens.spaceXl),
            )
        }
    }
}

/**
 * 剧场退出按钮：按压走 [InkMotion.pressSpring] 微缩放 + 暖金辉泛色；点击回调仍为
 * [SandboxInteraction.exitTheater]。热区最小边长 [THEATER_EXIT_TOUCH_DP]dp——padding 在
 * clickable 之外只做视觉让位，点击节点本身被 defaultMinSize 撑到 ≥48dp，不再缩回文字大小。
 */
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
            // 外间距保持原视觉位置；触区放大发生在内层节点，不把 padding 算进点击边界。
            .padding(ComponentTokens.spaceXl)
            .defaultMinSize(
                minWidth = THEATER_EXIT_TOUCH_DP.dp,
                minHeight = THEATER_EXIT_TOUCH_DP.dp,
            )
            .clickable(
                interactionSource = exitSource,
                indication = null,
            ) {
                interaction.exitTheater()
            },
        contentAlignment = Alignment.Center,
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

/**
 * 城池点按命中：与 [DrawScope.drawSandboxCities] 同一条投影口径（toLocalKm →
 * [SandboxRigProjection.project]），把在屏城池落成 [PlacedNode] 交 [SandboxHitTest]；
 * 体块半径命中优先，标签矩形命中兜底。
 *
 * 边界：视口零尺寸 / 空场景直接返回 null；焦点 NaN 投出的非法节点坐标由 HitTest 内部
 * 有限性检查挡下，不抛异常。
 */
private fun hitCitiesAt(
    scene: SandboxScene,
    rig: CameraRig,
    viewportW: Float,
    viewportH: Float,
    offset: Offset,
): String? {
    if (viewportW <= 0f || viewportH <= 0f) return null
    val proj = SandboxRigProjection(viewportW, viewportH, rig)
    val renders = scene.cityRender()
    val nodes = ArrayList<PlacedNode>(renders.size)
    // 点按不是每帧热路径，但同样清掉逐城装箱：复用投影载体 / 局部 km 缓冲，贴地高度读 Scene 缓存。
    val buf = ProjectedPointBuf()
    val localKm = DoubleArray(2)
    val focus = rig.focus
    for (i in renders.indices) {
        val city = renders[i].city
        val safeH = scene.citySafeHeight(city)
        writeLocalKm(city.lat, city.lng, focus, localKm)
        proj.projectInto(localKm[0], localKm[1], safeH, buf)
        nodes.add(
            PlacedNode(
                id = city.id,
                cx = buf.x,
                cy = buf.y,
                // hitLabel 口径：labelX 是标签矩形中心 x，labelY 是标签矩形底边中心 y（见
                // SandboxHitTest.hitLabel / SandboxLayout.labelRect）。标签画在点上方，按
                // Layout 上方槽位同式 ly = py - LABEL_GAP 取底边；不再用体块中心当标签锚点。
                labelX = buf.x,
                labelY = buf.y - SandboxLayout.LABEL_GAP,
                labelAbove = true,
                hidden = false,
            ),
        )
    }
    SandboxHitTest.hit(nodes, offset.x, offset.y)?.let { return it }
    return SandboxHitTest.hitLabel(nodes, offset.x, offset.y)
}

/**
 * 渲染模型口径的空态分流（镜像 [SandboxFallback.emptyReasonOf] 的三档分支）。
 *
 * 为什么不在壳内直接调 emptyReasonOf：它的入参是装载模型 LiteratureScene? 与
 * report.dropped 计数；本壳只持有装配后的 [SandboxScene]，主链尚未接 SandboxSkeleton.load，
 * 拿不到装载报告，强造一个 LiteratureScene 属于硬造数据，故按规格 §三 三输入映射：
 *  - 场景为 null → ASSET_MISSING（原 `scene == null` 分支守卫；本壳 `?: fallbackScene`
 *    后 activeScene 理论不可达，保留以防未来渲染模型直接传 null）；
 *  - 城池 / 遗址 / 关隘三个点位图层全空 → PLACES_EMPTY（对应原 `!usable`，即 places 为空）；
 *  - FIELDS_DROPPED 依赖丢弃计数，渲染模型不携带，本档恒不发；待资产装载链接通、报告
 *    随场景下传后，再补 dropped 入参走原 emptyReasonOf。
 *
 * 河流 / 势力 / 尾迹不计入「有无地点」：它们不是点位记录；高程为 Flat 也不算空态。
 */
internal fun sandboxEmptyReasonOf(scene: SandboxScene?): SandboxEmptyReason? = when {
    scene == null -> SandboxEmptyReason.ASSET_MISSING
    scene.cities.isEmpty() && scene.sites.isEmpty() && scene.chokes.isEmpty() ->
        SandboxEmptyReason.PLACES_EMPTY
    else -> null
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

/** 单指横拖每像素改多少偏航（度）：0.2°/px 与既有沙盘壳同口径，手感一致。 */
private const val ROTATE_SPEED_DEG: Float = 0.2f

/** 单指竖拖每像素改多少倾角（度）：比偏航慢一半，避免俯仰过冲。 */
private const val TILT_SPEED_DEG: Float = 0.1f

/** 速度 EMA 权重：新样本占 35%，压住单事件触控抖动又不至于迟钝。 */
private const val VELOCITY_EMA: Float = 0.35f

/** 抬手速度门槛（度/秒）：慢拖停住再抬手不该滑。 */
private const val FLING_MIN_YAW_DEG_PER_SEC: Float = 45f
private const val FLING_MIN_TILT_DEG_PER_SEC: Float = 25f

/** 最后一次拖动距今超过此毫秒数视为手指已停住，不触发惯性。 */
private const val FLING_IDLE_WINDOW_MS: Long = 90L

/** 一次墨爆总时长（毫秒）：落在 420~900 区间偏中，短到不挡阅读、长到看得见晕开。 */
private const val BURST_LIFE_MS: Float = 620f

/** 墨爆粒子池容量：单次 8 粒，够连点约 3 次的并发量；满槽 acquire 返回 -1，不越界。 */
private const val INK_POOL_CAPACITY: Int = 24

/** 单次点按撒出的墨粒数：围绕点击点两圈散布，芯晕雾三层同帧在场。 */
private const val INK_PARTICLES_PER_BURST: Int = 8

/**
 * 标签淡变尾帧时长（纳秒）：覆盖 Fader 220ms 淡出 + 余量，弹簧停稳后再续这段帧把淡变走完。
 */
private const val LABEL_FADE_TAIL_NS: Long = 260L * 1_000_000L

/** 剧场退出按钮最小可点热区边长（dp）：A6 触控下限 48dp；窄屏 320dp 下热区仍须完整落屏。 */
internal const val THEATER_EXIT_TOUCH_DP: Int = 48

/**
 * 剧场退出按钮热区边界（dp，相对屏幕左上；返回 [left, top, right, bottom]）。
 *
 * 纯 JVM 可单测：Composable 布局与之同口径（左下外间距 [ComponentTokens.spaceXl] + 边长
 * [THEATER_EXIT_TOUCH_DP] 的最小热区）；测试只守本函数，不挂 Compose 运行时。外间距若随
 * token 调整，须与 [TheaterExitButton] 的 padding 一并改。
 */
internal fun theaterExitHitBounds(screenWidthDp: Float, screenHeightDp: Float): FloatArray {
    val margin = ComponentTokens.spaceXl.value
    val touch = THEATER_EXIT_TOUCH_DP.toFloat()
    return floatArrayOf(
        margin,                         // left：贴左内缩一个外间距
        screenHeightDp - margin - touch, // top：贴底内缩外间距，热区向上展开
        margin + touch,                 // right
        screenHeightDp - margin,         // bottom
    )
}

/**
 * 零分配热区判定：与 [theaterExitHitBounds] 同一矩形口径（left/top/right/bottom）。
 * 热路径（onPress）只问「落点在不在框里」，不值得每次按下 new FloatArray(4)；测试仍守 bounds 函数，
 * 两者口径必须同步。x 轴用 [margin, margin+touch]，y 轴用 [H-margin-touch, H-margin]。
 */
internal fun inTheaterExitHitRect(tapXd: Float, tapYd: Float, screenHeightDp: Float): Boolean {
    val margin = ComponentTokens.spaceXl.value
    val touch = THEATER_EXIT_TOUCH_DP.toFloat()
    return tapXd >= margin && tapXd <= margin + touch &&
        tapYd >= screenHeightDp - margin - touch && tapYd <= screenHeightDp - margin
}

/** density 0/NaN 防护：压不到 1 以下（onPress / onTap 两处共用，避免重复公式漂移）。 */
private fun safeDensityValue(density: Float): Float =
    if (density.isFinite() && density > 0f) density.coerceAtLeast(1f) else 1f

/**
 * 墨粒生命进度：出生时刻未补 / 负龄 / 寿命常量异常一律回 0；NaN 兜底由绘制 pass 内部
 * 有限性检查承担（drawSandboxInkParticle 入口拒非有限入参）。
 */
internal fun inkParticleProgress(birthMs: Long, nowMs: Long): Float {
    if (BURST_LIFE_MS <= 0f) return 0f
    if (birthMs <= 0L) return 0f
    val ageMs = nowMs - birthMs
    if (ageMs <= 0L) return 0f
    return (ageMs.toFloat() / BURST_LIFE_MS).coerceIn(0f, 1f)
}

/** 墨爆粒子存活态：池槽位复用的可变载体，字段原地覆写，稳态 acquire/release 循环不新建对象。 */
private class MutableInkParticle {
    var birthMs: Long = 0L
    var x: Float = 0f
    var y: Float = 0f
    var seed: Int = 0
    var baseRadiusPx: Float = 0f
}

/** 帧循环 → Canvas 的标签可见集传递载体（普通对象，不进 Compose 状态）；null 表示尚未算过。 */
private class LabelFrameScratch {
    var visibleIds: List<String>? = null
    var reduced: Boolean = false
    var selectedId: String? = null
    var year: Int? = null
}

/** 手势暂存：手势事件里逐次写的量放普通类里，不进 Compose 状态（避免每事件重组）。 */
private class GestureScratch {
    var twoFingerInGesture: Boolean = false
    var velYawDegPerSec: Float = 0f
    var velTiltDegPerSec: Float = 0f
    var lastPanNanos: Long = 0L

    // ── 短点事实暂存：按下 / 抬起时刻与落点，供 Arbiter Fact 取时长与位移（逐事件写，不进状态）。 ──
    var downNanos: Long = 0L
    var upNanos: Long = 0L
    var downX: Float = 0f
    var downY: Float = 0f

    // 按下点是否落在键位不探测区（剧场退出键热区）；按下时定，抬起时带进 Fact。
    var startInKeyRect: Boolean = false
}
