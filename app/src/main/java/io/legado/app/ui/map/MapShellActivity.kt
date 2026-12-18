package io.legado.app.ui.map

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.annotation.DrawableRes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.render.ReadDrawGate
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkIconSet
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.main.PlaceMapActivity
import io.legado.app.ui.map.crossing.shell.CrossingCampaignShell
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import io.legado.app.ui.map.globe.host.GlobeHostController
import io.legado.app.ui.map.globe.host.GlobeScreenHost
import io.legado.app.ui.map.globe.host.MapLayerToggles
import io.legado.app.ui.map.globe.offline.TextureKind
import io.legado.app.ui.map.planar.relativity.RelativityPlanarPanel
import io.legado.app.utils.NetworkUtils
import io.legado.app.ui.map.sandbox.LiteratureSceneLoader
import io.legado.app.ui.map.sandbox.SandboxScreenHost
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 舆图单壳五槽宿主（球面 / 平面 / 沙盘 / 星空 / 穿越 可切换容器；契约 211 D17）。
 *
 * 职责：顶栏五态切换 chip + 中国/世界区 chips；内容区按模式嵌入既有渲染入口——
 * 球面 [GlobeScreenHost]、平面 [PlaceMapActivity]（WebView 宿主 Activity，壳内以启动卡进入，
 * Android 不支持在 Compose 树内嵌套另一个 Activity）、沙盘 [SandboxScreenHost]、
 * 星空（同一 [GlobeScreenHost] 的 enterSky 态）、穿越 [CrossingCampaignShell]。
 *
 * 状态保留：五槽同时留在组合树内，非当前模以零尺寸 + 全透明隐藏，切走不 dispose，
 * 切回时各模内部 remember 状态（地球仪姿态、穿越回合 / 存档）一字不重置；切换口径只走
 * 纯 JVM [MapShellController]，结果态 / 保留标记 / 读数均可单测。
 *
 * 兜底：某模装配失败只在该模内容区出错误条，另两模照常可切可渲染，整页不崩、不留白屏；
 * 错误条上给五视图 chip，允许直接切回其他槽。
 */
class MapShellActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 入口六个主入口 + 二附：全部摊成标量再解析，壳只为「一个请求」服务（原文-10 §二）。
        // 解析放在 Activity 里而不是 Composable 里：extras 只在进程/配置变化时重读一次，
        // 重建（旋转、分屏）不会因为重读 intent 把用户已经切到的视图打回入口默认值。
        val request = if (savedInstanceState == null) {
            sanitize(
                MapShellEntry.resolve(
                    view = intent?.getStringExtra(EXTRA_VIEW),
                    region = intent?.getStringExtra(EXTRA_REGION),
                    subject = intent?.getStringExtra(EXTRA_SUBJECT),
                    lat = intent?.let { if (it.hasExtra(EXTRA_LAT)) it.getDoubleExtra(EXTRA_LAT, Double.NaN) else null },
                    lng = intent?.let { if (it.hasExtra(EXTRA_LNG)) it.getDoubleExtra(EXTRA_LNG, Double.NaN) else null },
                    bookKey = intent?.getStringExtra(EXTRA_BOOK_KEY),
                    chapter = intent?.getStringExtra(EXTRA_CHAPTER),
                    placeId = intent?.getStringExtra(EXTRA_PLACE_ID),
                ),
            )
        } else {
            MapShellEntry.resolve(
                view = savedInstanceState.getString(STATE_VIEW),
                region = savedInstanceState.getString(STATE_REGION),
                subject = savedInstanceState.getString(STATE_SUBJECT),
                bookKey = savedInstanceState.getString(STATE_BOOK_KEY),
                chapter = savedInstanceState.getString(STATE_CHAPTER),
                placeId = savedInstanceState.getString(STATE_PLACE_ID),
            )
        }
        setContent {
            MapShellScreen(
                request = request,
                onBack = { finish() },
                onStateChanged = { mode, region -> sanitizeState(mode, region) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // 地图前台：置抑制闸，阅读页 onDraw 空返回，不与地图抢 GPU 线程（切片-21 · 21-5）。
        ReadDrawGate.suppress(HOST_MAP_SHELL)
    }

    override fun onPause() {
        // 成对摘牌：地图退后台 / 关闭后解除抑制，阅读页切回首帧即恢复绘制，不留空白态。
        ReadDrawGate.release(HOST_MAP_SHELL)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // 只存标量：壳里的视图 / 区 / 专题都可从这三个字符串复原，不存对象引用，避免持 Activity 泄漏。
        // 专题必须一起存：onCreate 恢复分支一直在读 STATE_SUBJECT，但这里原先没写，
        // 于是从「党史 / 长征 / 人物行迹 / 本书地理」进壳后转屏或被系统回收，专题就静默变回 NONE——
        // 视图和区看着还在，专题语义（配色、默认区、标签口径）已经丢了，是最难被发现的那种降级。
        outState.putString(STATE_VIEW, lastView)
        outState.putString(STATE_REGION, lastRegion)
        outState.putString(STATE_SUBJECT, lastSubject)
        outState.putString(STATE_BOOK_KEY, lastBookKey)
        outState.putString(STATE_CHAPTER, lastChapter)
        outState.putString(STATE_PLACE_ID, lastPlaceId)
    }

    /** 当前视图 / 区名 / 专题的最近一次读数（切换时经 [onStateChanged] 回填，供重建复原）。 */
    private var lastView: String = MapMode.GLOBE.name
    private var lastRegion: String = MapShellEntry.Region.CN.name
    private var lastSubject: String = MapShellEntry.Subject.NONE.name

    /** 名著场景分量读数：壳内 chip 不回写，入口解析落一次即供重建复原。 */
    private var lastBookKey: String? = null
    private var lastChapter: String? = null
    private var lastPlaceId: String? = null

    private fun sanitize(request: MapShellEntry.Request): MapShellEntry.Request {
        sanitizeState(request.view, request.region)
        // 专题在壳内不随 chip 变化（chip 只切视图 / 区），所以入口解析完就落一次读数即可。
        lastSubject = request.subject.name
        lastBookKey = request.bookKey
        lastChapter = request.chapter
        lastPlaceId = request.placeId
        return request
    }

    private fun sanitizeState(mode: MapMode, region: MapShellEntry.Region) {
        lastView = mode.name
        lastRegion = region.name
    }

    companion object {
        /** 抑制闸宿主标识（21-5）：舆图单壳持牌，成对 onResume/onPause 调用。 */
        private const val HOST_MAP_SHELL: String = "map-shell"

        /** 初始视图；取 [MapMode] 名或中文短签，非法值由 [MapShellEntry.resolve] 收口。 */
        const val EXTRA_VIEW: String = "map.extra.view"

        /** 舆图分区；取 CN/WORLD 或「中国/世界」。 */
        const val EXTRA_REGION: String = "map.extra.region"

        /** 专题意图；MARX/PARTY/CAMPAIGN/PERSON/BOOK，缺省 = 普通进入。 */
        const val EXTRA_SUBJECT: String = "map.extra.subject"

        /** 定位键纬度；与 [EXTRA_LNG] 必须成对给出。 */
        const val EXTRA_LAT: String = "map.extra.lat"

        /** 定位键经度；与 [EXTRA_LAT] 必须成对给出。 */
        const val EXTRA_LNG: String = "map.extra.lng"

        /** 名著场景书名分量；缺省 / 非法回落内置 honglou 场景（见 LiteratureSceneLoader）。 */
        const val EXTRA_BOOK_KEY: String = "map.extra.book_key"

        /** 回跳阅读页章节锚点（纯标量，可空）。 */
        const val EXTRA_CHAPTER: String = "map.extra.chapter"

        /** 回跳阅读页地点锚点（纯标量，可空）。 */
        const val EXTRA_PLACE_ID: String = "map.extra.place_id"

        private const val STATE_VIEW: String = "map.state.view"
        private const val STATE_REGION: String = "map.state.region"
        private const val STATE_SUBJECT: String = "map.state.subject"
        private const val STATE_BOOK_KEY: String = "map.state.book_key"
        private const val STATE_CHAPTER: String = "map.state.chapter"
        private const val STATE_PLACE_ID: String = "map.state.place_id"
    }
}

/**
 * 五槽宿主 Compose 壳；[onBack] 回退由 Activity 接线（finish）。
 * [request] 是入口解析结果：初始视图与分区，缺省时按地球仪 + 中国开。
 */
@Composable
private fun MapShellScreen(
    request: MapShellEntry.Request,
    onBack: () -> Unit,
    onStateChanged: (MapMode, MapShellEntry.Region) -> Unit,
) {
    val context = LocalContext.current
    // 壳层取色只走当前皮肤色板；间距 / 圆角收口 ComponentTokens，不内联写 hex。
    val palette = LocalSkin.current.palette
    // 页面进场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)
    val controller = remember { MapShellController(request.view) }
    var current by remember { mutableStateOf(controller.current) }
    var region by remember { mutableStateOf(request.region) }
    // 两个地球槽共用的图层开关：同一份状态，切槽不出现「球面关了、星空又开着」。
    val sharedToggles = remember { MapLayerToggles() }
    // 失败重试计数：某个槽装配抛异常后停在 Failed，光切走再切回不会重新装配——
    // 用户看到的是「这一页永远坏的」。点它自己的 chip 会把计数 +1，key 变化即丢弃旧树重装。
    val retryEpochs = remember { mutableStateMapOf<MapMode, Int>() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 绢底不是一块死色：自上而下从纸基过渡到浮起面的极浅梯度，
            // 让顶栏区与内容区有纸面受光的层次。两个色都取自当前皮肤色板，不引入新色号。
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(palette.paperBase),
                        Color(palette.paperRaised),
                    ),
                ),
            )
            .springEnter(enter),
    ) {
        // 槽位惰性装配：只有「访问过」的槽才进组合树，之后一直留着（零尺寸透明隐藏），
        // remember 状态不随切走销毁。五个槽一次全装的话，首帧要同时跑两个地球壳、
        // 一个沙盘壳、一个推演壳的初始化——用户只想看地图，却先付了另外三个引擎的启动钱。
        MapMode.entries.forEach { mode ->
            // 是否装配过由控制器这一份「保留集合」说话（`select` 时记入），壳内不再另存一份清单：
            // 两份清单会出现「控制器以为装过、壳以为没装」的分叉，正是最容易长出幽灵槽的地方。
            if (!controller.isRetained(mode)) return@forEach
            // key(mode) 是必需的，不是装饰：惰性装配会让 forEach 的迭代次数在运行中变化，
            // 没有稳定 key 时 Compose 按调用顺序分配 slot，插入一个槽会让后面所有槽的状态错位
            // （典型表现：切进星空再切回沙盘，沙盘相机接到星空那一组的记忆）。
            key(mode, retryEpochs[mode] ?: 0) {
                val visible = mode == current
                val paneAlpha by animateFloatAsState(
                    targetValue = if (visible) 1f else 0f,
                    animationSpec = shellSpring(),
                    label = "map-shell-pane-alpha",
                )
                Box(
                    modifier = Modifier
                        .then(if (visible) Modifier.fillMaxSize() else Modifier.size(0.dp))
                        .alpha(paneAlpha),
                ) {
                    MapPane(
                        mode = mode,
                        controller = controller,
                        // 只有当前槽位推进帧：隐藏槽停帧不拆树，状态留着、CPU 不烧。
                        active = visible,
                        layerToggles = sharedToggles,
                        request = request,
                        onLaunchPlanar = {
                            // 平面页既有关口认 wlat/wlng 两个键（见 PlaceMapActivity 读 extras 处），
                            // 有定位键就带过去，落地即飞到该点；没有就不带，让平面页用自己的默认视口。
                            val planar = Intent(context, PlaceMapActivity::class.java)
                            val lat = request.lat
                            val lng = request.lng
                            if (request.hasFocus && lat != null && lng != null) {
                                planar.putExtra("wlat", lat)
                                planar.putExtra("wlng", lng)
                            }
                            context.startActivity(planar)
                        },
                        onSwitchGlobe = {
                            controller.select(MapMode.GLOBE)
                            current = MapMode.GLOBE
                        },
                        onSwitchSky = {
                            controller.select(MapMode.SKY)
                            current = MapMode.SKY
                        },
                        // 壳内「回放」签切到推演槽，不起 ReplayActivity：回放面在壳内已有承载（穿越槽）。
                        onSwitchCrossing = {
                            controller.select(MapMode.CROSSING)
                            current = MapMode.CROSSING
                        },
                    )
                }
            }
        }

        // 顶栏与区切换收在同一列里自然堆叠。原先是两个各自绝对定位的 Row，
        // 区行靠 `padding(top = 56.dp)` 躲顶栏——200% 字号时顶栏会长到 90dp 以上，区行就会压在视图 chip 上。
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                // 刘海 / 挖孔 / 手势条安全区：画布本身要顶着边画（球面铺满才有沉浸感），
                // 但顶栏文字与 48dp 热区不能被挖孔压住，也不能被手势条吞掉。故只给浮层加安全区内距。
                .safeDrawingPadding()
                .padding(ComponentTokens.spaceXl),
        ) {
            // 顶栏：返回 + 专题小签 + 标题 + 五视图 chip + 读数。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShellBackButton(onBack = onBack)
                // 专题意图的可视锚：入口带了 MARX/D19/战役等意图时给一枚小签，
                // 否则六个入口进来长得一模一样，用户不知道自己是从哪个入口来的、也没法判断专题图层该不该在。
                val subjectBadge = subjectLabel(request.subject)
                if (subjectBadge != null) {
                    BasicText(
                        text = subjectBadge,
                        style = TextStyle(
                            color = Color(palette.textTertiary),
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                        modifier = Modifier.padding(start = ComponentTokens.spaceMd),
                    )
                }
                BasicText(
                    text = "舆图",
                    style = TextStyle(
                        color = Color(palette.textPrimary),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                // 五个视图 chip 在 320dp 窄屏上放不下：给权重 + 横滚，宁可让 chip 滚，也不压字号 / 压热区。
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MapMode.entries.forEach { mode ->
                        ShellChip(
                            label = mode.label,
                            active = mode == current,
                            icon = modeIcon(mode),
                            onClick = {
                                // 已是当前槽且上一次装配失败：这一下就是「重试」——清掉失败态、
                                // 计数 +1 让 key 变，旧树被丢弃后重新装配一次；不许让它永久坏着。
                                if (mode == current && controller.outcomeFor(mode) is ModeOutcome.Failed) {
                                    controller.markOutcome(mode, ModeOutcome.Pending)
                                    retryEpochs[mode] = (retryEpochs[mode] ?: 0) + 1
                                } else {
                                    controller.select(mode)
                                    current = mode
                                    onStateChanged(mode, region)
                                }
                            },
                        )
                    }
                }
            }

            // 视图区与分区区之间一道发丝分隔：上下两组 chip 语义不同（切槽 / 切区），
            // 细线把两组热区在视觉上分开，不靠加大间距去猜层级。
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            InkDivider(variant = InkDividerVariant.CLOUD_LINE)
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            // 区切换（中国↔世界，原文-10 §一 右上角「🌐」）：只换区标量并记进重建快照，
            // 视图不动——用户在看地球仪时切区，期望的是镜头去另一片世界，不是被踢回另一个视图。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                // 右对齐 + 8dp 间隔：区 chips 靠右是原文-10「右上角 🌐」的视觉位，
                // 但不能省掉间隔——两个 48dp 热区贴在一起，误触率会明显上升。
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd, Alignment.End),
            ) {
                MapShellEntry.Region.entries.forEach { candidate ->
                    ShellChip(
                        label = candidate.label,
                        active = candidate == region,
                        prefix = "区",
                        onClick = {
                            region = candidate
                            onStateChanged(current, candidate)
                        },
                    )
                }
            }
        }

        // 壳状态回填：视图 / 区任一变化都同步给 Activity，供 onSaveInstanceState 与重建复原。
        LaunchedEffect(current, region) {
            onStateChanged(current, region)
        }

        // 单槽失败错误条：只压在当前槽之上；其余槽不被连带，chip 可直接切回。
        // 放在底部而不是顶部：顶部是顶栏 + 区切换的地盘，用固定 top 偏移去躲它，
        // 200% 字号时顶栏长高就会压上来；底部只有画布，任何时候都不抢位。
        (controller.outcomeFor(current) as? ModeOutcome.Failed)?.let { failed ->
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(ComponentTokens.spaceXl)
                    .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                    .background(Color(palette.paperRaised).copy(alpha = 0.96f))
                    .border(
                        ComponentTokens.borderWidth,
                        Color(palette.strokeHairline),
                        RoundedCornerShape(ComponentTokens.cardRadius),
                    ),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                BasicText(
                    text = "「${current.label}」视图装配失败",
                    style = TextStyle(
                        color = Color(palette.warn),
                        // 14sp 是 §4.2.4 字号下限：错误条再急也不能用 13sp 挤出这一行，
                        // 它就是用户在坏状态下唯一能读到的解释。
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                BasicText(
                    text = failed.message.ifBlank { "该视图初始化异常，可切换到其他视图继续浏览。" },
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = 14.sp,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg)) {
                    MapMode.entries.filter { it != current }.forEach { mode ->
                        ShellChip(
                            label = mode.label,
                            active = false,
                            onClick = {
                                controller.select(mode)
                                current = mode
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 单个模式槽位：按枚举分流到既有渲染入口；装配抛错回写控制器失败态。 */
@Composable
private fun MapPane(
    mode: MapMode,
    controller: MapShellController,
    active: Boolean,
    layerToggles: MapLayerToggles,
    request: MapShellEntry.Request,
    onLaunchPlanar: () -> Unit,
    onSwitchGlobe: () -> Unit,
    onSwitchSky: () -> Unit,
    onSwitchCrossing: () -> Unit,
) {
    when (mode) {
        MapMode.GLOBE -> {
            // 球面入口：直接嵌入地球仪自绘壳；host 由壳内 remember 自建，姿态随槽位保留。
            // onOpenSky 把「星图」改成切槽位而不是另起 Activity：天球星空是同一壳的第四视图（N-019）。
            // host 由壳内 remember 自建但带共享开关：状态随槽位保留，开关跨槽一致。
            // 壳内自建的两个 host 要自己把「网络档位 + 随包素材登记」补齐：这两件事原先只在
            // GlobeActivity 里做，壳里漏做的话，在线用户也会被当成离线走缓存/程序化兜底。
            // 宿主工厂包一层 runCatching：装配期异常若直接冒泡，Compose 会把整页炸掉（用户看到闪退，
            // 而不是「这一页坏了」）。收成 Failed 态后，失败条与 chip 重试接手，整页不崩。
            val globeHost = remember {
                runCatching {
                    GlobeHostController(layerToggles = layerToggles).apply { primeHostForShell() }
                }.getOrNull()
            }
            if (globeHost == null) {
                LaunchedEffect(mode) {
                    controller.markOutcome(mode, ModeOutcome.Failed("球面宿主初始化异常"))
                }
                PaneFailureCard(reason = "球面宿主初始化异常")
                return
            }
            // 入口定位键：地名气泡 / 专题卡带来的经纬度要真的把镜头飞过去，
            // 否则「点鄢陵进来」和「随手点地图进来」看到的是同一张默认视角，入口等于没带参数。
            LaunchedEffect(request) {
                val lat = request.lat
                val lng = request.lng
                if (request.hasFocus && lat != null && lng != null) globeHost.flyTo(lat, lng)
            }
            GlobeScreenHost(
                host = globeHost,
                onBack = {},
                onOpenSky = { onSwitchSky() },
                onOpenReplay = { onSwitchCrossing() },
                hostedInShell = true,
                active = active,
            )
        }

        MapMode.PLANAR -> {
            // 平面槽上下两段：上挂相对论同源平面面板（星下点轨迹 + 可见圈 + 四段数值，只读冻结 JSON）；
            // 下段仍是既有 WebView 平面地图启动卡（PlaceMapActivity 不可在 Compose 树内嵌套）。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ComponentTokens.spaceSm),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                RelativityPlanarPanel(modifier = Modifier.weight(1f))
                Box(modifier = Modifier.weight(1f)) {
                    PlanarLaunchCard(onEnter = onLaunchPlanar, onSwitchGlobe = onSwitchGlobe)
                }
            }
        }

        MapMode.CROSSING -> {
            // 穿越入口：直接嵌入推演自绘壳；回合 / 存档随槽位保留。
            CrossingCampaignShell()
        }

        MapMode.SANDBOX -> {
            // 沙盘入口：3D 地形沙盘自绘壳，相机 / 焦点随槽位 remember 保留，切回不重置姿态。
            // bookKey 取入口分量，缺省回落内置 honglou 场景；回原文回调宿主侧先给无动作兜底：
            // 阅读页章节回跳路由归阅读线交接（见交付报告跨域交接条目），本侧未接路由时点击不崩、不留白。
            SandboxScreenHost(
                modifier = Modifier.fillMaxSize(),
                bookKey = request.bookKey ?: LiteratureSceneLoader.DEFAULT_BOOK_KEY,
                onReturnToSource = { /* 阅读页回跳路由交接给阅读线；本侧无路由时不动作 */ },
            )
        }

        MapMode.SKY -> {
            // 星空入口：同一地球壳，进来先 enterSky 切到天外态；槽位常驻使星空选中星在切走后仍在。
            val skyHost = remember {
                // 走宿主级 enterSky：它带模式互斥（在道相时先退道相），直接摸门面会绕过互斥。
                runCatching {
                    GlobeHostController(layerToggles = layerToggles).apply {
                        primeHostForShell()
                        enterSky(SkyViewMode.SKY_HEAVEN)
                    }
                }.getOrNull()
            }
            if (skyHost == null) {
                LaunchedEffect(mode) {
                    controller.markOutcome(mode, ModeOutcome.Failed("星空宿主初始化异常"))
                }
                PaneFailureCard(reason = "星空宿主初始化异常")
                return
            }
            GlobeScreenHost(
                host = skyHost,
                onBack = {},
                // 星空槽里的「星图」签再点一次就是「还在星空」：给一个切槽位的空转实现，
                // 而不是留 null 让宿主去起 SkyActivity——壳里再起一个星空页，返回栈会多一层。
                onOpenSky = { onSwitchSky() },
                onOpenReplay = { onSwitchCrossing() },
                hostedInShell = true,
                active = active,
            )
        }
    }
    // 装配结果回写：槽位渲染期未抛错即记 Ok；失败态由失败分支在 return 之前经 markOutcome 落位。
    // 为什么放进 LaunchedEffect 而不是组合体直写：组合阶段改 snapshot 状态是 Compose 明令禁止的，
    // 且五个槽同帧装配时会互相触发无意义的重组合；副作用交还 Effect，槽位渲染本身保持纯读。
    LaunchedEffect(mode) {
        if (controller.outcomeFor(mode) is ModeOutcome.Pending) {
            controller.markOutcome(mode, ModeOutcome.Ok)
        }
    }
}

/**
 * 单槽装配失败的占位卡：不空白、不灰屏，明说「哪一槽坏了 + 怎么办」。
 *
 * 为什么不是整页错误页：五个槽位是同一壳里的兄弟，一槽坏只该占自己那一格；
 * 用户还能直接点顶栏切到别的槽（失败条上的 chip 就是给这一步用的）。
 * 为什么文字里要说「切到别的视图」：坏了的时候用户不知道壳还有别的槽可用，会以为整个舆图打不开。
 */
@Composable
private fun PaneFailureCard(reason: String) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised).copy(alpha = 0.72f))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.space2Xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = reason,
                style = TextStyle(
                    color = Color(palette.warn),
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Spacer(Modifier.size(ComponentTokens.spaceMd))
            BasicText(
                text = "可点顶部其它视图继续浏览，或再点本视图标签重试一次",
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

/** 平面模式启动卡：绢帛茶玻面 + 暖金入口文案，点击拉起既有平面地图 Activity。 */
@Composable
private fun PlanarLaunchCard(onEnter: () -> Unit, onSwitchGlobe: () -> Unit) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised).copy(alpha = 0.6f))
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.space2Xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "平面墨卡托",
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.size(ComponentTokens.spaceMd))
        BasicText(
            text = "古今地名舆图 · 瓦片链经 MercatorTilePipeline 收口换算",
            style = TextStyle(
                color = Color(palette.textSecondary),
                // 14sp 是字号下限（切片-27 §4.7.6）：12sp 在 200% 字号下仍偏小，且与正文不同档。
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.size(ComponentTokens.spaceMd))
        // 兜底说明常驻而不是断网才出现：用户点进来之前就该知道平面图依赖在线瓦片，
        // 断网时能主动切地球仪（程序化底图，任何网络状态都成图），不会对着一片灰以为是 bug。
        BasicText(
            text = "平面图依赖在线瓦片；断网可先切「球面」，程序化底图离线也能看",
            style = TextStyle(
                color = Color(palette.textTertiary),
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.size(ComponentTokens.spaceLg))
        Row(
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 主入口与兜底入口都给 48dp 热区：点不中比没有按钮更伤体感。
            LaunchAction(text = "进入平面地图", primary = true, onClick = onEnter)
            LaunchAction(text = "切到球面", primary = false, onClick = onSwitchGlobe)
        }
    }
}

/** 启动卡上的动作：48dp 热区 + 14sp，主次只差颜色 token，不另造字号档。 */
@Composable
private fun LaunchAction(text: String, primary: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "map-shell-launch-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "map-shell-launch-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            // 热区下限 48dp 而不是死高 48dp：200% 字号下 14sp 会涨到 28sp，
            // 死高会把文字切掉半截（用户看到的是一行被削顶的字）。heightIn 让它长高、热区只增不减。
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (primary) Color(palette.gold1) else Color(palette.textSecondary),
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
    }
}

/** 顶栏返回件：按压微缩放 + 金辉泛色，不挂 Material ripple；热区与读屏名保留。 */
@Composable
private fun ShellBackButton(onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "map-shell-back-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "map-shell-back-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onBack,
            )
            // 读屏念「←」是没有意义的字符；这里给它一个动作名。
            .semantics { contentDescription = "返回" }
            .padding(end = ComponentTokens.spaceLg, top = ComponentTokens.spaceLg, bottom = ComponentTokens.spaceLg),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "←",
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 18.sp,
            ),
        )
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
    }
}


/** 视图切换 chip（五槽共用）：暖金选中 / 茶褐未选；高频点选走气泡弹簧高亮。 */
@Composable
private fun ShellChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    // 读屏前缀：同一个 chip 组件既用于「视图」也用于「中国/世界区」，
    // 若都念成「视图中国」，视障用户会以为存在一个叫「中国」的视图。
    prefix: String = "视图",
    // 视图三态图标：球面地球 / 平面 2D / 沙盘 3D；穿越 / 星空暂无规格图标，传 null 只留文字签。
    @DrawableRes icon: Int? = null,
) {
    val palette = LocalSkin.current.palette
    val reduced = LocalSkin.current.motion.reduced
    val chipAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = shellSpring(),
        label = "map-shell-chip-alpha",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "map-shell-chip-press",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "map-shell-chip-scale",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            // 48dp 高热区：10dp 内距在 14sp 下只有 32dp 左右可点，小屏点不中。
            // 用 heightIn 不用 height：200% 字号时文字涨到 28sp，死高会裁员字形上半截。
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics {
                // 读屏要能念出「这是哪个槽、现在是不是当前槽」；只说名字，用户不知道自己切没切过去。
                contentDescription = if (active) "$prefix$label·当前" else "$prefix$label"
                if (active) selected = true
            }
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(
                Color(palette.gold1).copy(alpha = 0.08f + 0.20f * chipAlpha),
            )
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .padding(horizontal = ComponentTokens.spaceLg),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Image(
                    painter = painterResource(icon),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        if (active) Color(palette.gold1) else Color(palette.textSecondary),
                    ),
                    modifier = Modifier
                        .size(16.dp)
                        .padding(end = ComponentTokens.spaceSm),
                )
            }
            BasicText(
                text = label,
                style = TextStyle(
                    color = if (active) Color(palette.gold1) else Color(palette.textSecondary),
                    // 13sp 破 14sp 字号下限（§4.2.4）：顶栏 chip 也是正文级信息，弱化靠颜色。
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.gold1).copy(alpha = 0.10f * overlayAlpha)),
            )
        }
        // 色弱可辨：选中态除了暖金底色与字色，再压一条 2dp 暖金下划线（形状线索）。
        // 只靠色相差时，红绿色弱用户在浅绢底上分不出「当前槽」和「普通槽」。
        if (active) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .width(16.dp)
                    .height(2.dp)
                    .background(Color(palette.gold1)),
            )
        }
    }
}

/** 视图模式 → 规格图标映射；穿越 / 星空两模切片-24 未点名图标，回落纯文字签。 */
@DrawableRes
private fun modeIcon(mode: MapMode): Int? = when (mode) {
    MapMode.GLOBE -> InkIconSet.MAP_GLOBE
    MapMode.PLANAR -> InkIconSet.MAP_2D
    MapMode.SANDBOX -> InkIconSet.MAP_3D
    MapMode.CROSSING, MapMode.SKY -> null
}

/**
 * 宿主切换弹簧：取组件库气泡弹簧档位（阻尼 0.55 / 刚度 300），允许轻微 overshoot 保留呼吸感，
 * 规格值收口 [ComponentTokens]，不在壳内另设 magic number。
 */
private fun <T> shellSpring(): SpringSpec<T> = ComponentTokens.bubbleSpring()

/** 专题意图 → 顶栏小签；NONE 返回 null（不显示空签，避免顶栏多一段空白）。 */
private fun subjectLabel(subject: MapShellEntry.Subject): String? = when (subject) {
    MapShellEntry.Subject.NONE -> null
    MapShellEntry.Subject.MARX -> "马克思行迹"
    MapShellEntry.Subject.PARTY -> "党史"
    MapShellEntry.Subject.CAMPAIGN -> "战役"
    MapShellEntry.Subject.PERSON_TRAIL -> "人物行迹"
    MapShellEntry.Subject.BOOK_PLACES -> "本书地理"
}

/**
 * 壳内自建 host 的开机三件事：网络档位、随包纹理登记、离线素材可用性。
 * 为什么要在壳里单独做：GlobeActivity 那份是它自己的 `onCreate` 里做的，壳没有继承那条路径，
 * 不补就会出现「在线用户被当离线」与「星空纹理未登记而走程序化兜底」两种假降级。
 * 适用条件：仅对壳内新建的 host 调一次，重复调用幂等（都是覆盖写同一个标量/集合项）。
 */
private fun GlobeHostController.primeHostForShell() {
    setOnline(NetworkUtils.isAvailable())
    markAssetCached(TextureKind.STAR_SKY)
    markAssetCached(TextureKind.LABEL_ATLAS)
    markAssetCached(TextureKind.CAMPAIGN_ROUTES)
}
