package io.legado.app.ui.main

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.viewbinding.ViewBinding
import com.google.gson.JsonParser
import io.legado.app.base.BaseActivity
import io.legado.app.core.campaign.BattleOutcomeSummaryAdvisor
import io.legado.app.core.campaign.BattleOutcomeSummaryContract
import io.legado.app.core.campaign.BattleReportComposerAdvisor
import io.legado.app.core.campaign.BattleReportComposerContract
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.sensor.GyroBridge
import io.legado.app.ui.map.crossing.engine.CampaignJsonParser
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.main.battle.BattleScreen

/**
 * 3D 战役推演沙盘入口（落文 Compose 壳宿主）。
 *
 * 走 [BaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配，不再挂 ViewBinding / 原生控件树。沙盘 WebView（Three.js 地形 / 棋子 /
 * 兵锋箭头）经 AndroidView 互操作挂底层；四块战况——回合时间线、战役相位、史实对照、
 * 地理裁决——由 Compose 磨砂面板浮于底部。
 *
 * 原生侧桥接：[BattleReplayBridge] 逐回合推进内核（行动序 / 交手结算 / 战果汇总 / 终局判定 /
 * 时间轴编轴）；[BattlePhaseBridge] 相位；[BattleOutlookBridge] 史实对照 / 台账 / 拓扑 /
 * 断面；[BattleGeoBridge] 天气道路速度 / 行军路线 / 补给线 / 地形遮蔽。解析 / 内核任一缺位
 * 都出兜底文案与显式空态标注，不空白、不崩。
 *
 * 旧版动作逐项保留：WebView 配置与 JS 桥、Intent 战役 id / 年份接参、名册解析、deck 装配、
 * 概览头战报、传感器持牌与销毁回收，一行未砍。
 */
class BattleActivity : BaseActivity<ViewBinding>() {

    private var web: WebView? = null

    /** 名册成员原始 JSON 串：供相位表解析；解析失败 / 缺成员保持 null，桥接层回落空相位表。 */
    private var campaignRaw: String? = null

    /** 整局回放装配结果；内核缺位落空 deck，面板逐项出显式空态。 */
    private lateinit var deck: ReplayDeck

    /** 概览头文案（元数据 + 对阵 + 战报）。 */
    private lateinit var headerText: String

    /** 沙盘入口 URL（战役 id + 年份）。 */
    private lateinit var campaignUrl: String

    /** JS 桥宿主：工厂内挂到 WebView（GyroBridge），与旧版同名同口径。 */
    private val gyroHost = GyroHost()

    /** 双路分派开关：本件走 Compose 装配路径，跳过 binding.root。 */
    override val isComposeContentView = true

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        prepareBattle()
    }

    /** 名册接参与推演装配（原 onCreate 数据段，不含 setContentView）。 */
    private fun prepareBattle() {
        val campaign = intent.getStringExtra("campaign") ?: "gaixia"
        val extraYear = intent.getIntExtra("year", Int.MIN_VALUE)
        val year = if (extraYear != Int.MIN_VALUE) extraYear else ContextAnchor.getYear()
        campaignUrl = buildString {
            append("file:///android_asset/map/battle.html?c=").append(campaign)
            if (year != null) append("&y=").append(year)
        }

        // 名册解析 → 逐回合推演桥接；任一缺位落空 deck，交面板兜底画面。
        val def = runCatching { loadCampaign(campaign) }.getOrNull()
        deck = def?.let { d ->
            runCatching { BattleReplayBridge.replay(d, campaignRaw) }.getOrNull()
        } ?: emptyDeck()

        headerText = composeHeader(def, deck.events)
    }

    override fun renderCompose() {
        setContent {
            BattleScreen(
                onWebAttached = { w -> web = w },
                jsHost = gyroHost,
                deck = deck,
                headerText = headerText,
                url = campaignUrl,
            )
        }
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

    /** 内核缺位时的空 deck：空卡片 / 关键帧 / 事件，保留兜底告警槽位，不补假战果。 */
    private fun emptyDeck(): ReplayDeck = ReplayDeck(
        cards = emptyList(),
        keyframes = emptyList(),
        outcomeLabel = null,
        warnings = listOf("战役名册解析缺位，回合推演暂缺"),
        events = emptyList(),
    )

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
