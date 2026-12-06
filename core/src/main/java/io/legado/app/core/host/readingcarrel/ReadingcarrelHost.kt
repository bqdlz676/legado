package io.legado.app.core.host.readingcarrel

import io.legado.app.core.host.readingcarrel.CarrelSpec
import io.legado.app.core.host.readingcarrel.CarrelState
import io.legado.app.core.host.readingcarrel.ReadingcarrelEvent
import io.legado.app.core.host.readingcarrel.ReadingcarrelMark
import io.legado.app.core.host.readingcarrel.ReadingcarrelStage
import io.legado.app.core.host.readingcarrel.ReadingcarrelStats
import kotlin.math.min

/**
 * 阅书龛状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛位 / 板率钳制、
 * 专注折算与互扰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① niches 钳到 [1, 60]，越界计 clamped。
 * - ② screenRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ privacy = min(1, (60-龛)/59×0.4 + 板率×0.6)，钳到 [0, 1]。
 * - ④ screenRatio < 0.25f 时 disturbed=true，计 disturbed。
 * - ⑤ 同位同板幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / disturbed）/ Empty（未设龛位）/ Failed。
 */
class ReadingcarrelHost {

    private companion object {
        /** 龛位数下限（判据①）。 */
        const val NICHE_MIN = 1

        /** 龛位数上限（判据①）。 */
        const val NICHE_MAX = 60

        /** 龛位折算基准：60 龛时龛位项为 0（判据③）。 */
        const val NICHE_BASE = 60f

        /** 龛位归一跨度：60 到 1 差 59（判据③）。 */
        const val NICHE_SPAN = 59f

        /** 龛位项权重（判据③）。 */
        const val NICHE_WEIGHT = 0.4f

        /** 隔光板率下限（判据②）。 */
        const val SCREEN_MIN = 0f

        /** 隔光板率上限（判据②）。 */
        const val SCREEN_MAX = 1f

        /** 板率项权重（判据③）。 */
        const val SCREEN_WEIGHT = 0.6f

        /** 专注归一下限（判据③）。 */
        const val PRIVACY_MIN = 0f

        /** 专注归一上限（判据③）。 */
        const val PRIVACY_MAX = 1f

        /** 互扰闸门：板率严格小于 0.25 才判互扰（判据④）。 */
        const val DISTURBED_GATE = 0.25f
    }

    /** 当前阅书龛快照（不可变，外部只读）。 */
    var state: CarrelState = CarrelState(
        spec = CarrelSpec(niches = NICHE_MIN, screenRatio = SCREEN_MIN),
        privacy = 0f,
        disturbed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcarrelStage = ReadingcarrelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcarrelMark = ReadingcarrelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcarrelStats = ReadingcarrelStats.Empty
        private set

    /** 当前龛位数（已钳制）。 */
    private var niches: Int = NICHE_MIN

    /** 当前隔光板率（已钳制）。 */
    private var screen: Float = SCREEN_MIN

    /** 是否已设龛位（判据⑥ Empty 口径）。 */
    private var nichesKnown: Boolean = false

    /** 是否已设板率；未设前不触发互扰标记，避免空数据误报。 */
    private var screenKnown: Boolean = false

    /** 当前互扰标记（快照回读）。 */
    private var disturbed: Boolean = false

    /** 当前独占专注度（快照回读）。 */
    private var privacy: Float = 0f

    /** 上一条原始龛位数；用于判据⑤幂等比对。 */
    private var rawNiches: Int? = null

    /** 上一条原始板率；用于判据⑤幂等比对。 */
    private var rawScreen: Float? = null

    /** 降级置位：发生过 clamped / disturbed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcarrelEvent): CarrelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcarrelEvent.SetNiches -> onSetNiches(event.n)
            is ReadingcarrelEvent.SetScreens -> onSetScreens(event.v)
            ReadingcarrelEvent.Reset -> onReset()
        }
    }

    private fun onSetNiches(n: Int): CarrelState {
        if (stage == ReadingcarrelStage.Failed) {
            return reject()
        }
        nichesKnown = true

        // 判据⑤：连续同位同板幂等，早退不改状态，避免重复累加互扰 / 钳制计数。
        val idempotent = rawNiches != null && rawNiches == n && rawScreen != null && rawScreen == screen
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcarrelMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < NICHE_MIN || n > NICHE_MAX
        niches = n.coerceIn(NICHE_MIN, NICHE_MAX)
        rawNiches = n
        rawScreen = screen

        recomputePrivacy()
        // 互扰由板率闸门判定；龛位事件只回读快照标记，不重复累计互扰计数，避免同态双计。
        disturbed = nichesKnown && screen < DISTURBED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcarrelMark.CLAMPED
        } else {
            lastMark = ReadingcarrelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetScreens(v: Float): CarrelState {
        if (stage == ReadingcarrelStage.Failed) {
            return reject()
        }
        // 判据⑥：未设龛位时板率上报被拒，快照保持 Empty。
        if (!nichesKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("隔光板率非有限值：$v")
            return state
        }
        screenKnown = true

        // 判据⑤：连续同板同位幂等，早退不改状态。
        val idempotent = rawNiches != null && rawScreen != null && rawScreen == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcarrelMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SCREEN_MIN || v > SCREEN_MAX
        screen = v.coerceIn(SCREEN_MIN, SCREEN_MAX)
        rawScreen = v

        recomputePrivacy()
        disturbed = screen < DISTURBED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcarrelMark.CLAMPED
            }
            disturbed -> {
                degraded = true
                stats = stats.copy(disturbedCount = stats.disturbedCount + 1)
                lastMark = ReadingcarrelMark.DISTURBED
            }
            else -> lastMark = ReadingcarrelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：专注 = min(1, (60-龛)/59×0.4 + 板率×0.6)，再钳到 [0, 1]。 */
    private fun recomputePrivacy() {
        val nichePart = (NICHE_BASE - niches.toFloat()) / NICHE_SPAN * NICHE_WEIGHT
        val screenPart = screen * SCREEN_WEIGHT
        val rawPrivacy = nichePart + screenPart
        privacy = min(PRIVACY_MAX, rawPrivacy.coerceIn(PRIVACY_MIN, PRIVACY_MAX))
    }

    private fun onReset(): CarrelState {
        niches = NICHE_MIN
        screen = SCREEN_MIN
        nichesKnown = false
        screenKnown = false
        disturbed = false
        privacy = 0f
        rawNiches = null
        rawScreen = null
        degraded = false
        stage = ReadingcarrelStage.Empty
        reason = null
        lastMark = ReadingcarrelMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcarrelStage.Failed) {
            return
        }
        stage = when {
            !nichesKnown -> ReadingcarrelStage.Empty
            degraded -> ReadingcarrelStage.Degraded
            else -> ReadingcarrelStage.Ready
        }
    }

    private fun reject(): CarrelState {
        lastMark = ReadingcarrelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingcarrelStage.Failed
        lastMark = ReadingcarrelMark.INVALID
    }

    private fun publish(): CarrelState {
        state = CarrelState(
            spec = CarrelSpec(niches = niches, screenRatio = screen),
            privacy = privacy,
            disturbed = disturbed,
        )
        return state
    }
}
