package io.legado.app.ui.config.preview

import io.legado.app.core.host.sourcesort.RankedSource
import io.legado.app.core.host.sourcesort.SortEvent
import io.legado.app.core.host.sourcesort.SortHostState
import io.legado.app.core.host.sourcesort.SortMark
import io.legado.app.core.host.sourcesort.SortWeights
import io.legado.app.core.host.sourcesort.SortableSource
import io.legado.app.core.host.sourcesort.SortResult
import io.legado.app.core.host.sourcesort.SourcesortHost
import io.legado.app.core.host.sourcesort.SourcesortStats

/**
 * 书源分组排序桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板的载入样例 / 权重调整 / 方向切换 / 复位动作翻译成 core `sourcesort` 事件；
 *    三因子打分、加权总分、等值兜底（可用性 → 耗时 → 标识码点）与稳定复现口径全部收口在
 *    [SourcesortHost]，本桥不复制排序规则。
 *  - 方向（升 / 降序）是展示层口径：core 固定总分降序，升序仅在视图层反转名次，不改 core 排序结果。
 *  - 对照口径：app 既有书源管理链路按手动 / 更新时间等既有口径排序；本面板只展示 core 加权排序
 *    结果与处置标记，不改写既有书源排序链路。
 */
class SourcesortPreviewBridge(
    private val host: SourcesortHost = SourcesortHost(),
) {

    /** 最近一次事件回执（core 不回读内部状态，桥侧保留最近一帧只读快照）。 */
    private var latest: SortResult? = null

    /** 展示层当前方向：false = 降序（core 原始口径），true = 升序（视图反转）。 */
    private var ascending: Boolean = false

    /** 桥侧记录的当前权重；core 未载入前用默认口径占位。 */
    private var weights: SortWeights = SortWeights.Default

    /** 载入面板样例书源（app 侧演示数据，不回写既有书源库）。 */
    fun loadSample() {
        send(SortEvent.DataReady(SampleSources))
    }

    /** 提交一批书源（桥侧入口；越界 / 缺失 / 非法条目口径由 core 收口）。 */
    fun submit(sources: List<SortableSource>) {
        send(SortEvent.DataReady(sources))
    }

    /** 调整三因子权重；负权重由 core 按其口径收口，本桥不二次钳制。 */
    fun applyWeights(availability: Int, latency: Int, enabled: Int) {
        val next = SortWeights(availability, latency, enabled)
        send(SortEvent.SetWeights(next))
        weights = next
    }

    /** 切换展示方向；不发 core 事件，仅改视图层反转标志。 */
    fun setDirection(ascending: Boolean) {
        this.ascending = ascending
    }

    /** 数据缺失：进入 Failed 终端态；后续事件由 core 驳回。 */
    fun dataMissing(reason: String) {
        send(SortEvent.DataMissing(reason))
    }

    /** 复位：权重回默认、列表清空、方向回降序（累计统计不清零）。 */
    fun reset() {
        send(SortEvent.Reset)
        weights = SortWeights.Default
        ascending = false
    }

    /** 当前排序快照只读视图。 */
    fun snapshot(): SourcesortPreviewView {
        val result = latest
        val ordered = orderedOf(result?.state)
        return SourcesortPreviewView(
            ordered = sourcesortOrderedFor(ordered, ascending),
            state = result?.state ?: SortHostState.Empty(emptyList(), 0, 0, 0),
            mark = result?.mark ?: SortMark.OK,
            reason = result?.reason,
            weights = weights,
            ascending = ascending,
            stats = host.stats(),
        )
    }

    private fun send(event: SortEvent): SortResult {
        val result = host.accept(event)
        latest = result
        return result
    }

    private fun orderedOf(state: SortHostState?): List<RankedSource> = when (state) {
        is SortHostState.Ready -> state.ordered
        is SortHostState.Degraded -> state.ordered
        is SortHostState.Empty -> state.ordered
        is SortHostState.Failed -> emptyList()
        null -> emptyList()
    }

    companion object {

        /** 面板样例书源：覆盖高可用低耗时 / 低可用 / 停用 / 空白标识非法条目。 */
        val SampleSources: List<SortableSource> = listOf(
            SortableSource("源甲", 90, 300, true),
            SortableSource("源乙", 70, 120, false),
            SortableSource("源丙", 85, 500, true),
            SortableSource("源丁", 60, 200, true),
            SortableSource("", 60, 200, true),
        )
    }
}

/**
 * 一帧书源排序对照视图（app 上屏模型，纯数据）。
 *
 * @property ordered 视图层名次序列（已按 [ascending] 决定是否反转）。
 * @property state core 显式四态：Ready / Degraded / Empty / Failed。
 * @property mark 最近一次事件处置标记。
 * @property reason Failed 携带原因；正常通过为 null。
 * @property weights 当前三因子权重。
 * @property ascending 展示方向：true 升序（视图反转），false 降序（core 原始口径）。
 * @property stats 累计只读统计。
 */
data class SourcesortPreviewView(
    val ordered: List<RankedSource>,
    val state: SortHostState,
    val mark: SortMark,
    val reason: String?,
    val weights: SortWeights,
    val ascending: Boolean,
    val stats: SourcesortStats,
)

/**
 * 方向映射纯函数：升序反转名次序列，降序保持 core 原始名次。
 * 纯 JVM，无 Android 依赖，供面板装配与单测复用同一口径。
 */
fun sourcesortOrderedFor(ordered: List<RankedSource>, ascending: Boolean): List<RankedSource> =
    if (ascending) ordered.asReversed() else ordered

/**
 * 排序结果摘要纯函数：逐条拼「名次. 标识（总分）」；空序列返回空串落空态文案。
 * 纯 JVM，供面板摘要行与单测复用同一口径。
 */
fun sourcesortSummary(ordered: List<RankedSource>): String {
    if (ordered.isEmpty()) return ""
    return ordered.joinToString(" · ") { "${it.rank}. ${it.id}（${it.breakdown.total}）" }
}

/**
 * 降级计数纯函数：从四态里取缺失 / 越界钳制 / 非法三项计数；Failed 态三项归零。
 * 纯 JVM，供面板降级说明与单测复用同一口径。
 */
fun sourcesortDegradeCounts(state: SortHostState): Triple<Int, Int, Int> = when (state) {
    is SortHostState.Ready -> Triple(state.missing, state.clamped, state.invalid)
    is SortHostState.Degraded -> Triple(state.missing, state.clamped, state.invalid)
    is SortHostState.Empty -> Triple(state.missing, state.clamped, state.invalid)
    is SortHostState.Failed -> Triple(0, 0, 0)
}
