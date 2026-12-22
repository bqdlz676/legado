package io.legado.app.ui.main

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.help.book.MapTrioPanelAssembler
import io.legado.app.help.book.TrioPanel
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.No3DRuntimeState
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.chrono.EraAnchorResult
import io.legado.app.help.data.DataAssets
import io.legado.app.help.place.PlaceDict
import io.legado.app.help.place.PlaceGeo
import io.legado.app.help.sensor.GyroBridge
import io.legado.app.help.webView.WebProfile
import io.legado.app.help.webView.WebViewSecurityBaseline
import io.legado.app.ui.components.ComponentTokens
import org.json.JSONArray
import org.json.JSONObject

/**
 * 古今地图：点地名进来，看它在今天哪儿、当时周边有哪些都邑山川。
 *
 * 数据接入层只走 D3 地名新栈 [PlaceDict] / [PlaceGeo]（CHGIS 两表 + 18 朝代图层 +
 * Tier 分层 + 同名消歧）；旧的 `help.PlaceGeo` / `help.PlaceTimeDict` 扁平 txt 栈不再读取。
 * D3 是纯 Kotlin / 纯 JVM 目录，无需 Context 预热，查无候选返回空列表，不塞假坐标。
 *
 * 皮层：旧 `activity_place_map.xml`（WebView + 空态 TextView + 推演 chip）已拆除，
 * 改 Compose 装配；WebView 仍走原生互操作（AndroidView），传感器持牌 / JS 桥 / 销毁生命周期
 * 与旧实现逐条对齐，业务路由口径未改。
 *
 * 3D 地形：页内互斥档 [TerrainLayerMode]——默认 WebView 二维沙盘；切到 `TERRAIN_3D` 后
 * 原生 [TerrainGlobeView] 接管，高程 / 投影 / 网格 / 晕渲全走 core/globe 公开 API；两层不同时
 * 附着，手势不并存。地形层装配失败 / 无高程数据时 [onTerrainUnavailable] 回落沙盘，不白屏。
 */
class PlaceMapActivity : AppCompatActivity() {

    // 持有的 WebView 引用：onDestroy 注销传感器并销毁容器，避免 JS 上下文悬空回调
    private var web: WebView? = null

    /** 空态文案：null = 空态隐藏（沙盘可见）；非空 = 地名未收录 / 无坐标，WebView 隐藏。 */
    private var emptyMessage by mutableStateOf<String?>(null)

    /** 3D 地形目标点：两条分支命中点位后填入；空态分支保持 null。 */
    private var terrainTarget by mutableStateOf<TerrainTarget?>(null)

    /** 页内图层互斥档：默认 WebView 二维沙盘；同一时刻只有一层附着到视图。 */
    private var layerMode by mutableStateOf(TerrainLayerMode.WEB_SANDBOX)

    /** 地形层回落提示文案；null = 不展示。 */
    private var terrainNotice by mutableStateOf<String?>(null)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // TERRAIN_3D 直达钩子：terrainMode=TERRAIN_3D（或 terrain3d=true）进入即落 3D 地形档，
        // 与军图聚合「舆图地球仪」进入即 3D 口径一致；缺省回落二维沙盘。
        val terrain3d = intent.getStringExtra("terrainMode") == "TERRAIN_3D" ||
            intent.getBooleanExtra("terrain3d", false)
        if (terrain3d) layerMode = TerrainLayerMode.TERRAIN_3D

        val name = intent.getStringExtra("name").orEmpty()

        // 事件层 tssv 原文：四要素面板就近 / 归并事件用；缺件返 null，面板事件清单落空清单，不崩。
        val eventsText = DataAssets.readText("map/events/events.tssv")

        val wlat = intent.getDoubleExtra("wlat", Double.NaN)
        val wlng = intent.getDoubleExtra("wlng", Double.NaN)
        val isWorld = !wlat.isNaN() && !wlng.isNaN()

        // 先建沙盘 WebView 并配置，加载口径与旧分支一致；空态分支不加载、不显示。
        val w = WebView(this)
        configureWeb(w)
        web = w

        if (isWorld) {
            val payload = JSONObject().apply {
                put("name", name)
                put("lat", wlat)
                put("lng", wlng)
                put("wlat", wlat)
                put("wlng", wlng)
                put("zoom", 5)
                put("modern", "")
                put("note", "世界历史地名")
                put("old", JSONArray())
            }
            w.loadUrl("file:///android_asset/map/three.html?d=" +
                java.net.URLEncoder.encode(payload.toString(), "UTF-8"))
            terrainTarget = TerrainTarget(
                lat = wlat,
                lng = wlng,
                zoom = WORLD_PRESET_ZOOM,
                label = name.ifBlank { "世界地名" },
                worldBranch = true,
                campaignId = intent.getStringExtra("campaign"),
            )
            return setContentView(ComposeView(this).apply {
                setContent {
                    PlaceMapScreen(
                        web = web,
                        emptyMessage = null,
                        target = terrainTarget,
                        mode = layerMode,
                        notice = terrainNotice,
                        panel = null,
                        onBattle = ::openBattle,
                        onSwitchLayer = { layerMode = it },
                        onTerrainUnavailable = ::onTerrainUnavailable,
                    )
                }
            })
        }

        // 锚点年优先取 Intent 透传值，其次共享时空锚点；D3 按此做同名异地的年代消歧
        val yearExtra = intent.getIntExtra("year", Int.MIN_VALUE)
        val year = if (yearExtra != Int.MIN_VALUE) yearExtra else ContextAnchor.get().year

        // D3 新栈：名字 → 全部候选（年代命中优先）→ 默认命中（非 low、非今址参考层）；
        // 默认命中为空时回退候选首项仅作参照，绝不凭空造坐标。
        val candidates = PlaceDict.find(name, year)
        val hit = PlaceDict.defaultOf(candidates) ?: candidates.firstOrNull()
        val geo = hit?.geo ?: hit?.placeId?.let { PlaceGeo.of(it) }

        // 四要素面板：地点 + 人物 + 事件 + 原典出处；查无此地回落未收录卡，不弹空。
        val panel = MapTrioPanelAssembler.assemble(hit, eventsText, hit?.source?.label.orEmpty())

        when {
            hit == null -> {
                // 两表均未收录：走 Missing 兜底，不崩、不空白态之外的假点位
                emptyMessage = if (candidates.isEmpty()) "这个地名还没收录坐标。"
                else "当前年代未命中同名地，可在候选中切换。"
            }

            geo == null || geo.lat == null || geo.lng == null -> {
                // Tier3 文献推定只到县，D3 铁律不给点位坐标；沙盘/二维图都只能标点，
                // 这里把色块说明如实展示出来，不把「大概在某县」伪装成百米精度的点；出处如实标注。
                val citation = hit.source.label.takeIf { it.isNotBlank() }
                emptyMessage = buildString {
                    append(geo?.regionLabel?.takeIf { it.isNotBlank() }
                        ?: hit.note.takeIf { it.isNotBlank() }
                        ?: "此地文献推定到县，未收录可标点的坐标。")
                    if (citation != null) append("\n出处：").append(citation)
                }
            }

            else -> {
                // 周边参照点：从 D3 全量在册条目里取有坐标、距离最近的若干，排除自身；
                // 旧栈的 PlaceGeo.nearby 已随扁平 txt 栈废弃，近邻改在冻结 API `all()` 之上计算。
                val lat = geo.lat
                val lng = geo.lng
                val old = JSONArray()
                val baseLat = lat
                val baseLng = lng
                PlaceDict.all().asSequence()
                    .filter { it.placeId != hit.placeId }
                    .mapNotNull { e ->
                        val g = e.geo ?: return@mapNotNull null
                        val la = g.lat ?: return@mapNotNull null
                        val ln = g.lng ?: return@mapNotNull null
                        Neighbor(e.name, la, ln, e.note, dist2(la, ln, baseLat, baseLng))
                    }
                    .sortedBy { it.dist2 }
                    .take(8)
                    .forEach { n ->
                        old.put(JSONObject().apply {
                            put("name", n.name)
                            put("lat", n.lat)
                            put("lng", n.lng)
                            put("modern", n.modern)
                        })
                    }

                // 今址 / 沿革说明：实体沿革注 → 色块推定说明 → 出处标注，逐级兜底；
                // regionLabel 本身可空，必须走安全调用再交给 takeIf。
                val modern = hit.note.takeIf { it.isNotBlank() }
                    ?: geo.regionLabel?.takeIf { it.isNotBlank() }
                    ?: hit.source.label

                // 点面铁律：只有可落点位的 Tier1/Tier2 点实体给高倍缩放；面 / 色块压到低倍
                val zoom = when {
                    geo.canPlotPoint -> 8
                    geo.isBlock -> 6
                    else -> 8
                }

                // 出处标注：Tier2 谭图 / CHGIS 考证坐标必须把图幅记录号带进地图出口；
                // 无锚点年时朝代档显式标「年代未定」，不留空串。
                val citation = hit.source.label.takeIf { it.isNotBlank() }
                val eraLabel = ContextAnchor.eraOf(year)?.takeIf { it.isNotBlank() }
                    ?: EraAnchorResult.UNKNOWN_LABEL
                val payload = JSONObject().apply {
                    put("name", hit.name.ifBlank { name })
                    put("lat", lat)
                    put("lng", lng)
                    put("modern", modern)
                    put("zoom", zoom.toDouble())
                    put("old", old)
                    put("year", year ?: Int.MIN_VALUE)
                    put("era", eraLabel)
                    put("kind", hit.kind.code.toString())
                    put("tier", hit.tier.level)
                    citation?.let { put("source", it) }
                }

                val data = java.net.URLEncoder.encode(payload.toString(), "UTF-8")
                w.loadUrl("file:///android_asset/map/three.html?d=$data")
                terrainTarget = TerrainTarget(
                    lat = lat,
                    lng = lng,
                    zoom = zoom,
                    label = hit.name.ifBlank { name },
                    worldBranch = false,
                    campaignId = intent.getStringExtra("campaign"),
                )
            }
        }

        setContentView(ComposeView(this).apply {
            setContent {
                PlaceMapScreen(
                    web = web,
                    emptyMessage = emptyMessage,
                    target = terrainTarget,
                    mode = layerMode,
                    notice = terrainNotice,
                    panel = panel,
                    onBattle = ::openBattle,
                    onSwitchLayer = { layerMode = it },
                    onTerrainUnavailable = ::onTerrainUnavailable,
                )
            }
        })
    }

    /** 推演入口：旧 `btn_battle` 点击动线原样保留，战役缺省 `gaixia`，年代透传共享锚点。 */
    private fun openBattle() {
        startActivity(
            Intent(this, BattleActivity::class.java).apply {
                putExtra("campaign", intent.getStringExtra("campaign") ?: "gaixia")
                ContextAnchor.getYear()?.let { putExtra("year", it) }
            }
        )
    }

    /**
     * 地形层不可用回落：切回 WebView 二维沙盘并留提示。
     * 触发口径：装配异常 / 高度场为空 / 全链缺瓦（无真实高程）。回落不删地形层状态，
     * 下次切回可重新装配；沙盘 WebView 在 onCreate 已先加载，回落即有画面。
     */
    private fun onTerrainUnavailable(reason: String) {
        layerMode = TerrainLayerMode.WEB_SANDBOX
        terrainNotice = reason
    }

    /** 近邻排序用的中间结构；平方距离（经度按 0.85 压扁，近似同纬度投影，仅用于就近排序）。 */
    private data class Neighbor(
        val name: String,
        val lat: Double,
        val lng: Double,
        val modern: String,
        val dist2: Double,
    )

    private fun dist2(lat: Double, lng: Double, baseLat: Double, baseLng: Double): Double {
        val dx = (lng - baseLng) * 0.85
        val dy = lat - baseLat
        return dx * dx + dy * dy
    }

    private fun configureWeb(web: WebView): WebView {
        val settings = web.settings
        // R15 安全基线：LocalAsset 剖面——可读仓内 android_asset 同源脚本，但关闭 file 跨文件读取与 content 访问。
        WebViewSecurityBaseline.apply(settings, WebProfile.LocalAsset, "PlaceMapActivity")
        WebViewSecurityBaseline.applyCookiePolicy(web, "PlaceMapActivity")
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        // 仓内此前无任何 JS 桥：这里新建 GyroHost，暴露姿态四元数拉取 / 降级状态查询
        web.addJavascriptInterface(GyroHost(), "GyroBridge")
        WebViewSecurityBaseline.auditBridge("PlaceMapActivity", "GyroBridge")
        this.web = web
        return web
    }

    @Suppress("DEPRECATION")
    override fun onResume() {
        super.onResume()
        // 切回前台重申领；地形层 / 空数据分支 WebView 未附着，不申领传感器，省功耗（N5 持牌口径）
        val webActive = layerMode == TerrainLayerMode.WEB_SANDBOX && emptyMessage == null
        if (webActive) {
            GyroBridge.setDisplayRotation(windowManager.defaultDisplay.rotation)
            GyroBridge.acquire(HOST_MAP, this)
        } else {
            GyroBridge.release(HOST_MAP)
        }
    }

    override fun onPause() {
        // 切后台交还持牌；引用计数下不打断仍在用桥的其他宿主（N5）
        GyroBridge.release(HOST_MAP)
        super.onPause()
    }

    override fun onDestroy() {
        GyroBridge.release(HOST_MAP)
        web?.apply {
            loadUrl("about:blank")
            stopLoading()
            destroy()
        }
        web = null
        super.onDestroy()
    }

    /**
     * JS ↔ 原生桥对象。方法在 JS 线程被调起，只做纯数据取出，不碰 WebView 本身；
     * WebView 销毁后即便残留调用，也不会再 evaluateJavascript。
     */
    private inner class GyroHost {
        /** 每帧拉一条最新四元数，格式 "w,x,y,z"；空队返回空串。 */
        @android.webkit.JavascriptInterface
        fun pull(): String {
            val q = GyroBridge.drainLatest() ?: return ""
            return "${q[0]},${q[1]},${q[2]},${q[3]}"
        }

        /** 兜底融合矩阵分支：JS 端强制锁权重 0.04。 */
        @android.webkit.JavascriptInterface
        fun degraded(): Boolean = GyroBridge.degraded

        /** 是否有可用传感器；false 时 JS 端隐藏陀螺仪入口。 */
        @android.webkit.JavascriptInterface
        fun available(): Boolean = GyroBridge.level > 0
    }

    companion object {
        /** N5 持牌标识：与书架 / 沙盘宿主区分，release 只摘自己的牌，不连带他人。 */
        private const val HOST_MAP = "place-map"

        /** 世界历史地名分支预设缩放档；与既有 payload `zoom: 5` 同口径。 */
        private const val WORLD_PRESET_ZOOM = 5
    }
}

/**
 * 古今地图 Compose 屏：沙盘 WebView 或 3D 地形层按互斥档二选一附着，空态文案居中，
 * 图层切换 / 推演 chip 浮于右上。旧 XML 三层叠放层级与位置逐一对齐。
 *
 * 手势互斥：`TERRAIN_3D` 档下 WebView 不进组合，手势只由 [TerrainGlobeView] 的 Canvas 接管；
 * `WEB_SANDBOX` 档下地形层不进组合，手势归 WebView。两层从不叠放，不存在两套交互抢手势。
 */
@Composable
private fun PlaceMapScreen(
    web: WebView?,
    emptyMessage: String?,
    target: TerrainTarget?,
    mode: TerrainLayerMode,
    notice: String?,
    panel: TrioPanel?,
    onBattle: () -> Unit,
    onSwitchLayer: (TerrainLayerMode) -> Unit,
    onTerrainUnavailable: (String) -> Unit,
) {
    // R14 关 3D：订阅实时态；为真时不挂载 3D 地形层，回落既有沙盘 WebView 档。
    val threeDDisabled by No3DRuntimeState.no3DState.collectAsState(initial = AppConfig.no3D)
    Box(Modifier.fillMaxSize().background(ComponentTokens.bgPage)) {
        when {
            emptyMessage != null -> BasicText(
                text = emptyMessage,
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 15.sp),
                modifier = Modifier.align(Alignment.Center),
            )

            mode == TerrainLayerMode.TERRAIN_3D && target != null && !threeDDisabled -> TerrainGlobeView(
                target = target,
                modifier = Modifier.fillMaxSize(),
                onUnavailable = onTerrainUnavailable,
            )

            web != null -> AndroidView(
                factory = { web },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 84.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!notice.isNullOrBlank()) {
                BasicText(
                    text = notice,
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
                    modifier = Modifier.padding(end = 10.dp),
                )
            }

            LayerChip(
                label = "沙盘",
                active = mode == TerrainLayerMode.WEB_SANDBOX,
                onClick = { onSwitchLayer(TerrainLayerMode.WEB_SANDBOX) },
            )
            LayerChip(
                label = "地形",
                active = mode == TerrainLayerMode.TERRAIN_3D,
                onClick = { onSwitchLayer(TerrainLayerMode.TERRAIN_3D) },
            )
            LayerChip(label = "推演", active = false, accent = true, onClick = onBattle)
        }

        // 四要素面板：地点 / 人物 / 事件 / 原典出处，底部浮卡；未收录走兜底句，不弹空卡。
        if (panel != null) {
            TrioPanelCard(
                panel = panel,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** 右上功能 chip：沙盘 / 地形为图层互斥切换，推演为路由跳转；描边随激活态收口。 */
@Composable
private fun LayerChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    accent: Boolean = false,
) {
    Box(
        modifier = Modifier
            .padding(start = 8.dp)
            .background(ComponentTokens.bgPage, RoundedCornerShape(3.dp))
            .border(
                1.dp,
                if (active) ComponentTokens.textAccent else ComponentTokens.colorDivider,
                RoundedCornerShape(3.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (accent) ComponentTokens.textAccent else ComponentTokens.textPrimary,
                fontSize = 13.sp,
            ),
        )
    }
}

/**
 * 四要素面板浮卡：地点名 + 沿革 / 人物 / 事件 / 原典出处；清单为空不画空段，
 * 未收录挂兜底句；所有文案直取 [TrioPanel] 条目字段，不在画面层补造出处。
 */
@Composable
private fun TrioPanelCard(
    panel: TrioPanel,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.sheetRadius))
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.sheetRadius))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (panel.missing) {
                BasicText(
                    text = panel.message,
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                )
            } else {
                panel.place?.let { place ->
                    BasicText(
                        text = place.name,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (place.note.isNotBlank()) {
                        BasicText(
                            text = place.note,
                            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                        )
                    }
                }
                panel.persons.forEach { person ->
                    val role = person.role
                    BasicText(
                        text = "人物 · ${person.name}${if (role.isNotBlank()) "（$role）" else ""}",
                        style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                    )
                }
                panel.events.forEach { event ->
                    val chapter = event.chapter
                    BasicText(
                        text = "事件 · ${event.title}${if (chapter.isNotBlank()) "（$chapter）" else ""}",
                        style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                    )
                }
                if (panel.citation.isNotBlank()) {
                    BasicText(
                        text = "出处：${panel.citation}",
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}
