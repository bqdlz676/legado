package io.legado.app.core.host.readingodeon

import io.legado.app.core.host.readingodeon.OdeonSpec
import io.legado.app.core.host.readingodeon.OdeonState
import io.legado.app.core.host.readingodeon.ReadingodeonEvent
import io.legado.app.core.host.readingodeon.ReadingodeonMark
import io.legado.app.core.host.readingodeon.ReadingodeonStage
import io.legado.app.core.host.readingodeon.ReadingodeonStats
import kotlin.math.min

/**
 * 阅读音乐厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，包厢层数 / 开口宽度钳制、
 * 听感包裹折算与混响判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① boxTiers 钳到 [1, 5]，越界计 clamped。
 * - ② prosceniumWidthM 钳到 [4, 30]，越界计 clamped。
 * - ③ wrap = min(1, 包厢层数/5×0.5 + (30-开口宽)/26×0.5)，钳到 [0, 1]。
 * - ④ prosceniumWidthM > 18 时 reverberant=true，计 reverberant。
 * - ⑤ 同层同宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / reverberant）/ Empty（未设包厢）/ Failed。
 */
class ReadingodeonHost {

    private companion object {
        /** 包厢层数下限（判据①）。 */
        const val TIER_MIN = 1

        /** 包厢层数上限（判据①）。 */
        const val TIER_MAX = 5

        /** 层数折算基准：5 层时层数项为 1（判据③）。 */
        const val TIER_BASE = 5f

        /** 层数项权重（判据③）。 */
        const val TIER_WEIGHT = 0.5f

        /** 开口宽度下限（米，判据②）。 */
        const val WIDTH_MIN = 4

        /** 开口宽度上限（米，判据②）。 */
        const val WIDTH_MAX = 30

        /** 宽度跨距：上限减下限，用于宽度项归一（判据③）。 */
        const val WIDTH_SPAN = 26f

        /** 宽度项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 听感包裹下限（判据③）。 */
        const val WRAP_MIN = 0f

        /** 听感包裹上限（判据③）。 */
        const val WRAP_MAX = 1f

        /** 混响闸门：开口宽度严格大于 18 米才计入（判据④）。 */
        const val REVERB_GATE = 18
    }

    /** 当前音乐厅快照（不可变，外部只读）。 */
    var state: OdeonState = OdeonState(
        spec = OdeonSpec(boxTiers = TIER_MIN, prosceniumWidthM = WIDTH_MIN),
        wrap = 0f,
        reverberant = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingodeonStage = ReadingodeonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingodeonMark = ReadingodeonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingodeonStats = ReadingodeonStats.Empty
        private set

    /** 当前包厢层数（已钳制）。 */
    private var tiers: Int = TIER_MIN

    /** 当前开口宽度（已钳制）。 */
    private var width: Int = WIDTH_MIN

    /** 是否已设包厢层数（判据⑥ Empty 口径）。 */
    private var tiersKnown: Boolean = false

    /** 开口宽度是否已上报；混响判定需两维齐套（判据④）。 */
    private var widthSet: Boolean = false

    /** 当前混响标记（快照回读）。 */
    private var reverberant: Boolean = false

    /** 当前听感包裹度（快照回读）。 */
    private var wrap: Float = 0f

    /** 上一条原始包厢层数；用于判据⑤幂等比对。 */
    private var rawTiers: Int? = null

    /** 上一条原始开口宽度；用于判据⑤幂等比对。 */
    private var rawWidth: Int? = null

    /** 降级置位：发生过 clamped / reverberant 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingodeonEvent): OdeonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingodeonEvent.SetBoxes -> onSetBoxes(event.n)
            is ReadingodeonEvent.SetProscenium -> onSetProscenium(event.v)
            ReadingodeonEvent.Reset -> onReset()
        }
    }

    private fun onSetBoxes(n: Int): OdeonState {
        if (stage == ReadingodeonStage.Failed) {
            return reject()
        }
        tiersKnown = true

        // 判据⑤：连续同层同宽幂等，早退不改状态，避免重复累加混响 / 钳制计数。
        val idempotent = rawTiers != null && rawTiers == n && rawWidth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingodeonMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TIER_MIN || n > TIER_MAX
        tiers = n.coerceIn(TIER_MIN, TIER_MAX)
        rawTiers = n

        // 判据④：开口宽度未上报时不据默认零值判混响；齐套后按 false→true 跃迁落账一次。
        val wasReverb = reverberant
        recomputeWrap()
        val reverbNow = widthSet && width > REVERB_GATE
        reverberant = reverbNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingodeonMark.CLAMPED
            }
            reverbNow -> {
                degraded = true
                if (!wasReverb) {
                    stats = stats.copy(reverberantCount = stats.reverberantCount + 1)
                }
                lastMark = ReadingodeonMark.REVERBERANT
            }
            else -> lastMark = ReadingodeonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProscenium(v: Int): OdeonState {
        if (stage == ReadingodeonStage.Failed) {
            return reject()
        }
        // 判据⑥：未设包厢层数时开口宽度上报被拒，快照保持 Empty。
        if (!tiersKnown) {
            return reject()
        }

        // 判据⑤：连续同宽同层幂等，早退不改状态。
        val idempotent = rawTiers != null && rawWidth != null && rawWidth == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingodeonMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v
        widthSet = true

        // 判据④：只在 false→true 跃迁时落一次混响账，重复落定事件不重复累计。
        val wasReverb = reverberant
        recomputeWrap()
        val reverbNow = width > REVERB_GATE
        reverberant = reverbNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingodeonMark.CLAMPED
            }
            reverbNow -> {
                degraded = true
                if (!wasReverb) {
                    stats = stats.copy(reverberantCount = stats.reverberantCount + 1)
                }
                lastMark = ReadingodeonMark.REVERBERANT
            }
            else -> lastMark = ReadingodeonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：听感包裹 = min(1, 层数/5×0.5 + (30-开口宽)/26×0.5)，再钳到 [0, 1]。 */
    private fun recomputeWrap() {
        val tierPart = tiers.toFloat() / TIER_BASE * TIER_WEIGHT
        val widthPart = (WIDTH_MAX.toFloat() - width.toFloat()) / WIDTH_SPAN * WIDTH_WEIGHT
        val rawWrap = tierPart + widthPart
        wrap = min(WRAP_MAX, rawWrap.coerceIn(WRAP_MIN, WRAP_MAX))
    }

    private fun onReset(): OdeonState {
        tiers = TIER_MIN
        width = WIDTH_MIN
        tiersKnown = false
        widthSet = false
        reverberant = false
        wrap = 0f
        rawTiers = null
        rawWidth = null
        degraded = false
        stage = ReadingodeonStage.Empty
        reason = null
        lastMark = ReadingodeonMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingodeonStage.Failed) {
            return
        }
        stage = when {
            !tiersKnown -> ReadingodeonStage.Empty
            degraded -> ReadingodeonStage.Degraded
            else -> ReadingodeonStage.Ready
        }
    }

    private fun reject(): OdeonState {
        lastMark = ReadingodeonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingodeonStage.Failed
        lastMark = ReadingodeonMark.INVALID
    }

    private fun publish(): OdeonState {
        state = OdeonState(
            spec = OdeonSpec(boxTiers = tiers, prosceniumWidthM = width),
            wrap = wrap,
            reverberant = reverberant,
        )
        return state
    }
}
