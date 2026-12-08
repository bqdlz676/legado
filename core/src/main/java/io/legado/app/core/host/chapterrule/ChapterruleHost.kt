package io.legado.app.core.host.chapterrule

import io.legado.app.core.host.chapterrule.ChapterRuleState
import io.legado.app.core.host.chapterrule.ChapterRuleStyle
import io.legado.app.core.host.chapterrule.ChapterruleEvent
import io.legado.app.core.host.chapterrule.ChapterruleStats
import io.legado.app.core.host.chapterrule.RuleRole
import io.legado.app.core.host.chapterrule.RuleStage

/**
 * 章节分隔线状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，样式归一与层级回落规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① level 钳到 [1, 4]，越界计 clamped。
 * - ② weight 钳到 [0.5, 3.0]，越界计 clamped。
 * - ③ level ≥3 时 dashed 强制 true，计 forced。
 * - ④ 无匹配 level 的样式回落 level=1 的样式计 fallback；连 level=1 也无则 activeStyle 为 null。
 * - ⑤ 同 level 重复保留先到者，计 deduped。
 * - ⑥ 四态 Ready / Degraded（clamped / forced / deduped / fallback）/ Empty（无样式）/ Failed。
 */
class ChapterruleHost {

    private companion object {
        /** 层级下限（判据①）。 */
        const val LEVEL_MIN = 1

        /** 层级上限（判据①）。 */
        const val LEVEL_MAX = 4

        /** 线宽下限（判据②）。 */
        const val WEIGHT_MIN = 0.5f

        /** 线宽上限（判据②）。 */
        const val WEIGHT_MAX = 3.0f

        /** 达到该层级即强制虚线（判据③）。 */
        const val FORCED_LEVEL = 3
    }

    /** 当前分隔线快照（不可变，外部只读）。 */
    var state: ChapterRuleState = ChapterRuleState(styles = emptyList(), activeLevel = LEVEL_MIN)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RuleStage = RuleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RuleRole = RuleRole.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapterruleStats = ChapterruleStats.Empty
        private set

    /** 当前选中层级。 */
    private var activeLevel: Int = LEVEL_MIN

    /** 归一后的样式序列。 */
    private var styles: List<ChapterRuleStyle> = emptyList()

    /** 降级置位：发生过 clamped / forced / deduped / fallback 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 当前层级命中的样式；无匹配时回落 level=1，再无则为 null（判据④）。 */
    val activeStyle: ChapterRuleStyle?
        get() {
            styles.firstOrNull { it.level == activeLevel }?.let { return it }
            return styles.firstOrNull { it.level == LEVEL_MIN }
        }

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改样式序列，钳制与强制虚线口径只此一处。 */
    fun dispatch(event: ChapterruleEvent): ChapterRuleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ChapterruleEvent.DataReady -> onDataReady(event.styles)
            is ChapterruleEvent.SetLevel -> onSetLevel(event.level)
            is ChapterruleEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawStyles: List<ChapterRuleStyle>): ChapterRuleState {
        if (stage == RuleStage.Failed) {
            return reject()
        }
        val kept = mutableListOf<ChapterRuleStyle>()
        val seen = mutableSetOf<Int>()
        var clamped = 0
        var forced = 0
        var deduped = 0
        for (raw in rawStyles) {
            if (raw.weight.isNaN() || raw.weight.isInfinite()) {
                fail("线宽非有限值：${raw.weight}")
                return state
            }
            val levelClamped = raw.level < LEVEL_MIN || raw.level > LEVEL_MAX
            val level = raw.level.coerceIn(LEVEL_MIN, LEVEL_MAX)
            val weightClamped = raw.weight < WEIGHT_MIN || raw.weight > WEIGHT_MAX
            val weight = raw.weight.coerceIn(WEIGHT_MIN, WEIGHT_MAX)
            val forceDash = level >= FORCED_LEVEL
            val dashed = raw.dashed || forceDash
            // 判据⑤：同 level 重复保留先到者；计数只计进入 kept 的样式。
            if (seen.contains(level)) {
                deduped += 1
                continue
            }
            seen.add(level)
            if (forceDash) {
                forced += 1
            }
            if (levelClamped || weightClamped) {
                clamped += 1
            }
            kept.add(ChapterRuleStyle(level = level, weight = weight, dashed = dashed))
        }
        styles = kept
        if (clamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        if (forced > 0) {
            degraded = true
            stats = stats.copy(forcedCount = stats.forcedCount + forced)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (applyFallback()) {
            degraded = true
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        }
        lastMark = when {
            forced > 0 -> RuleRole.FORCED
            clamped > 0 -> RuleRole.CLAMPED
            deduped > 0 -> RuleRole.DEDUPED
            else -> RuleRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLevel(n: Int): ChapterRuleState {
        if (stage == RuleStage.Failed) {
            return reject()
        }
        // 无样式时选层级被拒（判据⑥ Empty 支路）。
        if (styles.isEmpty()) {
            return reject()
        }
        val clamped = n < LEVEL_MIN || n > LEVEL_MAX
        activeLevel = n.coerceIn(LEVEL_MIN, LEVEL_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = RuleRole.CLAMPED
        } else {
            lastMark = RuleRole.PLAIN
        }
        if (applyFallback()) {
            degraded = true
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            lastMark = RuleRole.FALLBACK
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ChapterRuleState {
        styles = emptyList()
        activeLevel = LEVEL_MIN
        degraded = false
        stage = RuleStage.Empty
        reason = null
        lastMark = RuleRole.PLAIN
        return publish()
    }

    /**
     * 判据④：当前层级无精确匹配时回落 level=1。
     * @return 本次解析是否走了回落支路。
     */
    private fun applyFallback(): Boolean {
        val exact = styles.any { it.level == activeLevel }
        if (exact) {
            return false
        }
        return styles.any { it.level == LEVEL_MIN }
    }

    private fun refreshStage() {
        if (stage == RuleStage.Failed) {
            return
        }
        stage = when {
            styles.isEmpty() -> RuleStage.Empty
            degraded -> RuleStage.Degraded
            else -> RuleStage.Ready
        }
    }

    private fun reject(): ChapterRuleState {
        lastMark = RuleRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = RuleStage.Failed
        lastMark = RuleRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ChapterRuleState {
        state = ChapterRuleState(styles = styles, activeLevel = activeLevel)
        return state
    }
}
