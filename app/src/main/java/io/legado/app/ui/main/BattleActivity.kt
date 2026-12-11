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
 */
class BattleActivity : AppCompatActivity() {

    private var web: WebView? = null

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

        // 原生概览面板：战役元数据 + core.campaign 战果汇总装配的战报文案；
        // 沙盘 WebView 仍占满底层，面板浮于底部；解析 / 内核任一缺位都出兜底文案，不空白、不崩。
        val root = FrameLayout(this)
        root.addView(w, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val panel = TextView(this).apply {
            setBackgroundColor(0xCC1B1410.toInt())
            setTextColor(0xFFE8D9B8.toInt())
            textSize = 12.5f
            setPadding(24, 18, 24, 18)
            maxLines = 6
        }
        root.addView(panel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = android.view.Gravity.BOTTOM })
        setContentView(root)
        web = w

        panel.text = composeOverview(campaign)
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

    /** 概览面板文案：战役元数据 + 内核战果装配的战报；任一缺位落兜底串，不外抛异常。 */
    private fun composeOverview(campaignId: String): String {
        val def = runCatching { loadCampaign(campaignId) }.getOrNull()
            ?: return "战役记录暂缺，沙盘推演为准"
        val meta = listOf(def.title, def.era).filter { it.isNotBlank() }.joinToString(" · ")
        val sides = def.sides.joinToString(" / ") { it.name.ifBlank { it.id } }
        val report = runCatching { buildOutcomeReport(def) }.getOrNull()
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
        CampaignJsonParser.parse(member.toString())
    }.getOrNull()

    /**
     * core.campaign 战果汇总：按阵营把在册兵力 / 补给收成单回合快照，交
     * [BattleOutcomeSummaryAdvisor.summarize] 裁决，再由 [BattleReportComposerAdvisor.composeOutcome]
     * 装配战报文稿；硬拒绝 / 数据不足态返 null 交面板兜底，不冒充「战果吻合」。
     */
    private fun buildOutcomeReport(def: CampaignDefinition): String? {
        val bySide = def.armies.groupBy { it.sideId }
        if (bySide.isEmpty()) return null
        val events = bySide.map { (sideId, armies) ->
            val strength = armies.sumOf { it.strength }
            val supply = armies.sumOf { it.supply.toDouble() }
            val sideName = def.sides.firstOrNull { it.id == sideId }?.name ?: sideId
            BattleOutcomeSummaryContract.TurnEvent(
                turn = 0,
                sides = listOf(
                    BattleOutcomeSummaryContract.SideTurnSnapshot(
                        sideId = sideId,
                        sideName = sideName,
                        strengthBefore = strength,
                        strengthAfter = strength,
                        supplyBefore = supply,
                        supplyAfter = supply,
                        unit = "队",
                    )
                ),
                cityChanges = emptyList(),
                objectiveAchieved = null,
            )
        }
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
