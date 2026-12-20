package io.legado.app.ui.map.crossing.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.legado.app.ui.map.crossing.engine.CampaignBrief
import io.legado.app.ui.map.crossing.engine.CampaignController
import io.legado.app.ui.map.crossing.engine.FeedbackCues
import io.legado.app.ui.map.crossing.engine.GuidanceMachine
import io.legado.app.ui.map.crossing.model.BranchSnapshot
import io.legado.app.ui.map.crossing.model.CompareSession
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.SnapshotLine
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 战役壳会话状态容器（P1 架构收口）。
 *
 * 为什么聚合：主壳原先在组合体顶部连续声明十五六个根状态，任一子态写入都会整壳重组；
 * 收口到本容器后，主壳只持有一份状态句柄，子壳经只读参数 + 回调上浮，状态读写集中在一处。
 * 容器不回写控制器：快照 / 意图 / 反馈提示全部是壳层展示态，引擎变更仍走控制器方法。
 *
 * 复位口径：换仗（[onPickCampaign]）与重置（[onReset]）走同一 [resetForCampaign]，
 * 同局会话态一并清零；手动存档 [archived] 按既有口径跨换仗保留。
 */
@Composable
internal fun rememberCrossingShellState(host: CampaignController): CrossingShellState =
    // 容器不按 host 键：换仗 / 重置由 resetForCampaign(next) 显式复位；若按 host 重建容器，
    // archived 存档等跨换仗保留态会在复位前先被清空。
    remember { CrossingShellState(host) }

internal class CrossingShellState(host: CampaignController) {

    /** 当前快照（控制器推进后由推进点覆写）。 */
    var snapshot by mutableStateOf(host.snapshot())

    /** 自动推演开关；终局由推进点复位。 */
    var autoPlay by mutableStateOf(false)

    /** 本回合玩家覆盖意图（corpsId → Intent）；推进 / 换仗 / 重置清空。 */
    var overrides by mutableStateOf<Map<String, Intent>>(emptyMap())

    /** 历史快照链（增量追加，不整表拷贝）；对比装配 / 结算弹层 / 反馈提示只读消费。 */
    var history by mutableStateOf(SnapshotLine(host.snapshot()))

    /** 本回合两帧 diff 产出的反馈提示；只读留档，不参与结算与播放判定。 */
    var feedbackCues by mutableStateOf<List<FeedbackCues.FeedbackCue>>(emptyList())

    /** 手动分支存档列表；跨换仗保留，不随新局清空。 */
    var archived by mutableStateOf<List<BranchSnapshot>>(emptyList())

    /** 双栏对比会话；null = 未打开对比面板。 */
    var compareSession by mutableStateOf<CompareSession?>(null)

    /** 点选棋子详情卡选中军 id；与长按意图面板选中态互不覆盖。 */
    var detailFor by mutableStateOf<String?>(null)

    /** 新局引导状态机；换仗 / 重置从头再来。 */
    var guidance by mutableStateOf(GuidanceMachine())

    /** 战后结算弹层本次终局收回态；终局内不再自动复弹。 */
    var settlementDismissed by mutableStateOf(false)

    /** 开场简报只读投影；换仗 / 重置按新战役定义重取。 */
    var brief by mutableStateOf(CampaignBrief.brief(host.definition))

    /** 开场简报弹层显隐；存续期间门控自动推演。 */
    var briefOpen by mutableStateOf(true)

    /** 选仗目录清单条目；首次打开面板时枚举装配。 */
    var campaignEntries by mutableStateOf(emptyList<CampaignEntryView>())

    /** 选仗目录覆盖层显隐。 */
    var pickerOpen by mutableStateOf(false)

    /** 军令面板覆盖层显隐。 */
    var commandOpen by mutableStateOf(false)

    // ── BGM / 触感边沿记忆（沿既有壳层口径，不另造播放状态） ──

    var lastClashCount by mutableStateOf(0)
    var lastFinished by mutableStateOf(false)
    var bgStopped by mutableStateOf(false)
    var wasUserMusic by mutableStateOf(false)
    var restoreToken by mutableStateOf(0)

    /**
     * 换仗 / 重置复位：清掉同局会话态，以新控制器首份快照另起历史链；
     * [archived] 存档列表按既有口径保留。引导状态机重置到起点。
     */
    fun resetForCampaign(next: CampaignController) {
        snapshot = next.snapshot()
        overrides = emptyMap()
        autoPlay = false
        history = SnapshotLine(next.snapshot())
        feedbackCues = emptyList()
        lastClashCount = 0
        lastFinished = false
        compareSession = null
        detailFor = null
        settlementDismissed = false
        brief = CampaignBrief.brief(next.definition)
        briefOpen = true
        commandOpen = false
        guidance = guidance.reset()
    }
}
