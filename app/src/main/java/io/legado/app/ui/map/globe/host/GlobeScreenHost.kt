package io.legado.app.ui.map.globe.host

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.map.MapShellActivity
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.data.StarStoreProvider
import io.legado.app.ui.map.globe.astro.ui.CsvSkyNameProvider
import io.legado.app.ui.map.globe.astro.ui.SkyAttribution
import io.legado.app.ui.map.globe.astro.ui.SkySheet
import io.legado.app.ui.map.globe.astro.ui.YuelingSheet
import io.legado.app.ui.map.globe.astro.ui.cosmo.CalendarPlate
import io.legado.app.ui.map.globe.astro.ui.cosmo.GuaStrip
import io.legado.app.ui.map.globe.astro.ui.cosmo.JieqiDial
import io.legado.app.ui.map.globe.offline.DegradationLevel
import io.legado.app.ui.map.globe.relativity.RelativityAssets
import io.legado.app.ui.map.globe.relativity.RelativityDataset
import io.legado.app.ui.map.globe.relativity.RelativityDemoController
import io.legado.app.ui.map.globe.relativity.RelativityDemoOverlay
import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.replay.ReplayActivity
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
    // 相对论专题演示（R2）：数据集装配走 DataAssets 包优先 / 内置回落，缺件落 EMPTY 兜底；
    // 控制器自持选中星 / 段序 / 暂停态，3D 球面与 2D 平面两处共用同一实例，不出现两套数。
    var relativityOpen by remember { mutableStateOf(false) }
    val relativityDataset = remember {
        runCatching { RelativityAssets.load() }.getOrNull() ?: RelativityDataset.EMPTY
    }
    val relativityController = remember(relativityDataset) {
        RelativityDemoController(relativityDataset)
    }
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
        GlobeCanvas(host, snapshot, viewport, labelPaint, starStore, density)

        // 图层开关六项（契约 211 / F-12）：一行 chips，关掉的层置灰且点击立即生效。
        // 壳内改挂底部，非壳仍挂顶部，但两处的让位量都按「签那一排的真实高度」算：
        // 签排 = 48dp 热区 + 上下各 16dp 内距 = 80dp，再留 16dp 缝 → 让位 96dp。
        // 原来写 72dp（壳内）与 56dp（非壳）都会压进签排下沿 8dp / 24dp——不是留白多寡问题，
        // 是 chips 压在可点的签上：点 chips 会先被签吃掉，图层开关就成了看着有、点不动的控件。
        LayerChipRow(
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

        // 顶栏：返回 + 标题 + 兜底档位徽记。
        Row(
            modifier = Modifier
                // 壳内把这一排签移到**底部**：壳自己已有一套顶栏（返回 / 标题 / 五视图 chip / 区 chips），
                // 宿主这一排再放顶部就会被壳的顶栏整片盖住——国学签与图层入口在壳里等于消失。
                // 底部只有画布，两套控件各占一端，互不遮挡；安全区内距两处都保留。
                .align(if (hostedInShell) Alignment.BottomStart else Alignment.TopStart)
                .fillMaxWidth()
                // 安全区：顶栏签与读数是可点的，不能被刘海 / 挖孔 / 状态栏压住。
                // 画布本身照旧铺满整屏（沉浸感来自球体顶到边，不来自文字挤到边）。
                .safeDrawingPadding()
                .padding(16.dp)
                // 壳内这排有六段文字（星图 / 回放 / 国学 / 观测点 / 画质降档 L{n} / 底图档位），
                // 320dp 窄屏或 200% 字号下必然超出屏宽；没有滚动容器就是尾部被裁且无从发现。
                // 滚动放在 padding 之后：内距属于视口，不跟着内容一起滚走。
                .then(
                    if (hostedInShell) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 壳内不画自己的返回箭头与标题：壳已经有一套顶栏，两套并排会出现「点了没反应的 ←」
            // （壳里传下来的 onBack 是空实现），也会把壳的标题压成两行。适用条件：hostedInShell 为真。
            if (!hostedInShell) {
                BasicText(
                    text = "←",
                    style = TextStyle(
                        color = Color(GlobeTokens.textSecondary),
                        fontSize = 18.sp,
                    ),
                    modifier = Modifier
                        // 与壳同口径：读屏要念「返回」，热区要够 48dp，且手势要包住内距。
                        .semantics { contentDescription = "返回" }
                        .pointerInput(Unit) { detectTapGestures { onBack() } }
                        .padding(end = 12.dp, top = 12.dp, bottom = 12.dp),
                )
            }
            if (!hostedInShell) BasicText(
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
                // 14sp 纯文字裸热区只有 20dp 左右，小屏点不中；补竖向内距到 48dp 下限。
                // 同一条链上给读屏名字：BasicText 不会自动报无障碍名，视障用户听到的是一片空白。
                modifier = Modifier
                    // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                    // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）。
                    .padding(start = 16.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "星图" }
                    .pointerInput(Unit) {
                        detectTapGestures {
                            // 由壳承载时直接切槽位：同一 canvas 两态，不新起 Activity、不叠一层返回栈。
                            val switchSlot = onOpenSky
                            if (switchSlot != null) {
                                switchSlot()
                                return@detectTapGestures
                            }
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
                // 14sp 纯文字裸热区只有 20dp 左右，小屏点不中；补竖向内距到 48dp 下限。
                // 同一条链上给读屏名字：BasicText 不会自动报无障碍名，视障用户听到的是一片空白。
                modifier = Modifier
                    // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                    // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）。
                    .padding(start = 16.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "战役回放" }
                    .pointerInput(Unit) {
                        detectTapGestures {
                            // 壳内：切到推演（穿越）槽位，不起 Activity（返回栈只留一层壳）。
                            val switchSlot = onOpenReplay
                            if (switchSlot != null) {
                                switchSlot()
                                return@detectTapGestures
                            }
                            // 透传地球仪当前选中战役的 id；无当前战役 / id 空白时不带 extra，
                            // 回放页按既有口径回落种子战役，不崩、不白屏。
                            val replayIntent = Intent(context, ReplayActivity::class.java)
                            host.currentCampaign?.id?.takeIf { it.isNotBlank() }?.let {
                                replayIntent.putExtra(EXTRA_CAMPAIGN_ID, it)
                            }
                            context.startActivity(replayIntent)
                        }
                    },
            )
            // W938 闭环入口：顶栏「地图」跳转五槽舆图壳（球面 / 平面 / 沙盘 / 星空 / 穿越）。
            // 壳内隐藏：已经在壳里再开一个壳，会把返回栈堆成 壳→地球→壳，返回要点三次。
            if (!hostedInShell) BasicText(
                text = "地图",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
                // 14sp 纯文字裸热区只有 20dp 左右，小屏点不中；补竖向内距到 48dp 下限。
                // 同一条链上给读屏名字：BasicText 不会自动报无障碍名，视障用户听到的是一片空白。
                modifier = Modifier
                    // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                    // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）。
                    .padding(start = 16.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "舆图" }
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
                // 热区与读屏同其余顶栏签：48dp 下限 + 名字里带当前态，
                // 否则读屏只会念「国学」，用户不知道自己是在道相里还是在地相里。
                modifier = Modifier
                    // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                    // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）。
                    .padding(start = 16.dp)
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = if (cosmoActive) "国学·道相已开，点击回地相" else "国学·点击进道相"
                    }
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (cosmoActive) host.exitCosmo() else host.enterCosmo()
                        }
                    },
            )
            // R2 相对论四段序列入口：与星图 / 回放 / 国学同排；点开本壳内覆盖层，不起 Activity。
            BasicText(
                text = "相对论",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
                // 热区口径同其余顶栏签：48dp 下限 + 读屏名；内距留给 padding，纵向热区交给 heightIn。
                modifier = Modifier
                    .padding(start = 16.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "相对论四段序列演示" }
                    .pointerInput(Unit) {
                        detectTapGestures { relativityOpen = true }
                    },
            )
            // 道相降档的可见交代：L1 起画面会少画图元，用户不知道就是「卡了」，只会觉得画面坏了。
            // 只在档位非 L0 时出现，平时不占位；文案与档位一一对应，禁止出现空档。
            // 位置从「读数段」提到「签段」：壳内这排是横滑容器，降档徽记必须落在首屏可见区，
            // 否则画面真降档时用户要横向滑一下才知道原因——状态提示藏在滚动之后等于没有。
            val degradeLevel = host.cosmoDegrade.level
            if (degradeLevel != CosmoDegrade.Level.L0) {
                BasicText(
                    text = "画质降档 L${degradeLevel.ordinal}",
                    style = TextStyle(
                        color = Color(GlobeTokens.textTertiary),
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            // 壳内这排是横滑容器，weight 子项在无限宽约束下不被允许（Compose 会直接抛）；
            // 换成固定 24dp 缝，观测点 / 底图档位这两段读数靠横滑取用。
            if (!hostedInShell) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(24.dp))
            // 观测点口径明示：未取到定位时标长安示意，避免默认观测点被当成真实定位（§十三.5）。
            BasicText(
                text = if (observerIsDefault) "观测点 长安·示意" else "观测点 定位",
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    // 11sp 破 14sp 下限（§4.2.4 字号下限）：字号可以弱化到 tertiary 色，但不能破下限。
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            BasicText(
                text = host.degradationLabel(snapshot.degradation),
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    // 档位徽记也要守字号下限：11sp 在小屏 + 200% 缩放下读不出来，弱化靠颜色不靠字号。
                    fontSize = 14.sp,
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
                    // 12sp 破 14sp 下限：横幅是离线态唯一的状态解释，压字号等于让人看不清原因。
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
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
                    // 高度有界才可竖滚（无界高度 + verticalScroll 会抛 infinity 约束）；
                    // 0.72 留出顶栏与底部挂件，短屏也不压到历法牌。
                    .fillMaxHeight(0.72f)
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
            // 系统返回键先收卡再退页：卡开着却直接退出整页，用户会以为刚看的内容被吞了。
            BackHandler(enabled = yuelingOpen) { yuelingOpen = false }
            if (yuelingOpen) {
                // 卡外轻点即收：半屏卡的默认手势期望，否则用户只能去找那个「关闭」字。
                // 透明遮罩而不是加一层暗底：月令卡只是信息层，压暗整个球面会把道相图元一起吃掉。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { yuelingOpen = false } },
                )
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

        // 星空 Sheet（§九.3）：仅选中星时出现。关闭即取消选中（后令口径：清空 selectedId，
        // 关闭链路不写回相机姿态 / 距离，yaw / pitch / zoom 逐位不变，见 SkySheetDismissStateTest）。
        val skyNames = remember {
            // 为什么走门面：星名 CSV 可能随数据包下发，直读内置 assets 在目录被排除时会抛 FileNotFoundException；
            // DataAssets 包优先、内置回落，缺件返 null。缺件表现：nameProvider 为 null，Sheet 按星编号兜底显示，不崩。
            runCatching {
                DataAssets.readText("astro/star_names.csv")?.lines()?.let { CsvSkyNameProvider(it) }
            }.getOrNull()
        }
        val sheetSelectedId = snapshot.sky?.selectedId
        // 卡片可见性本地态：选中 id 切换时重新出卡；关闭回传门面清选中，相机姿态不动。
        var sheetHidden by remember { mutableStateOf(false) }
        LaunchedEffect(sheetSelectedId) { sheetHidden = false }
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

        // R2 相对论覆盖层：本壳内全屏信息层；返回键先收层再退页，与星卡 / 月令卡同一分层口径。
        BackHandler(enabled = relativityOpen) { relativityOpen = false }
        if (relativityOpen) {
            RelativityDemoOverlay(
                controller = relativityController,
                onDismiss = { relativityOpen = false },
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

/**
 * 图层开关六项 chips（契约 211 / F-12 的可见入口）。
 *
 * 〔为什么在这层〕开关状态由 [GlobeHostController.layerToggles] 持有，chips 只读它、只翻它；
 * 不把状态复制进壳内 remember，切视图 / 重组都不会出现「chip 说开着、快照里已经关掉」的双真值。
 *
 * 〔视觉口径〕开：brandGold 字；关：textTertiary 再乘 0.38（与挂件禁用态同档，不新增色号）。
 * 每条热区高 48dp（§4.7.5 下限），间距 8dp；点击立即翻层，无二次确认——图层是可视化开关，不该有确认弹窗。
 *
 * 适用条件：[MapLayer.CONTOUR] / [MapLayer.SATELLITE] / [MapLayer.RIVER] 三层的像素归零要等
 * 快照 layerMask 字段（已登记共享层请求）；在那之前这三条 chip 仍可翻，状态与快照一致，
 * 只是画面差异要等 field 落地才可见——不做假接线（点了什么都不变比没有开关更糟，所以 chip 文字
 * 明确带「待接线」语义）。
 */
@Composable
private fun LayerChipRow(
    toggles: MapLayerToggles,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapLayer.entries.forEach { layer ->
            val on = toggles.isOn(layer)
            val wired = layer == MapLayer.POWER || layer == MapLayer.CITY || layer == MapLayer.ROUTE
            Box(
                modifier = Modifier
                    // 同壳顶栏口径：热区只设下限，字号放大时让它长高而不是裁字。
                    .heightIn(min = 48.dp)
                    .pointerInput(layer, on) { detectTapGestures { toggles.toggle(layer) } }
                    .semantics {
                        contentDescription = "图层${layer.label}·${if (on) "开" else "关"}" +
                            if (wired) "" else "·未接线"
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 色弱可辨：开态额外压一条 2dp 暖金下划线（形状线索），关态无线；
                // 只靠 brandGold / textTertiary 两种色相区分，红绿色弱用户看不出差别。
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(
                        text = layer.label,
                        style = TextStyle(
                            color = if (on) {
                                Color(GlobeTokens.brandGold)
                            } else {
                                Color(GlobeTokens.textTertiary).copy(alpha = DISABLED_CHIP_ALPHA)
                            },
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                    Box(
                        Modifier
                            .width(if (on) 16.dp else 0.dp)
                            .height(2.dp)
                            .background(if (on) Color(GlobeTokens.brandGold) else Color.Transparent),
                    )
                }
            }
        }
    }
}

/** 关态 chip 的 alpha：与挂件禁用态同一档（0.38），二十处开关看起来才是一套东西。 */
private const val DISABLED_CHIP_ALPHA: Float = 0.38f

/** 隐藏槽位的空转周期：250ms 足够快地在切回瞬间接上，又不会让隐藏槽参与每帧竞争。 */
private const val HIDDEN_SLOT_IDLE_MS: Long = 250L

/**
 * 回放页 Intent extra 键：透传地球仪当前选中战役 id。
 * 接收侧 [io.legado.app.ui.map.replay.ReplayActivity] 暂不读 extra（无战役时按既有口径回落种子战役）；
 * 键名在此单点维护，后续接收侧接线时按同一键名回读，禁止两侧另造键名。
 */
private const val EXTRA_CAMPAIGN_ID: String = "io.legado.app.extra.REPLAY_CAMPAIGN_ID"
