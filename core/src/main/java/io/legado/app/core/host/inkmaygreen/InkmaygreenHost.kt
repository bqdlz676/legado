package io.legado.app.core.host.inkmaygreen

import io.legado.app.core.host.inkmaygreen.InkmaygreenEvent
import io.legado.app.core.host.inkmaygreen.InkmaygreenMark
import io.legado.app.core.host.inkmaygreen.InkmaygreenStage
import io.legado.app.core.host.inkmaygreen.InkmaygreenStats
import io.legado.app.core.host.inkmaygreen.MaygreenSpec
import io.legado.app.core.host.inkmaygreen.MaygreenState
import kotlin.math.min

/**
 * 五月绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，两比例钳制、
 * 青翠度折算与泛白判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① buckthornRatio 钳到 [0, 1]，越界计 clamped。
 * - ② limeRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ verdancy = min(1, 键树汁×0.6 + (1-石灰)×0.4)，钳到 [0, 1]。
 * - ④ limeRatio > 0.5f 时 chalky=true，计 chalky。
 * - ⑤ 同键树汁同石灰幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / chalky）/ Empty（未设键树汁）/ Failed。
 */
class InkmaygreenHost {

    private companion object {
        /** 键树汁比例下限（判据①）。 */
        const val BUCK_MIN = 0f

        /** 键树汁比例上限（判据①）。 */
        const val BUCK_MAX = 1f

        /** 石灰比例下限（判据②）。 */
        const val LIME_MIN = 0f

        /** 石灰比例上限（判据②）。 */
        const val LIME_MAX = 1f

        /** 青翠度归一上限（判据③）。 */
        const val VERD_MAX = 1f

        /** 泛白阈值：石灰比例严格大于该值判泛白（判据④）。 */
        const val CHALK_GATE = 0.5f
    }

    /** 当前墨色快照（不可变，外部只读）。 */
    var state: MaygreenState = MaygreenState(
        spec = MaygreenSpec(buckthornRatio = 0f, limeRatio = 0f),
        verdancy = 0f,
        chalky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmaygreenStage = InkmaygreenStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmaygreenMark = InkmaygreenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmaygreenStats = InkmaygreenStats.Empty
        private set

    /** 当前键树汁比例（已钳制）。 */
    private var buckthornRatio: Float = 0f

    /** 当前石灰比例（已钳制）。 */
    private var limeRatio: Float = 0f

    /** 是否已设键树汁（判据⑥ Empty 口径）。 */
    private var buckKnown: Boolean = false

    /** 当前泛白标记（快照回读）。 */
    private var chalky: Boolean = false

    /** 当前青翠度（快照回读）。 */
    private var verdancy: Float = 0f

    /** 上一条原始键树汁；用于判据⑤幂等比对。 */
    private var rawBuck: Float? = null

    /** 上一条原始石灰；用于判据⑤幂等比对。 */
    private var rawLime: Float? = null

    /** 降级置位：发生过 clamped / chalky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmaygreenEvent): MaygreenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmaygreenEvent.SetBuckthorn -> onSetBuckthorn(event.ratio)
            is InkmaygreenEvent.SetLime -> onSetLime(event.ratio)
            InkmaygreenEvent.Reset -> onReset()
        }
    }

    private fun onSetBuckthorn(ratio: Float): MaygreenState {
        if (stage == InkmaygreenStage.Failed) {
            return reject()
        }
        if (ratio.isNaN() || ratio.isInfinite()) {
            fail("键树汁比例非有限值：$ratio")
            return state
        }
        buckKnown = true

        // 判据⑤：连续同键树汁同石灰幂等，早退不改状态，避免重复累加泛白 / 钳制计数。
        val idempotent = rawBuck != null && rawBuck == ratio && rawLime != null && rawLime == limeRatio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmaygreenMark.IDEMPOTENT
            return publish()
        }

        val clamped = ratio < BUCK_MIN || ratio > BUCK_MAX
        buckthornRatio = ratio.coerceIn(BUCK_MIN, BUCK_MAX)
        rawBuck = ratio
        rawLime = limeRatio

        recomputeVerdancy()
        chalky = limeRatio > CHALK_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmaygreenMark.CLAMPED
            }
            chalky -> {
                degraded = true
                stats = stats.copy(chalkyCount = stats.chalkyCount + 1)
                lastMark = InkmaygreenMark.CHALKY
            }
            else -> lastMark = InkmaygreenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLime(ratio: Float): MaygreenState {
        if (stage == InkmaygreenStage.Failed) {
            return reject()
        }
        // 判据⑥：未设键树汁时石灰上报被拒，快照保持 Empty。
        if (!buckKnown) {
            return reject()
        }
        if (ratio.isNaN() || ratio.isInfinite()) {
            fail("石灰比例非有限值：$ratio")
            return state
        }

        // 判据⑤：连续同石灰同键树汁幂等，早退不改状态。
        val idempotent = rawBuck != null && rawLime != null && rawLime == ratio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmaygreenMark.IDEMPOTENT
            return publish()
        }

        val clamped = ratio < LIME_MIN || ratio > LIME_MAX
        limeRatio = ratio.coerceIn(LIME_MIN, LIME_MAX)
        rawLime = ratio

        recomputeVerdancy()
        chalky = limeRatio > CHALK_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmaygreenMark.CLAMPED
            }
            chalky -> {
                degraded = true
                stats = stats.copy(chalkyCount = stats.chalkyCount + 1)
                lastMark = InkmaygreenMark.CHALKY
            }
            else -> lastMark = InkmaygreenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MaygreenState {
        buckthornRatio = 0f
        limeRatio = 0f
        buckKnown = false
        chalky = false
        verdancy = 0f
        rawBuck = null
        rawLime = null
        degraded = false
        stage = InkmaygreenStage.Empty
        reason = null
        lastMark = InkmaygreenMark.PLAIN
        return publish()
    }

    /** 判据③：青翠度 = min(1, 键树汁×0.6 + (1-石灰)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeVerdancy() {
        val rawVerdancy = buckthornRatio * 0.6f + (1f - limeRatio) * 0.4f
        verdancy = min(VERD_MAX, rawVerdancy.coerceIn(0f, VERD_MAX))
    }

    private fun refreshStage() {
        if (stage == InkmaygreenStage.Failed) {
            return
        }
        stage = when {
            !buckKnown -> InkmaygreenStage.Empty
            degraded -> InkmaygreenStage.Degraded
            else -> InkmaygreenStage.Ready
        }
    }

    private fun reject(): MaygreenState {
        lastMark = InkmaygreenMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkmaygreenStage.Failed
        lastMark = InkmaygreenMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): MaygreenState {
        state = MaygreenState(
            spec = MaygreenSpec(buckthornRatio = buckthornRatio, limeRatio = limeRatio),
            verdancy = verdancy,
            chalky = chalky,
        )
        return state
    }
}
