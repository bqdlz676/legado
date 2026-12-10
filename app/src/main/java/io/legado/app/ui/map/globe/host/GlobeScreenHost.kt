package io.legado.app.ui.map.globe.host

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.location.Location
import android.location.LocationManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.data.StarStoreProvider
import io.legado.app.ui.map.MapShellActivity
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.replay.ReplayActivity
import io.legado.app.ui.map.globe.astro.ui.CsvSkyNameProvider
import io.legado.app.ui.map.globe.astro.ui.SkyAttribution
import io.legado.app.ui.map.globe.astro.ui.SkySheet
import io.legado.app.ui.map.globe.astro.ui.YuelingSheet
import io.legado.app.ui.map.globe.astro.ui.cosmo.CalendarPlate
import io.legado.app.ui.map.globe.astro.ui.cosmo.GuaStrip
import io.legado.app.ui.map.globe.astro.ui.cosmo.JieqiDial
import io.legado.app.ui.map.globe.offline.DegradationLevel
import io.legado.app.ui.map.globe.render.FrameSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * 3D 地球仪 Compose 自绘壳（ui/map/globe/host 独占，切片 17 / 18 / 19 / 20）。
 *
 * 本层只绑定 [GlobeHostController] 门面：每帧取回 [FrameSnapshot]，按快照组织星空、
 * 海洋球壳、势力色块、大圆路线、光针、地名标签等自绘 pass；不包裹 MaterialTheme，
 * 颜色全部走 [GlobeTokens] 12 色 token，地貌数据色取门面 spec 派生。
 *
 * D45 拆分：回放控制台五组件下沉 [ReplayConsole]，地球仪态 pass 下沉 [EarthGlobePass]；
 * 本壳只留状态提升、帧节拍、三棵手势 pointerInput、顶栏、兜底横幅与星空 Sheet 挂载。
 *
 * 边界兜底：离线 / 无缓存 / 无战役时门面仍返回带齐路线、光针、标签、势力的兜底快照，
 * 本壳按快照照常成图，不出现空白球；真实 GLES 渲染后端留后续切片，当前为 Compose
 * Canvas 正交投影的程序化舆图。
 */
@Composable
fun GlobeScreenHost(
    host: GlobeHostController = remember { GlobeHostController() },
    onBack: () -> Unit = {},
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
    // 观测点注入（§十三.5 / §十四.2，N3）：装配期取系统最后一次已知定位写入门面；
    // 未授权 / 无定位提供者 / 无缓存定位时回落控制器默认长安示意，observerIsDefault 置 true，
    // 顶栏明示「示意」，不静默不注入、不弹权限墙。选点反向链另由 SkyInputHandler.setObserver 覆盖。
    var observerIsDefault by remember { mutableStateOf(true) }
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
    val scope = rememberCoroutineScope()
    val skyHandler = remember {
        SkyInputHandler(
            controller = host.controller,
            renderer = SkyCanvasRenderer,
            pyramidLoader = { level -> starStore.ensurePyramid(level, StarStoreProvider.pyramidCacheDir) },
            onPyramidError = { msg -> SkyCanvasRenderer.externalPyramidError = msg },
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
    SkyCanvasRenderer.retryAction = {
        StarStoreProvider.invalidate()
        starStore = StarStoreProvider.get(context.assets)
        bindPyramidProgress(starStore)
        // 重试后清掉旧外部错误提示与进度面，避免上一轮坏片文案残留。
        SkyCanvasRenderer.externalPyramidError = null
        SkyCanvasRenderer.externalPyramidProgress = -1f
    }

    // 帧节拍：推进门面一帧并取回不可视快照；离开组合时循环随 LaunchedEffect 取消，不白烧 GPU。
    LaunchedEffect(Unit) {
        withFrameNanos { now -> lastFrameNanos = now }
        while (true) {
            withFrameNanos { now ->
                val dtSec = ((now - lastFrameNanos).coerceAtLeast(0L)) / 1_000_000_000.0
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
        GlobeCanvas(host, snapshot, viewport, labelPaint, starStore, density)

        // 顶栏：返回 + 标题 + 兜底档位徽记。
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "←",
                style = TextStyle(
                    color = Color(GlobeTokens.textSecondary),
                    fontSize = 18.sp,
                ),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .pointerInput(Unit) { detectTapGestures { onBack() } },
            )
            BasicText(
                text = "舆图地球仪",
                style = TextStyle(
                    color = Color(GlobeTokens.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            // W906 闭环入口：顶栏「星图」跳转独立星空天象页（SkyActivity）。
            BasicText(
                text = "星图",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .padding(start = 16.dp)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            // 跳转前把地球页当前观测点 / 地平下沉角 / 相机姿态拍一份标量快照塞进 extras：
                            // 口径同 SheetOpenSnapshot 不可变快照；天象页只读本快照，不持门面引用、
                            // 不挂监听器或协程，返回后地球页姿态与观测点由门面原样自持，不被反写。
                            val skyIntent = Intent(context, SkyActivity::class.java).apply {
                                putExtra(SkyActivity.EXTRA_OBSERVER_LAT, host.controller.currentObserver.latDeg)
                                putExtra(SkyActivity.EXTRA_OBSERVER_LON, host.controller.currentObserver.lonDeg)
                                putExtra(SkyActivity.EXTRA_HORIZON_DIP_DEG, host.controller.currentHorizonDipDeg)
                                putExtra(SkyActivity.EXTRA_YAW_DEG, host.controller.handOffPose.yawDeg)
                                putExtra(SkyActivity.EXTRA_PITCH_DEG, host.controller.handOffPose.pitchDeg)
                            }
                            context.startActivity(skyIntent)
                        }
                    },
            )
            // W912 闭环入口：顶栏「回放」跳转独立战役回放页（ReplayActivity）。
            BasicText(
                text = "回放",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .padding(start = 16.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { context.startActivity(Intent(context, ReplayActivity::class.java)) }
                    },
            )
            // W938 闭环入口：顶栏「地图」跳转三模宿主（球面 / 平面 / 穿越 可切换容器）。
            BasicText(
                text = "地图",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .padding(start = 16.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { context.startActivity(Intent(context, MapShellActivity::class.java)) }
                    },
            )
            // N-020 道相入口：顶栏新增一枚国学签（与星图 / 回放 / 地图同排；不动既有签的手势与热区）。
            // 250ms 弹簧复用卡片基座弹簧参数（CosmoParams.SWITCH_DURATION_MS = DURATION_CARD=250，§4.7.4）；
            // 再点回地相走 exitCosmo，快照 cosmo 归 null，图元零残留。
            val cosmoActive = snapshot.cosmo != null
            val cosmoTabAlpha by animateFloatAsState(
                targetValue = if (cosmoActive) 1f else CosmoParams.ANCHOR_ALPHA_DORMANT,
                animationSpec = spring(
                    dampingRatio = CardTokens.cardSpringDamping,
                    stiffness = CardTokens.cardSpringStiffness,
                ),
                label = "cosmoTabAlpha",
            )
            BasicText(
                text = "国学",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold).copy(alpha = cosmoTabAlpha),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .padding(start = 16.dp)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (cosmoActive) host.exitCosmo() else host.enterCosmo()
                        }
                    },
            )
            Spacer(Modifier.weight(1f))
            // 观测点口径明示：未取到定位时标长安示意，避免默认观测点被当成真实定位（§十三.5）。
            BasicText(
                text = if (observerIsDefault) "观测点 长安·示意" else "观测点 定位",
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            BasicText(
                text = host.degradationLabel(snapshot.degradation),
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        // 离线兜底横幅：程序化档位时明示已走种子 / 程序化舆图，纹理就位后自动替换。
        if (snapshot.degradation == DegradationLevel.PROCEDURAL_ONLY) {
            BasicText(
                text = "未联网 · 种子舆图兜底，纹理就位后自动替换",
                style = TextStyle(
                    color = Color(GlobeTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp),
            )
        }

        // 底部回放控制台：战役信息 + 横选 chips + 金线时间轴 + 播放控制 + 势力图例。
        ReplayConsole(
            host,
            snapshot,
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
        )

        // 道相四挂件（N-020）：snapshot.cosmo 为 null 时四件一律不渲染（零残留，冲突 13）；
        // 卦条左缘、历法牌底部、节气盘右下拇指区、月令卡由历法牌轻点弹出。
        val cosmo = snapshot.cosmo
        var yuelingOpen by remember { mutableStateOf(false) }
        // 退出道相时月令卡开关一并回收；快照 null 后不留半张卡（跨态约束 1：返回后相位一字不差）。
        LaunchedEffect(cosmo == null) {
            if (cosmo == null) yuelingOpen = false
        }
        if (cosmo != null) {
            // 降级 L3 只在挂件侧可观测：档位由宿主逐帧传下去，子件不自己读控制器。
            val degradeLevel = host.cosmoDegrade.level
            GuaStrip(
                state = cosmo,
                enabled = true,
                stripStatic = degradeLevel.stripStatic,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp),
            )
            CalendarPlate(
                state = cosmo,
                enabled = true,
                onOpen = { yuelingOpen = true },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 150.dp),
            )
            JieqiDial(
                state = cosmo,
                enabled = true,
                onSnapToJieqi = { jieqi -> host.snapCosmoToJieqi(jieqi) },
                onResetToLive = { host.resetCosmoClock() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 120.dp),
            )
            if (yuelingOpen) {
                YuelingSheet(
                    state = cosmo,
                    onDismiss = { yuelingOpen = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                )
            }
        }

        // 数据署名（C 件）：右上角可见处展示 HYG v41 · CC BY-SA 4.0 四要素，既有锚色弱化。
        SkyAttribution(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 12.dp),
        )

        // 星空 Sheet（§九.3）：仅选中星时出现。关闭只隐藏卡片本地态；门面 dismissSheet 不清
        // selectedId、不回写相机姿态——关闭前后相机姿态与选中 id 逐位相等（§十四.12）。
        val skyNames = remember {
            // 为什么走门面：星名 CSV 可能随数据包下发，直读内置 assets 在目录被排除时会抛 FileNotFoundException；
            // DataAssets 包优先、内置回落，缺件返 null。缺件表现：nameProvider 为 null，Sheet 按星编号兜底显示，不崩。
            runCatching {
                DataAssets.readText("astro/star_names.csv")?.lines()?.let { CsvSkyNameProvider(it) }
            }.getOrNull()
        }
        val sheetSelectedId = snapshot.sky?.selectedId
        // 卡片可见性本地态：选中 id 切换时重新出卡；关闭只是隐藏，不动帧内选中态与姿态。
        var sheetHidden by remember { mutableStateOf(false) }
        LaunchedEffect(sheetSelectedId) { sheetHidden = false }
        if (sheetSelectedId != null && !sheetHidden) {
            SkySheet(
                selectedId = sheetSelectedId,
                store = starStore,
                nameProvider = skyNames,
                onDismiss = {
                    // 关闭意图回传门面：快照（姿态 + 选中 id）原样保留供逐位比对；本地隐藏卡片。
                    host.controller.dismissSheet()
                    sheetHidden = true
                },
            )
        }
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
) {
    val (w, h) = viewport
    Canvas(Modifier.fillMaxSize()) {
        if (w <= 0f || h <= 0f) return@Canvas
        SkyCanvasRenderer.offline = !host.controller.scene.fallback.online
        SkyCanvasRenderer.draw(drawContext.canvas.nativeCanvas, snapshot, w, h, labelPaint, store = store, density = density)
        EarthGlobePass(this, host, snapshot, viewport, labelPaint, density)
    }
}

/** onSizeChanged 的 Compose 兼容包装，避免本文件直接依赖 Modifier 扩展版本差异。 */
private fun Modifier.onSizeChangedCompat(onSize: (Float, Float) -> Unit): Modifier =
    this.then(
        Modifier.onSizeChanged { size ->
            onSize(size.width.toFloat(), size.height.toFloat())
        },
    )
