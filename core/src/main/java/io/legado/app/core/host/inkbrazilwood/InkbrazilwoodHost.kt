package io.legado.app.core.host.inkbrazilwood

import kotlin.math.min

import io.legado.app.core.host.inkbrazilwood.BrazilwoodEvent
import io.legado.app.core.host.inkbrazilwood.BrazilwoodMark
import io.legado.app.core.host.inkbrazilwood.BrazilwoodSpec
import io.legado.app.core.host.inkbrazilwood.BrazilwoodStage
import io.legado.app.core.host.inkbrazilwood.BrazilwoodState
import io.legado.app.core.host.inkbrazilwood.BrazilwoodStats
import io.legado.app.core.host.inkbrazilwood.BROWN_ROUND
import io.legado.app.core.host.inkbrazilwood.EXTRACT_MAX
import io.legado.app.core.host.inkbrazilwood.EXTRACT_MIN
import io.legado.app.core.host.inkbrazilwood.MORDANT_MAX
import io.legado.app.core.host.inkbrazilwood.MORDANT_MIN
import io.legado.app.core.host.inkbrazilwood.EXTRACT_WEIGHT
import io.legado.app.core.host.inkbrazilwood.MORDANT_WEIGHT

/**
 * 巴西木红迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 浸出浓度钳到 [EXTRACT_MIN, EXTRACT_MAX]，越界计 clamped（判据①）；
 * - 媒染次数钳到 [MORDANT_MIN, MORDANT_MAX]，越界计 clamped（判据②）；
 * - 艳丽度按公式推导并钳到 [0,1]（判据③）；
 * - 媒染次数大于 [BROWN_ROUND] 判发褐并计 browned（判据④）；
 * - 同浓度+媒染次数重复设定计 idempotent（判据⑤）；
 * - 四态迁移；有历史 clamped 或当前发褐即 Degraded（判据⑥）。
 *
 * 边界兜底：浸出浓度为 NaN 落 Failed 并拒收；Failed 后除 Reset 外常规事件一律拒收；
 * 本迁移器不读文件系统、网络与系统时钟。
 */
class BrazilwoodHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: BrazilwoodState = BrazilwoodState.Empty
        private set

    /** 当前阶段（四态之一）。 */
    var stage: BrazilwoodStage = BrazilwoodStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BrazilwoodMark = BrazilwoodMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrazilwoodStats = BrazilwoodStats.Empty
        private set

    private var extract: Float? = null
    private var rounds: Int? = null
    private var failed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BrazilwoodEvent): BrazilwoodState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = BrazilwoodMark.PLAIN
        if (failed && event !is BrazilwoodEvent.Reset) {
            reject()
            return snapshot()
        }
        return when (event) {
            is BrazilwoodEvent.SetExtract -> onSetExtract(event.ratio)
            is BrazilwoodEvent.SetMordant -> onSetMordant(event.rounds)
            BrazilwoodEvent.Reset -> onReset()
        }
    }

    private fun onSetExtract(raw: Float): BrazilwoodState {
        if (raw.isNaN()) {
            failed = true
            lastMark = BrazilwoodMark.FAILED
            stage = BrazilwoodStage.Failed
            return snapshot()
        }
        val clamped = raw.coerceIn(EXTRACT_MIN, EXTRACT_MAX)
        val clampedHit = raw != clamped
        val previous = extract
        if (previous != null && previous == clamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BrazilwoodMark.IDEMPOTENT
        }
        if (clampedHit) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = BrazilwoodMark.CLAMPED
        }
        extract = clamped
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onSetMordant(raw: Int): BrazilwoodState {
        val clamped = raw.coerceIn(MORDANT_MIN, MORDANT_MAX)
        val clampedHit = raw != clamped
        val previous = rounds
        if (previous != null && previous == clamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BrazilwoodMark.IDEMPOTENT
        }
        if (clampedHit) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = BrazilwoodMark.CLAMPED
        }
        val browned = clamped > BROWN_ROUND
        if (browned) {
            stats = stats.copy(brownedCount = stats.brownedCount + 1)
            lastMark = BrazilwoodMark.BROWNED
        }
        rounds = clamped
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): BrazilwoodState {
        extract = null
        rounds = null
        failed = false
        stage = BrazilwoodStage.Empty
        return snapshot()
    }

    /** 艳丽度唯一推导处：浓度贡献 0.7 权重、媒染次数贡献 0.3 权重。 */
    private fun deriveScarlet(extract: Float, rounds: Int): Float {
        val raw = extract * EXTRACT_WEIGHT + rounds / MORDANT_MAX.toFloat() * MORDANT_WEIGHT
        return min(1f, raw).coerceIn(0f, 1f)
    }

    private fun deriveStage(): BrazilwoodStage {
        if (failed) {
            return BrazilwoodStage.Failed
        }
        if (extract == null && rounds == null) {
            return BrazilwoodStage.Empty
        }
        val browned = (rounds ?: MORDANT_MIN) > BROWN_ROUND
        if (stats.clampedCount > 0 || browned) {
            return BrazilwoodStage.Degraded
        }
        return BrazilwoodStage.Ready
    }

    private fun reject() {
        lastMark = BrazilwoodMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun snapshot(): BrazilwoodState {
        val curExtract = extract ?: EXTRACT_MIN
        val curRounds = rounds ?: MORDANT_MIN
        val browned = curRounds > BROWN_ROUND
        state = BrazilwoodState(
            spec = BrazilwoodSpec(extractRatio = curExtract, mordantRounds = curRounds),
            scarlet = deriveScarlet(curExtract, curRounds),
            browned = browned,
            stage = stage,
        )
        return state
    }
}
