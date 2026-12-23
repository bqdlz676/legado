package io.legado.app.ui.map.globe.host

import android.content.Context
import android.graphics.Paint
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.No3DRuntimeState
import io.legado.app.help.config.NoParticleRuntimeState
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.map.fallback.MapFallbackGuard
import io.legado.app.ui.map.guide.MapGuideOverlay
import io.legado.app.ui.map.guide.MapGuidePrefStore
import io.legado.app.ui.map.guide.rememberMapGuideMachine
import io.legado.app.ui.map.season.ClimatePreset
import io.legado.app.ui.map.season.MapSeasonServiceFactory
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.AstroSfxSoundPoolAdapter
import io.legado.app.ui.map.globe.astro.cosmo.AstroSfxWire
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.data.StarStoreProvider
import io.legado.app.ui.map.globe.astro.ui.CsvSkyNameProvider
import io.legado.app.ui.map.globe.astro.ui.SkyAttribution
import io.legado.app.ui.map.globe.astro.ui.SkySheet
import io.legado.app.ui.map.globe.offline.DegradationLevel
import io.legado.app.ui.map.globe.render.FrameSnapshot
import java.util.Calendar
import io.legado.app.ui.map.replay.ReplayActivity
import io.legado.app.utils.toastOnUi
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 3D 地球仪 Compose 自绘壳（ui/map/globe/host 独占，切片 17 / 18 / 19 / 20）。
 *
 * 本层只绑定 [GlobeHostController] 门面：每帧取回 [FrameSnapshot]，按快照组织星空、
 * 海洋球壳、势力色块、大圆路线、光针、地名标签等自绘 pass；不包裹 MaterialTheme，
 * 颜色全部走 [GlobeTokens] 12 色 token，地貌数据色取门面 spec 派生。
 *
 * 职责下沉：回放控制台五组件下沉 [ReplayConsole]，地球仪态 pass 下沉 [EarthGlobePass]；
 * 图层 chips 陈列下沉 [GlobeLayerChipRow]，顶栏签排与状态读数下沉 [GlobeTopBar]，
 * 道相四挂件与月令卡下沉 [GlobeCosmoWidgets]。本壳只留状态提升、帧节拍、三棵手势
 * pointerInput、兜底横幅、星空 Sheet 挂载与各下沉件的装配。
 *
 * 边界兜底：离线 / 无缓存 / 无战役时门面仍返回带齐路线、光针、标签、势力的兜底快照，
 * 本壳按快照照常成图，不出现空白球；真实 GLES 渲染后端留后续切片，当前为 Compose
 * Canvas 正交投影的程序化舆图。
 */
@Composable
fun GlobeScreenHost(
    host: GlobeHostController = remember { GlobeHostController() },
    onBack: () -> Unit = {},
    /** 宿主内切星空槽位的回调；非空时「星图」不另起 Activity（同壳不新增顶层入口）。 */
    onOpenSky: (() -> Unit)? = null,
    /**
     * 宿主内切推演（穿越）槽位的回调；非空时「回放」签切槽而不起 [ReplayActivity]。
     * 理由同 [onOpenSky]：壳里再压一层回放页，返回要点两三次才能回到壳；
     * 且回放面在壳内已有承载（穿越槽 = CrossingCampaignShell，长征分段就在它里面）。
     */
    onOpenReplay: (() -> Unit)? = null,
    /** 是否由五槽舆图壳承载：为真时隐藏「地图」签与自带返回箭头，避免壳→地球→壳 的 Activity 递归入栈。 */
    hostedInShell: Boolean = false,
    /**
     * 是否为当前可见槽位。为假时**只停帧不拆树**：状态（相机 / 选中 / 道相）全部留着，
     * 但不再每帧推进——五槽同时驻留时，若隐藏槽也跑 withFrameNanos，一个屏上会同时有五个
     * 帧循环抢同一帧回调，掉帧与发热都是这么来的。
     */
    active: Boolean = true,
    /** 引导浮层场景键（[MapGuidePrefStore] 已知键）；球面槽「globe」，星空槽「sky」。 */
    guideKey: String = MapGuidePrefStore.KEY_GLOBE,
) {
    var snapshot by remember {
        mutableStateOf(host.frame(0.016, System.currentTimeMillis()))
    }
    var lastFrameNanos by remember { mutableStateOf(0L) }
    var viewport by remember { mutableStateOf(0f to 0f) }
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 26f
            color = (GlobeTokens.bgPage and 0xFFFFFFFFL).toInt()
        }
    }
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    // R14 关 3D：订阅实时态而不是组合期单次读偏好；设置页切换后已打开的地球仪当场跟随。
    // 初值取持久化偏好，冷启动首帧不依赖流回填。
    val threeDDisabled by No3DRuntimeState.no3DState.collectAsState(initial = AppConfig.no3D)
    // R14 关粒子：订阅实时态；偏好落盘后已打开的地球仪航线流动粒子当场跟随跳过（同关 3D 口径）。
    val noParticle by NoParticleRuntimeState.particleDisabledState.collectAsState(initial = AppConfig.noParticle)
    // 观测点注入（§十三.5 / §十四.2，N3）：装配期取系统最后一次已知定位写入门面；
    // 未授权 / 无定位提供者 / 无缓存定位时回落控制器默认长安示意，observerIsDefault 置 true，
    // 顶栏明示「示意」，不静默不注入、不弹权限墙。选点反向链另由 SkyInputHandler.setObserver 覆盖。
    var observerIsDefault by remember { mutableStateOf(true) }
    // 首启手势提示：挂出数秒后自动隐去，不长期占画面；非教学常驻层。
    var showGestureHint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(GLOBE_HINT_MS); showGestureHint = false }
    LaunchedEffect(Unit) {
        val lm = runCatching {
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        }.getOrNull()
        // lastLocation 是 API 30+ 属性且要定位权限：这里走 getLastKnownLocation（全版本可用），
        // 无权限抛 SecurityException 由 runCatching 兜住，结果落 null 就走长安示意，不弹权限墙。
        @Suppress("MissingPermission")
        val last: Location? = runCatching {
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (last != null) {
            host.controller.setObserver(last.latitude, last.longitude)
            observerIsDefault = false
        }
    }
    var starStore by remember { mutableStateOf(StarStoreProvider.get(context.assets)) }
    // 世界季节服务：经 DataAssets 读 climate.json 注入；缺件回落内置四季（MAP-SEASON-01 主路径）。
    val seasonService = remember {
        MapSeasonServiceFactory.fromAssets(Calendar.getInstance().get(Calendar.MONTH) + 1)
    }
    // 引导状态机：生产持久化走偏好；浮层挂载在底部，不占主渲染帧节拍。
    val guideMachine = rememberMapGuideMachine()
    // 星宿 / 星官 / 节气点击音效生产适配器；槽位未登记 / 池未就绪由 InkSoundPool 静默 no-op。
    val astroPlayer = remember { AstroSfxSoundPoolAdapter }
    // 相对论专题演示（R2）：状态 / 控制器 / 覆盖层下沉 RelativityStageMount，宿主只持一个舞台句柄。
    val relativityStage = rememberRelativityStage()
    val scope = rememberCoroutineScope()
    val skyHandler = remember {
        SkyInputHandler(
            controller = host.controller,
            renderer = SkyCanvasRenderer,
            pyramidLoader = { level ->
                // 占位星表态（后台解析未就绪 / 失败回落共享空实例）：目录为空，金字塔无可增量并入；
                // 短路返回 null，不挂后台下载任务；真值回填后触发链自然走正常 ensurePyramid。
                if (starStore.isPlaceholder) null
                else starStore.ensurePyramid(level, StarStoreProvider.pyramidCacheDir)
            },
            onPyramidError = { msg -> SkyCanvasRenderer.externalPyramidError = msg },
            // 选中星官（星宿）回告宿主：挂星宿点击音效生产适配器，槽位未登记时静默 no-op。
            onMansionSelected = { AstroSfxWire.playMansionClick(astroPlayer) },
            // 局部天区按需下载链路尚未装配：手势触发后回一次性提示，不挂伪进度条。
            onLocalChartUnavailable = {
                scope.launch(Dispatchers.Main) {
                    context.toastOnUi("局部星图尚未提供")
                }
            },
            // 下载 / 落盘 / 解析走 IO 协程；四态结果回主线程分流，主线程不做网络 IO。
            backgroundRunner = { block -> scope.launch(Dispatchers.IO) { block() } },
            foregroundRunner = { block -> scope.launch(Dispatchers.Main) { block() } },
        )
    }
    // 金字塔缓存根：未被测试 / 上层注入时，落应用 filesDir 下 astro/pyramid（A 件触发链缓存位）。
    if (StarStoreProvider.pyramidCacheDir == null) {
        StarStoreProvider.pyramidCacheDir = File(context.filesDir, "astro/pyramid")
    }
    // 新装设备目录可能不存在：装配期先建一次；下载段落盘前仍会再 mkdirs 兜底。
    StarStoreProvider.pyramidCacheDir?.mkdirs()
    // 远程片源基址默认走仓库 raw 发布目录（StarStoreProvider.DEFAULT_PYRAMID_REMOTE_BASE）；
    // 回滚旧分支 / 走 tag / 换镜像源时在装配期覆盖 StarStoreProvider.pyramidRemoteBase，
    // 目录层 StarCatalog 不硬编码分支。
    // 金字塔加载真实比值 → 渲染金线外部进度面；总量未知（total<=0）时不回填假比例。
    // 抽成可重复绑定：重试重建 store 后需挂到新目录钩子，否则进度回调断链（二阶影响）。
    val bindPyramidProgress: (StarStore) -> Unit = { s ->
        s.bindPyramidProgress { _, done, total ->
            // 进度回调来自后台线程；回填渲染静态面统一回主线程，避免跨帧撕裂读。
            scope.launch(Dispatchers.Main) {
                SkyCanvasRenderer.externalPyramidProgress =
                    if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f
            }
        }
    }
    bindPyramidProgress(starStore)
    // 星表后台解析回填：占位态期间轮询，解析完成替换真值并重挂金字塔进度钩子；
    // 键带 isPlaceholder：重试 invalidate 后回到占位态会重新触发本轮询。
    LaunchedEffect(starStore.isPlaceholder) {
        while (starStore.isPlaceholder) {
            delay(STAR_STORE_POLL_MS)
            val candidate = StarStoreProvider.get(context.assets)
            // 占位态共享同一空实例：不回写状态、不重复绑进度钩，避免无变化重组；真值到位再替换。
            if (candidate.isPlaceholder) continue
            starStore = candidate
            bindPyramidProgress(candidate)
        }
    }
    // 重试回调挂进程单例：离场必须解绑，否则 lambda 闭包携上下文与状态被单例长期持有。
    DisposableEffect(Unit) {
        SkyCanvasRenderer.retryAction = {
            StarStoreProvider.invalidate()
            starStore = StarStoreProvider.get(context.assets)
            bindPyramidProgress(starStore)
            // 重试后清掉旧外部错误提示与进度面，避免上一轮坏片文案残留。
            SkyCanvasRenderer.externalPyramidError = null
            SkyCanvasRenderer.externalPyramidProgress = -1f
        }
        onDispose {
            // 晚于最后一次进度绑定：只清静态面与渲染缓存，不再触发新协程，避免销毁期断链。
            SkyCanvasRenderer.retryAction = null
            SkyCanvasRenderer.externalPyramidError = null
            SkyCanvasRenderer.externalPyramidProgress = -1f
            SkyCanvasRenderer.release()
        }
    }

    // 帧节拍：推进门面一帧并取回不可视快照；离开组合时循环随 LaunchedEffect 取消，不白烧 GPU。
    // 键带 active：切槽时重启循环，隐藏槽只睡不推帧（五槽驻留也不会五个帧循环抢同一帧）。
    // 切槽即断手势：隐藏槽虽然零尺寸收不到新事件，但拖拽标记还留在「按下」态，
    // 切回来第一次移动会被当成续拖，镜头瞬间跳一段。这里在失活瞬间主动收尾。
    LaunchedEffect(active) {
        if (!active) {
            host.dragEnd()
            skyHandler.onDragEnd()
        }
    }
    LaunchedEffect(active) {
        withFrameNanos { now -> lastFrameNanos = now }
        while (true) {
            if (!active) {
                // 隐藏槽：睡一段再回来看，帧差分基准清零，切回来第一帧不会算出巨大的 dt。
                delay(HIDDEN_SLOT_IDLE_MS)
                lastFrameNanos = 0L
                continue
            }
            withFrameNanos { now ->
                val raw = if (lastFrameNanos == 0L) 0L else (now - lastFrameNanos).coerceAtLeast(0L)
                val dtSec = raw / 1_000_000_000.0
                lastFrameNanos = now
                // now 是帧纳秒（since boot, ns），只用于 dtSec 差分；太阳方位必须按真实 UTC 毫秒
                // epoch 取时，纳秒值不得再作为 utcMillis 传入门面（切片 19：太阳位置按真实 UTC 计算）。
                snapshot = host.frame(dtSec.coerceAtMost(0.1), System.currentTimeMillis())
            }
            // 每帧按当前 magLimit 评估金字塔层需求（去重冷却在处理器内）；悬停超时节拍回落。
            skyHandler.refreshPyramidDemand()
            skyHandler.tickHover()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChangedCompat { w, h ->
                viewport = w to h
                // D39 反向链路：把视图尺寸注入手势处理器，地球首击反投影反查才有 viewport（未双击也不为 0）。
                skyHandler.setViewport(w, h)
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    skyHandler.onZoom(zoom)
                    if (zoom == 1.0f) skyHandler.onDrag(pan.x, pan.y)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset -> skyHandler.onDragStart(offset.x, offset.y) },
                    onDrag = { _, delta -> skyHandler.onDrag(delta.x, delta.y) },
                    onDragEnd = { skyHandler.onDragEnd() },
                    onDragCancel = { skyHandler.onDragEnd() },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset -> skyHandler.onTap(offset.x, offset.y) },
                    onLongPress = { offset -> skyHandler.onLongPress(offset.x, offset.y) },
                    onDoubleTap = { offset -> skyHandler.onDoubleTap(offset.x, offset.y, viewport) },
                    onPress = { offset ->
                        skyHandler.onPressStart(offset.x, offset.y); awaitRelease(); skyHandler.onPressEnd()
                    },
                )
            },
    ) {
        // 兜底渲染档接线：GL 丢失 / 配置缺件时按状态机分流到 2D 水墨或原文可读卡；
        // NORMAL_3D 档原样出球面壳。探针节拍在 guard 内推进，不可用档不抢帧循环。
        MapFallbackGuard(
            textReadable = true,
            active = active,
            seasonPreset = seasonService.current,
            configAvailable = seasonService.sourcePresetAvailable,
        ) {
            GlobeCanvas(host, snapshot, viewport, labelPaint, starStore, density, threeDDisabled, noParticle, seasonService.current)
        }

        // 图层开关八项（契约 211 / F-12）：一行 chips，已接线层（含大气 / 云层）关掉下一帧即生效。
        // 壳内改挂底部，非壳仍挂顶部，但两处的让位量都按「签那一排的真实高度」算：
        // 签排 = 48dp 热区 + 上下各 16dp 内距 = 80dp，再留 16dp 缝 → 让位 96dp。
        // 原来写 72dp（壳内）与 56dp（非壳）都会压进签排下沿 8dp / 24dp——不是留白多寡问题，
        // 是 chips 压在可点的签上：点 chips 会先被签吃掉，图层开关就成了看着有、点不动的控件。
        GlobeLayerChipRow(
            toggles = host.layerToggles,
            modifier = Modifier
                .align(if (hostedInShell) Alignment.BottomStart else Alignment.TopStart)
                .then(
                    if (hostedInShell) {
                        // 底部让位要连安全区一起让：签排自己吃了 safeDrawingPadding，
                        // chips 不吃的话在挖孔 / 手势条机型上会落进系统栏。
                        Modifier
                            .safeDrawingPadding()
                            .padding(bottom = 96.dp, start = 16.dp)
                    } else {
                        Modifier.padding(top = 96.dp, start = 16.dp)
                    },
                ),
        )

        // 首启手势提示：单指拖动 / 双指缩放 / 双击归位；数秒后自动隐去，不压可点签排。
        if (showGestureHint) {
            BasicText(
                text = stringResource(io.legado.app.R.string.globe_gesture_hint),
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(if (hostedInShell) Alignment.BottomStart else Alignment.TopStart)
                    .padding(if (hostedInShell) PaddingValues(bottom = 140.dp, start = 16.dp) else PaddingValues(top = 140.dp, start = 16.dp)),
            )
        }

        // 长按显隐星名提示：仅星空槽位（长按空白切换名称只在天上观链路生效）；与手势提示同批次自动隐去，
        // 下移一行避让既有手势提示，不压可点签排。
        if (showGestureHint && guideKey == MapGuidePrefStore.KEY_SKY) {
            BasicText(
                text = stringResource(io.legado.app.R.string.globe_long_press_name_hint),
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(if (hostedInShell) Alignment.BottomStart else Alignment.TopStart)
                    .padding(if (hostedInShell) PaddingValues(bottom = 156.dp, start = 16.dp) else PaddingValues(top = 156.dp, start = 16.dp)),
            )
        }

        // 顶栏签排与状态读数：返回 / 标题 / 星图 / 回放 / 地图 / 国学签 + 降档徽记 / 观测点 / 底图档位。
        GlobeTopBar(
            host = host,
            snapshot = snapshot,
            context = context,
            observerIsDefault = observerIsDefault,
            onBack = onBack,
            onOpenSky = onOpenSky,
            onOpenReplay = onOpenReplay,
            hostedInShell = hostedInShell,
            relativityStage = relativityStage,
            modifier = Modifier.align(if (hostedInShell) Alignment.BottomStart else Alignment.TopStart),
        )

        // 离线兜底横幅：程序化档位时明示已走种子 / 程序化舆图，纹理就位后自动替换。
        if (snapshot.degradation == DegradationLevel.PROCEDURAL_ONLY) {
            BasicText(
                text = "未联网 · 种子舆图兜底，纹理就位后自动替换",
                style = TextStyle(
                    color = Color(GlobeTokens.textSecondary),
                    // 12sp 破 14sp 下限：横幅是离线态唯一的状态解释，压字号等于让人看不清原因。
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    // 壳内下移到 140dp：壳顶栏（返回 / 标题 / 五视图 / 区）本身约 120dp 高，
                    // 而底部已被 图层 chips + 紧凑控制台占住，横幅只能挂在两者之间的空档；非壳仍按原 56dp。
                    .align(Alignment.TopCenter)
                    .padding(top = if (hostedInShell) 140.dp else 56.dp),
            )
        }

        // 底部回放控制台：战役信息 + 横选 chips + 金线时间轴 + 播放控制 + 势力图例。
        // 壳内走紧凑态并上抬 176dp：底部自下而上是 签排(0..80) → 图层 chips(96..136) → 控制台(176..约246)，
        // 三排各占一段，谁都不压谁。原先控制台贴底满宽，把签排整片盖住（第四十八节的「控件不见了」
        // 在壳里其实是它盖的，不是壳顶栏）。
        ReplayConsole(
            host,
            snapshot,
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = if (hostedInShell) 176.dp else 16.dp),
            compact = hostedInShell,
        )

        // 道相四挂件（N-020）：snapshot.cosmo 为 null 时四件一律不渲染（零残留，冲突 13）；
        // 卦条左缘、历法牌底部、节气盘右下拇指区、月令卡由历法牌轻点弹出。
        GlobeCosmoWidgets(host = host, cosmo = snapshot.cosmo)

        // 场景引导浮层：首展由状态机判定；完成 / 跳过落偏好，后续不再自动弹出。
        // 文案随场景键分球面 / 星空两套；浮层不读相机姿态，不与图层开关互相牵连。
        // 长按显隐星名说明只挂星空槽；组合层取串后传入，不在回调里内联 stringResource。
        val longPressNameStep = stringResource(io.legado.app.R.string.globe_long_press_name_hint)
        MapGuideOverlay(
            guideKey = guideKey,
            machine = guideMachine,
            title = if (guideKey == MapGuidePrefStore.KEY_SKY) "星空导引" else "舆图导引",
            steps = if (guideKey == MapGuidePrefStore.KEY_SKY) {
                listOf("点按星名查看星卡与所属星官。", "双指缩放浏览天区，双击切换视角落点。", longPressNameStep)
            } else {
                listOf("拖动旋转球面，双指缩放远近。", "点按城池查看地名标签与分野州域。")
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = if (hostedInShell) 176.dp else 16.dp),
        )

        // 数据署名（C 件）：右上角可见处展示 HYG v41 · CC BY-SA 4.0 四要素，既有锚色弱化。
        SkyAttribution(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 12.dp),
        )

        // 星空 Sheet（§九.3）：仅选中星时出现。关闭即取消选中（后令口径：清空 selectedId，
        // 关闭链路不写回相机姿态 / 距离，yaw / pitch / zoom 逐位不变，见 SkySheetDismissStateTest）。
        val skyNames = remember {
            // 为什么走门面：星名 CSV 可能随数据包下发，直读内置 assets 在目录被排除时会抛 FileNotFoundException；
            // DataAssets 包优先、内置回落，缺件返 null。缺件表现：nameProvider 为 null，Sheet 按星编号兜底显示，不崩。
            runCatching {
                DataAssets.readText("astro/star_names.csv")?.lines()?.let { CsvSkyNameProvider(it) }
            }.getOrNull()
        }
        // 同一名字入口喂给星空渲染层：亮星名标与星卡共用 CSV / 回落口径，缺件返 null 时渲染层不编名。
        SkyCanvasRenderer.nameProvider = skyNames
        val sheetSelectedId = snapshot.sky?.selectedId
        // 卡片可见性本地态：选中 id 切换时重新出卡；关闭回传门面清选中，相机姿态不动。
        var sheetHidden by remember { mutableStateOf(false) }
        LaunchedEffect(sheetSelectedId) { sheetHidden = false }
        // 星宿选中音效：选中星落地即放星点音；清选中（id 回 null）不补发。
        LaunchedEffect(sheetSelectedId) {
            if (sheetSelectedId != null) AstroSfxWire.playStarClick(astroPlayer)
        }
        // 星卡开着时返回键先收卡：与月令卡同一分层口径，不让「返回」直接把整页退掉。
        BackHandler(enabled = sheetSelectedId != null && !sheetHidden) { sheetHidden = true }
        if (sheetSelectedId != null && !sheetHidden) {
            SkySheet(
                selectedId = sheetSelectedId,
                store = starStore,
                nameProvider = skyNames,
                onDismiss = {
                    // 关闭意图回传门面：清选中 id；相机姿态 / 距离一字不写回；本地隐藏卡片。
                    host.controller.selectStar(null)
                    sheetHidden = true
                },
            )
        }

        // R2 相对论覆盖层：下沉 RelativityStageOverlay，返回键先收层，与星卡 / 月令卡同一分层口径。
        RelativityStageOverlay(relativityStage)
    }
}

/** 画布主层编排：星空 pass 先行（renderer 自持），地球仪态 pass 交 [EarthGlobePass]。 */
@Composable
private fun GlobeCanvas(
    host: GlobeHostController,
    snapshot: FrameSnapshot,
    viewport: Pair<Float, Float>,
    labelPaint: Paint,
    store: StarStore,
    density: Float,
    threeDDisabled: Boolean,
    noParticle: Boolean,
    seasonPreset: ClimatePreset?,
) {
    val (w, h) = viewport
    Canvas(Modifier.fillMaxSize()) {
        if (w <= 0f || h <= 0f) return@Canvas
        SkyCanvasRenderer.offline = !host.controller.scene.fallback.online
        SkyCanvasRenderer.draw(drawContext.canvas.nativeCanvas, snapshot, w, h, labelPaint, store = store, density = density)
        EarthGlobePass(this, host, snapshot, viewport, labelPaint, density, threeDDisabled, noParticle, seasonPreset)
    }
}

/** onSizeChanged 的 Compose 兼容包装，避免本文件直接依赖 Modifier 扩展版本差异。 */
private fun Modifier.onSizeChangedCompat(onSize: (Float, Float) -> Unit): Modifier =
    this.then(
        Modifier.onSizeChanged { size ->
            onSize(size.width.toFloat(), size.height.toFloat())
        },
    )

/** 隐藏槽位的空转周期：250ms 足够快地在切回瞬间接上，又不会让隐藏槽参与每帧竞争。 */
private const val HIDDEN_SLOT_IDLE_MS: Long = 250L

/** 首启手势提示挂出时长（毫秒）：到时自动隐去，不长期占画面。 */
private const val GLOBE_HINT_MS: Long = 3500L

/** 后台星表解析轮询间隔（毫秒）：与 SkyActivity 同口径，未就绪期间占位散点兜底。 */
private const val STAR_STORE_POLL_MS: Long = 120L
