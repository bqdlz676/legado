package io.legado.app.core.host.shelfcartouche

import io.legado.app.core.host.shelfcartouche.CartoucheSpec
import io.legado.app.core.host.shelfcartouche.CartoucheState
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheEvent
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheMark
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheStage
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheStats
import kotlin.math.min

/**
 * 卷花饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，外框宽 / 高 / 圈数钳制、
 * 聚拢指数折算与挤压判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① frameWidthMm 钳到 [10, 300]，越界计 clamped。
 * - ② frameHeightMm 钳到 [10, 300]，越界计 clamped。
 * - ③ curlTurns 钳到 [1, 8]，越界计 clamped。
 * - ④ focus = min(1, (宽 + 高)/600×0.6 + 圈数/8×0.4)，钳到 [0, 1]。
 * - ⑤ frameHeightMm < frameWidthMm × 0.4 时 crushed=true，计 crushed。
 * - ⑥ 同宽同高同圈幂等，计 idempotent。
 * - ⑦ Ready / Degraded（clamped / crushed）/ Empty（未设外框宽）/ Failed。
 */
class ShelfcartoucheHost {

    private companion object {
        /** 外框宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 10f

        /** 外框宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 300f

        /** 外框高下限（毫米，判据②）。 */
        const val HEIGHT_MIN = 10f

        /** 外框高上限（毫米，判据②）。 */
        const val HEIGHT_MAX = 300f

        /** 圈数下限（判据③）。 */
        const val CURL_MIN = 1

        /** 圈数上限（判据③）。 */
        const val CURL_MAX = 8

        /** 宽高和折算基准：600mm 时外框项为 1（判据④）。 */
        const val FRAME_BASE = 600f

        /** 外框项权重（判据④）。 */
        const val FRAME_WEIGHT = 0.6f

        /** 圈数折算基准：8 圈时圈数项为 1（判据④）。 */
        const val CURL_BASE = 8f

        /** 圈数项权重（判据④）。 */
        const val CURL_WEIGHT = 0.4f

        /** 聚拢指数下限（判据④）。 */
        const val FOCUS_MIN = 0f

        /** 聚拢指数上限（判据④）。 */
        const val FOCUS_MAX = 1f

        /** 挤压闸门：外框高严格小于宽的 0.4 倍才计入（判据⑤）。 */
        const val CRUSH_GATE = 0.4f
    }

    /** 当前卷花饰快照（不可变，外部只读）。 */
    var state: CartoucheState = CartoucheState(
        spec = CartoucheSpec(frameWidthMm = WIDTH_MIN, frameHeightMm = HEIGHT_MIN, curlTurns = CURL_MIN),
        focus = 0f,
        crushed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcartoucheStage = ShelfcartoucheStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcartoucheMark = ShelfcartoucheMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcartoucheStats = ShelfcartoucheStats.Empty
        private set

    /** 当前外框宽（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 当前外框高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前圈数（已钳制）。 */
    private var curls: Int = CURL_MIN

    /** 是否已设外框宽（判据⑦ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设外框高；高未显式设过前不按默认值判挤压，避免占位值误触坏标记。 */
    private var heightKnown: Boolean = false

    /** 当前挤压标记（快照回读）。 */
    private var crushed: Boolean = false

    /** 当前聚拢指数（快照回读）。 */
    private var focus: Float = 0f

    /** 上一条原始宽；用于判据⑥幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始高；用于判据⑥幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始圈数；用于判据⑥幂等比对。 */
    private var rawCurls: Int? = null

    /** 降级置位：发生过 clamped / crushed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 挤压边沿记忆：仅 false→true 新进入挤压累计 crushedCount，延续态后续事件只回读不重复累计。 */
    private var wasCrushed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcartoucheEvent): CartoucheState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcartoucheEvent.SetWidth -> onSetWidth(event.v)
            is ShelfcartoucheEvent.SetHeight -> onSetHeight(event.v)
            is ShelfcartoucheEvent.SetCurls -> onSetCurls(event.n)
            ShelfcartoucheEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): CartoucheState {
        if (stage == ShelfcartoucheStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("外框宽非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑥：连续同宽同高同圈幂等，早退不改状态，避免重复累加挤压 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawHeight != null && rawCurls != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcartoucheMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v

        recomputeFocus()
        crushed = heightKnown && height < width * CRUSH_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfcartoucheMark.CLAMPED
        }
        if (crushed) {
            degraded = true
            if (!wasCrushed) {
                stats = stats.copy(crushedCount = stats.crushedCount + 1)
            }
            if (!clamped) {
                lastMark = ShelfcartoucheMark.CRUSHED
            }
        } else if (!clamped) {
            lastMark = ShelfcartoucheMark.PLAIN
        }
        wasCrushed = crushed
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(v: Float): CartoucheState {
        if (stage == ShelfcartoucheStage.Failed) {
            return reject()
        }
        // 判据⑦：未设外框宽时高上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("外框高非有限值：$v")
            return state
        }

        // 判据⑥：连续同高同宽同圈幂等，早退不改状态。
        val idempotent = rawWidth != null && rawHeight != null && rawHeight == v && rawCurls != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcartoucheMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v
        heightKnown = true

        recomputeFocus()
        crushed = height < width * CRUSH_GATE
        if (crushed) {
            degraded = true
            if (!wasCrushed) {
                stats = stats.copy(crushedCount = stats.crushedCount + 1)
            }
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcartoucheMark.CLAMPED
            }
            crushed -> {
                degraded = true
                lastMark = ShelfcartoucheMark.CRUSHED
            }
            else -> lastMark = ShelfcartoucheMark.PLAIN
        }
        wasCrushed = crushed
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCurls(n: Int): CartoucheState {
        if (stage == ShelfcartoucheStage.Failed) {
            return reject()
        }
        // 判据⑦：未设外框宽时圈数上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }

        // 判据⑥：连续同圈同宽同高幂等，早退不改状态。
        val idempotent = rawWidth != null && rawHeight != null && rawCurls != null && rawCurls == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcartoucheMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CURL_MIN || n > CURL_MAX
        curls = n.coerceIn(CURL_MIN, CURL_MAX)
        rawCurls = n

        recomputeFocus()
        // crushed 由宽高双字段共算，圈数事件与挤压判定无关，只回读标记与置降级，不累计 crushedCount。
        crushed = heightKnown && height < width * CRUSH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcartoucheMark.CLAMPED
            }
            crushed -> {
                degraded = true
                lastMark = ShelfcartoucheMark.CRUSHED
            }
            else -> lastMark = ShelfcartoucheMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据④：focus = min(1, (宽 + 高)/600×0.6 + 圈数/8×0.4)，再钳到 [0, 1]。 */
    private fun recomputeFocus() {
        val framePart = (width + height) / FRAME_BASE * FRAME_WEIGHT
        val curlPart = curls.toFloat() / CURL_BASE * CURL_WEIGHT
        val rawFocus = framePart + curlPart
        focus = min(FOCUS_MAX, rawFocus.coerceIn(FOCUS_MIN, FOCUS_MAX))
    }

    private fun onReset(): CartoucheState {
        width = WIDTH_MIN
        height = HEIGHT_MIN
        curls = CURL_MIN
        widthKnown = false
        heightKnown = false
        crushed = false
        focus = 0f
        rawWidth = null
        rawHeight = null
        rawCurls = null
        wasCrushed = false
        degraded = false
        stage = ShelfcartoucheStage.Empty
        reason = null
        lastMark = ShelfcartoucheMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcartoucheStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfcartoucheStage.Empty
            degraded -> ShelfcartoucheStage.Degraded
            else -> ShelfcartoucheStage.Ready
        }
    }

    private fun reject(): CartoucheState {
        lastMark = ShelfcartoucheMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfcartoucheStage.Failed
        lastMark = ShelfcartoucheMark.INVALID
    }

    private fun publish(): CartoucheState {
        state = CartoucheState(
            spec = CartoucheSpec(frameWidthMm = width, frameHeightMm = height, curlTurns = curls),
            focus = focus,
            crushed = crushed,
        )
        return state
    }
}
