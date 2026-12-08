package io.legado.app.core.host.readingarcade

import io.legado.app.core.host.readingarcade.ArcadeSpec
import io.legado.app.core.host.readingarcade.ArcadeState
import io.legado.app.core.host.readingarcade.ReadingarcadeEvent
import io.legado.app.core.host.readingarcade.ReadingarcadeMark
import io.legado.app.core.host.readingarcade.ReadingarcadeStage
import io.legado.app.core.host.readingarcade.ReadingarcadeStats
import kotlin.math.max
import kotlin.math.min

/**
 * 阅读拱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，明暗比折算与
 * 压抑判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① archHeightDp 钳到 [400,1600]，越界计 clamped。
 * - ② spanWidthDp 钳到 [300,1600]，越界计 clamped。
 * - ③ lightRatio = min(1, 拱高/max(跨宽,1) × 0.5)，钳到 [0,1]。
 * - ④ lightRatio < 0.4 时 oppressive = true，计 oppressive。
 * - ⑤ 同一 (archHeightDp, spanWidthDp) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / oppressive）/ Empty（未设拱高）/ Failed。
 */
class ReadingarcadeHost {

    private companion object {
        /** 拱高下限（dp，判据①）。 */
        const val ARCH_MIN = 400f

        /** 拱高上限（dp，判据①）。 */
        const val ARCH_MAX = 1600f

        /** 跨宽下限（dp，判据②）。 */
        const val SPAN_MIN = 300f

        /** 跨宽上限（dp，判据②）。 */
        const val SPAN_MAX = 1600f

        /** 明暗比折算系数（判据③）。 */
        const val RATIO_FACTOR = 0.5f

        /** 明暗比下限（判据③）。 */
        const val RATIO_MIN = 0f

        /** 明暗比上限（判据③）。 */
        const val RATIO_MAX = 1f

        /** 压抑触发明暗比阈值（判据④）。 */
        const val OPPRESSIVE_THRESHOLD = 0.4f
    }

    /** 当前阅读拱廊快照（不可变，外部只读）。 */
    var state: ArcadeState = ArcadeState(
        spec = ArcadeSpec(archHeightDp = 0f, spanWidthDp = 0f),
        lightRatio = 0f,
        oppressive = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingarcadeStage = ReadingarcadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingarcadeMark = ReadingarcadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingarcadeStats = ReadingarcadeStats.Empty
        private set

    /** 拱高是否已设置；未设置落 Empty（判据⑥）。 */
    private var archSet: Boolean = false

    /** 当前归一后的拱高（dp）。 */
    private var archHeightDp: Float = 0f

    /** 当前归一后的跨宽（dp）。 */
    private var spanWidthDp: Float = 0f

    /** 当前明暗比。 */
    private var lightRatio: Float = 0f

    /** 当前是否压抑。 */
    private var oppressive: Boolean = false

    /** 上一帧压抑态：合取派生标记只在 false→true 跃迁时计一次，用于边沿触发。 */
    private var wasOppressive: Boolean = false

    /** 降级置位：发生过 clamped / oppressive 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingarcadeEvent): ArcadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingarcadeEvent.SetArch -> onSetArch(event.dp)
            is ReadingarcadeEvent.SetSpan -> onSetSpan(event.dp)
            ReadingarcadeEvent.Reset -> onReset()
        }
    }

    private fun onSetArch(dp: Float): ArcadeState {
        if (stage == ReadingarcadeStage.Failed) {
            return reject()
        }
        if (dp.isNaN() || dp.isInfinite()) {
            fail("拱高含非有限浮点：$dp")
            return state
        }

        val clamped = dp < ARCH_MIN || dp > ARCH_MAX
        val arch = dp.coerceIn(ARCH_MIN, ARCH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (archSet && arch == archHeightDp && spanWidthDp == this.spanWidthDp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingarcadeMark.IDEMPOTENT
            return publish()
        }

        archHeightDp = arch
        archSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        commitOppressiveTransition()
        lastMark = when {
            clamped -> ReadingarcadeMark.CLAMPED
            oppressive -> ReadingarcadeMark.OPPRESSIVE
            else -> ReadingarcadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(dp: Float): ArcadeState {
        if (stage == ReadingarcadeStage.Failed) {
            return reject()
        }
        if (dp.isNaN() || dp.isInfinite()) {
            fail("跨宽含非有限浮点：$dp")
            return state
        }

        val clamped = dp < SPAN_MIN || dp > SPAN_MAX
        val span = dp.coerceIn(SPAN_MIN, SPAN_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (archSet && span == spanWidthDp && archHeightDp == this.archHeightDp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingarcadeMark.IDEMPOTENT
            return publish()
        }

        spanWidthDp = span
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        commitOppressiveTransition()
        lastMark = when {
            clamped -> ReadingarcadeMark.CLAMPED
            oppressive -> ReadingarcadeMark.OPPRESSIVE
            else -> ReadingarcadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /**
     * 压抑由拱高与跨宽合取派生，不归任一 setter：只在 false→true 跃迁时计一次，
     * 两入口共用本段，避免同一压抑态被第二个字段事件重复累计。
     */
    private fun commitOppressiveTransition() {
        val became = oppressive && !wasOppressive
        if (became) {
            degraded = true
            stats = stats.copy(oppressiveCount = stats.oppressiveCount + 1)
        }
        wasOppressive = oppressive
    }

    /** 明暗比 = 拱高/max(跨宽,1) × 0.5（钳到 [0,1]）；压抑 = 明暗比 < 0.4（判据③④）。 */
    private fun recompute() {
        val denom = max(spanWidthDp, 1f)
        val raw = archHeightDp / denom * RATIO_FACTOR
        lightRatio = min(RATIO_MAX, raw.coerceIn(RATIO_MIN, RATIO_MAX))
        oppressive = lightRatio < OPPRESSIVE_THRESHOLD
    }

    private fun onReset(): ArcadeState {
        archSet = false
        archHeightDp = 0f
        spanWidthDp = 0f
        lightRatio = 0f
        oppressive = false
        wasOppressive = false
        degraded = false
        stage = ReadingarcadeStage.Empty
        reason = null
        lastMark = ReadingarcadeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingarcadeStage.Failed) {
            return
        }
        stage = when {
            !archSet -> ReadingarcadeStage.Empty
            degraded -> ReadingarcadeStage.Degraded
            else -> ReadingarcadeStage.Ready
        }
    }

    private fun reject(): ArcadeState {
        lastMark = ReadingarcadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingarcadeStage.Failed
        lastMark = ReadingarcadeMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): ArcadeState {
        state = ArcadeState(
            spec = ArcadeSpec(archHeightDp = archHeightDp, spanWidthDp = spanWidthDp),
            lightRatio = lightRatio,
            oppressive = oppressive,
        )
        return state
    }
}
