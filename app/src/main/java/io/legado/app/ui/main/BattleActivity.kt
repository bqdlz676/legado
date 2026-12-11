package io.legado.app.ui.main

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.JsonParser
import io.legado.app.core.campaign.BattleOutcomeSummaryAdvisor
import io.legado.app.core.campaign.BattleOutcomeSummaryContract
import io.legado.app.core.campaign.BattleReportComposerAdvisor
import io.legado.app.core.campaign.BattleReportComposerContract
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.sensor.GyroBridge
import io.legado.app.ui.map.crossing.engine.CampaignJsonParser
import io.legado.app.ui.map.crossing.model.CampaignDefinition

/**
 * 3D 战役推演沙盘入口。
 *
 * 页面本体是 assets/map/battle.html：Three.js 渲染地形/棋子/兵锋箭头，
 * 推演逻辑在 assets/map/engine.js（纯 JS，离线，和 Android 无关）。
 * 这里只负责给一个能跑 WebGL 的 WebView 和战役 id / 年份。
 *
 * 原生侧：[BattleReplayBridge] 逐回合推进内核（行动序 / 交手结算 / 战果汇总 / 终局判定 /
 * 时间轴编轴），[BattleReplayPanel] 出逐回合卡片；底部概览头仍装配战果战报文稿。
 * 解析 / 内核任一缺位都出兜底文案，不空白、不崩。
 */
class BattleActivity : AppCompatActivity() {

    private var web: WebView? = null

    /** 名册成员原始 JSON 串：供相位表解析；解析失败 / 缺成员保持 null，桥接层回落空相位表。 */
    private var campaignRaw: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val w = WebView(this)
        w.setBackgroundColor(Color.BLACK)
        w.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            allowFileAccess = true
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = true
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_NO_CACHE
        }
        w.webChromeClient = WebChromeClient()
        w.webViewClient = WebViewClient()
        // 仓内此前无任何 JS 桥：新建 GyroHost，供 gyro.js 每帧拉取姿态四元数
        w.addJavascriptInterface(GyroHost(), "GyroBridge")

        val campaign = intent.getStringExtra("campaign") ?: "gaixia"
        val extraYear = intent.getIntExtra("year", Int.MIN_VALUE)
        val year = if (extraYear != Int.MIN_VALUE) extraYear else ContextAnchor.getYear()
        val url = buildString {
            append("file:///android_asset/map/battle.html?c=").append(campaign)
            if (year != null) append("&y=").append(year)
        }

        // 名册解析 → 逐回合推演桥接；任一缺位落空 deck，交面板兜底画面。
        val def = runCatching { loadCampaign(campaign) }.getOrNull()
        val deck = def?.let { d ->
            runCatching { BattleReplayBridge.replay(d, campaignRaw) }.getOrNull()
        } ?: ReplayDeck(
            cards = emptyList(),
            keyframes = emptyList(),
            outcomeLabel = null,
            warnings = emptyList(),
            events = emptyList(),
        )

        // 原生概览面板：战役元数据 + 内核战果汇总装配的战报文案；
        // 沙盘 WebView 仍占满底层，面板浮于底部；解析 / 内核任一缺位都出兜底文案，不空白、不崩。
        val root = FrameLayout(this)
        root.addView(w, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val header = TextView(this).apply {
            setBackgroundColor(0xCC1B1410.toInt())
            setTextColor(0xFFE8D9B8.toInt())
            textSize = 12.5f
            setPadding(24, 18, 24, 12)
            maxLines = 6
            text = composeHeader(def, deck.events)
        }
        val replay = BattleReplayPanel.build(this, deck)
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(replay)
        }
        root.addView(bottom, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = android.view.Gravity.BOTTOM })
        setContentView(root)
        web = w

        w.loadUrl(url)
    }

    override fun onResume() {
        super.onResume()
        // 切回前台重申领传感器；方向基准按当前屏幕方向重映射（N5 持牌口径）
        GyroBridge.setDisplayRotation(windowManager.defaultDisplay.rotation)
        GyroBridge.acquire(HOST_BATTLE, this)
    }

    override fun onPause() {
        // 切后台交还持牌；引用计数下不打断仍在用桥的其他宿主（N5）
        GyroBridge.release(HOST_BATTLE)
        super.onPause()
    }

    override fun onDestroy() {
        GyroBridge.release(HOST_BATTLE)
        web?.apply {
            loadUrl("about:blank")
            stopLoading()
            destroy()
        }
        web = null
        super.onDestroy()
    }

    /** 概览头文案：战役元数据 + 对阵双方名 + 内核战果装配的战报；任一缺位落兜底串，不外抛异常。 */
    private fun composeHeader(
        def: CampaignDefinition?,
        events: List<BattleOutcomeSummaryContract.TurnEvent>,
    ): String {
        val meta = def?.let { d ->
            listOf(d.title, d.era).filter { it.isNotBlank() }.joinToString(" · ")
        } ?: "战役记录暂缺，沙盘推演为准"
        val sides = def?.sides.orEmpty().joinToString(" / ") { it.name.ifBlank { it.id } }
        val report = if (events.isEmpty()) {
            null
        } else {
            runCatching { buildOutcomeReport(events) }.getOrNull()
        }
        return buildString {
            append(meta.ifBlank { "未名之战" })
            if (sides.isNotBlank()) append("\n对阵　").append(sides)
            append("\n").append(report ?: "战果数据暂缺，沙盘推演为准")
        }
    }

    /** 从 assets/map/campaigns.js 取选定战役对象交 crossing 解析器；缺件 / 解析失败返 null。 */
    private fun loadCampaign(id: String): CampaignDefinition? = runCatching {
        val raw = assets.open("map/campaigns.js").bufferedReader().use { it.readText() }
        val json = raw.substringAfter("window.CAMPAIGNS =", "").trim().removeSuffix(";").trim()
        if (json.isEmpty()) return null
        val wrapper = JsonParser.parseString(json).asJsonObject
        val member = wrapper.getAsJsonObject(id) ?: return null
        campaignRaw = member.toString()
        CampaignJsonParser.parse(member.toString())
    }.getOrNull()

    /**
     * core.campaign 战果汇总：逐回合事件表（真实 before / after 兵力·补给差分）交
     * [BattleOutcomeSummaryAdvisor.summarize] 裁决，再由 [BattleReportComposerAdvisor.composeOutcome]
     * 装配战报文稿；硬拒绝 / 数据不足态返 null 交面板兜底，不冒充「战果吻合」。
     */
    private fun buildOutcomeReport(
        events: List<BattleOutcomeSummaryContract.TurnEvent>,
    ): String? {
        val result = BattleOutcomeSummaryAdvisor.summarize(events, null)
        return when (val composed = BattleReportComposerAdvisor.composeOutcome(result)) {
            is BattleReportComposerContract.ComposerResult.Composed -> composed.text
            is BattleReportComposerContract.ComposerResult.PartialComposed -> composed.text
            is BattleReportComposerContract.ComposerResult.Rejected -> null
            is BattleReportComposerContract.ComposerResult.InsufficientData -> null
        }
    }

    /** JS ↔ 原生桥：纯数据取出，不持有 WebView；销毁后残留调用不会再 evaluateJavascript。 */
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
        /** N5 持牌标识：与书架 / 地图宿主区分，release 只摘自己的牌，不连带他人。 */
        private const val HOST_BATTLE = "battle"
    }
}
