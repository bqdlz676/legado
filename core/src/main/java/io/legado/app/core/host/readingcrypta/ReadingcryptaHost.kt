package io.legado.app.core.host.readingcrypta

import io.legado.app.core.host.readingcrypta.ReadingcryptaEvent
import io.legado.app.core.host.readingcrypta.ReadingcryptaMark
import io.legado.app.core.host.readingcrypta.ReadingcryptaStage
import io.legado.app.core.host.readingcrypta.ReadingcryptaStats
import io.legado.app.core.host.readingcrypta.CryptaSpec
import io.legado.app.core.host.readingcrypta.CryptaState
import kotlin.math.min

/**
 * 阅读地窖状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拱跨与柱距钳制、
 * 幽深折算与渗水判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① vaultSpanMm 钳到 [1200, 8000]，越界计 clamped。
 * - ② columnPitchMm 钳到 [800, 6000]，越界计 clamped。
 * - ③ seclusion = min(1, 拱跨/8000×0.5 + (6000−柱距)/5200×0.5)，钳到 [0, 1]。
 * - ④ columnPitchMm > 5000 时 seepage = true，计 seepage。
 * - ⑤ 同拱跨同柱距重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / seepage）/ Empty（未设拱跨）/ Failed。
 *
 * 内部不变量破裂（如归一结果出现 NaN），公开事件集当前不会进入 Failed；fail() 与
 * failedCount / INVALID 标记按三包统计契约保留对称位，待后续扩展浮点入参再接触发路径。
 */
class ReadingcryptaHost {

    private companion object {
        /** 拱跨下限（毫米，判据①）。 */
        const val SPAN_MIN = 1200

        /** 拱跨上限（毫米，判据①）。 */
        const val SPAN_MAX = 8000

        /** 柱距下限（毫米，判据②）。 */
        const val PITCH_MIN = 800

        /** 柱距上限（毫米，判据②）。 */
        const val PITCH_MAX = 6000

        /** 拱跨折算分母：满幽深对应拱跨 8000mm（判据③）。 */
        const val SPAN_BASE = 8000f

        /** 拱跨项权重（判据③）。 */
        const val SPAN_WEIGHT = 0.5f

        /** 柱距项权重（判据③）。 */
        const val PITCH_WEIGHT = 0.5f

        /** 柱距差折算分母：6000 − 800 = 5200（判据③）。 */
        const val PITCH_SPAN = 5200f

        /** 幽深度归一上限（判据③）。 */
        const val SECLUSION_MAX = 1f

        /** 渗水闸门：严格大于才渗水（判据④）。 */
        const val SEEP_GATE = 5000
    }

    /** 当前地窖快照（不可变，外部只读）。 */
    var state: CryptaState = CryptaState(
        spec = CryptaSpec(vaultSpanMm = SPAN_MIN, columnPitchMm = PITCH_MIN),
        seclusion = 0f,
        seepage = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcryptaStage = ReadingcryptaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcryptaMark = ReadingcryptaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcryptaStats = ReadingcryptaStats.Empty
        private set

    /** 当前拱跨（已钳制）。 */
    private var span: Int = SPAN_MIN

    /** 当前柱距（已钳制）。 */
    private var pitch: Int = PITCH_MIN

    /** 是否已设拱跨（判据⑥ Empty 口径）。 */
    private var spanKnown: Boolean = false

    /** 当前渗水标记（快照回读）。 */
    private var seepage: Boolean = false

    /** 当前幽深度（快照回读）。 */
    private var seclusion: Float = 0f

    /** 上一条原始拱跨；用于判据⑤幂等比对。 */
    private var rawSpan: Int? = null

    /** 上一条原始柱距；用于判据⑤幂等比对。 */
    private var rawPitch: Int? = null

    /** 降级置位：发生过 clamped / seepage 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcryptaEvent): CryptaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcryptaEvent.SetSpan -> onSetSpan(event.n)
            is ReadingcryptaEvent.SetPitch -> onSetPitch(event.n)
            ReadingcryptaEvent.Reset -> onReset()
        }
    }

    private fun onSetSpan(n: Int): CryptaState {
        if (stage == ReadingcryptaStage.Failed) {
            return reject()
        }

        // 判据⑤：连续同拱跨同柱距幂等，早退不改状态，避免重复累加钳制 / 渗水计数。
        val idempotent = rawSpan != null && rawPitch != null && rawSpan == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcryptaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SPAN_MIN || n > SPAN_MAX
        span = n.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = n
        spanKnown = true

        recompute()
        seepage = isSeepage()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcryptaMark.CLAMPED
            }
            seepage -> {
                // 渗水归属柱距维度：拱跨事件只回读标记，不重复累计 seepageCount。
                degraded = true
                lastMark = ReadingcryptaMark.SEEPAGE
            }
            else -> lastMark = ReadingcryptaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPitch(n: Int): CryptaState {
        if (stage == ReadingcryptaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设拱跨时柱距上报被拒，快照保持 Empty。
        if (!spanKnown) {
            return reject()
        }

        val idempotent = rawSpan != null && rawPitch != null && rawPitch == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcryptaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PITCH_MIN || n > PITCH_MAX
        pitch = n.coerceIn(PITCH_MIN, PITCH_MAX)
        rawPitch = n

        recompute()
        seepage = isSeepage()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcryptaMark.CLAMPED
            }
            seepage -> {
                degraded = true
                stats = stats.copy(seepageCount = stats.seepageCount + 1)
                lastMark = ReadingcryptaMark.SEEPAGE
            }
            else -> lastMark = ReadingcryptaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CryptaState {
        span = SPAN_MIN
        pitch = PITCH_MIN
        spanKnown = false
        seepage = false
        seclusion = 0f
        rawSpan = null
        rawPitch = null
        degraded = false
        stage = ReadingcryptaStage.Empty
        reason = null
        lastMark = ReadingcryptaMark.PLAIN
        return publish()
    }

    /** 判据③：拱跨项 ×0.5 + 柱距差项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recompute() {
        val spanTerm = span.toFloat() / SPAN_BASE * SPAN_WEIGHT
        val pitchTerm = (PITCH_MAX.toFloat() - pitch.toFloat()) / PITCH_SPAN * PITCH_WEIGHT
        seclusion = min(SECLUSION_MAX, (spanTerm + pitchTerm).coerceIn(0f, SECLUSION_MAX))
    }

    /** 判据④：柱距严格大于 5000mm 判渗水。 */
    private fun isSeepage(): Boolean {
        return pitch > SEEP_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingcryptaStage.Failed) {
            return
        }
        stage = when {
            !spanKnown -> ReadingcryptaStage.Empty
            degraded -> ReadingcryptaStage.Degraded
            else -> ReadingcryptaStage.Ready
        }
    }

    private fun reject(): CryptaState {
        lastMark = ReadingcryptaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口；公开 Int 事件集当前不可达，保留对称位待扩展。
        reason = reasonText
        stage = ReadingcryptaStage.Failed
        lastMark = ReadingcryptaMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CryptaState {
        state = CryptaState(
            spec = CryptaSpec(vaultSpanMm = span, columnPitchMm = pitch),
            seclusion = seclusion,
            seepage = seepage,
        )
        return state
    }
}
