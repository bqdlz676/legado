package io.legado.app.core.host.readingribbon

import io.legado.app.core.host.readingribbon.ReadingribbonStats
import io.legado.app.core.host.readingribbon.RibbonEvent
import io.legado.app.core.host.readingribbon.RibbonMark
import io.legado.app.core.host.readingribbon.RibbonSpec
import io.legado.app.core.host.readingribbon.RibbonStage
import io.legado.app.core.host.readingribbon.RibbonState

/**
 * 丝带书签状态机迁移器（纯 JVM，可单测）：事件进、不可变快照出；几何归一收口在本类，不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：progress 钳到 [0,1]，越界计 clamped；
 * - 判据②：lengthDp = 40 + progress × 160，结果钳到 [40,200]；
 * - 判据③：knot 位置 = progress 本身，钳到 [0.05,0.95]（贴边打结看不见），计 clamped；
 * - 判据④：colorKind 只允许 朱 / 靛 / 墨 / 金，其他回落「朱」计 invalid；
 * - 判据⑤：新进度 < 旧进度（回退）被拒计 rejected；
 * - 判据⑥：四态 Ready / Degraded(有 clamped/invalid) / Empty(未设进度) / Failed(非有限浮点)。
 */
class ReadingribbonHost {

    /** 当前丝带快照（不可变，外部只读）。 */
    var state: RibbonState = RibbonState(
        spec = RibbonSpec(progress = 0f, lengthDp = LEN_MIN, knot = KNOT_MIN),
        colorKind = FALLBACK_COLOR,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonStage = RibbonStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonMark = RibbonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingribbonStats = ReadingribbonStats.Empty
        private set

    /** 是否曾设过进度：空态靠这个标志判，不能看 state.spec.progress。 */
    private var hasProgress: Boolean = false

    /** 上一次被接受的进度（未钳制前的落点仅用于回退判定）。 */
    private var currentProgress: Float = 0f

    /** 累计是否出现过钳制 / 非法配色：Degraded 判定取累计口径，复位时一并清。 */
    private var anyClamped: Boolean = false
    private var anyInvalid: Boolean = false

    /** 是否处于非有限浮点失败态；被后续合法进度覆盖，配色事件不得把 Failed 降级。 */
    private var failed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonEvent): RibbonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonEvent.SetProgress -> onSetProgress(event.progress)
            is RibbonEvent.SetColor -> onSetColor(event.kind)
            RibbonEvent.Reset -> onReset()
        }
    }

    private fun onSetProgress(raw: Float): RibbonState {
        if (raw.isNaN() || raw.isInfinite()) {
            // 非有限浮点（NaN / ±Infinite）进 Failed，不产生 NaN 几何量。
            failed = true
            stage = RibbonStage.Failed
            reason = "进度非有限浮点：$raw"
            lastMark = RibbonMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }

        if (hasProgress && raw < currentProgress) {
            // 判据⑤：进度回退被拒，快照与已接受进度都不动。
            lastMark = RibbonMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }

        // 判据①：进度双向钳到 [0,1]。
        val progress = raw.coerceIn(0f, 1f)
        var clamped = raw < 0f || raw > 1f

        // 判据②：带长 = 40 + progress × 160，防御性钳到 [40,200]。
        val rawLength = LEN_BASE + progress * LEN_SLOPE
        val lengthDp = rawLength.coerceIn(LEN_MIN, LEN_MAX)
        clamped = clamped || rawLength < LEN_MIN || rawLength > LEN_MAX

        // 判据③：打结位置随进度，贴边看不见故钳到 [0.05,0.95]。
        val knot = progress.coerceIn(KNOT_MIN, KNOT_MAX)
        clamped = clamped || progress < KNOT_MIN || progress > KNOT_MAX

        currentProgress = progress
        hasProgress = true
        failed = false
        anyClamped = anyClamped || clamped
        reason = null
        state = RibbonState(spec = RibbonSpec(progress, lengthDp, knot), colorKind = state.colorKind)
        lastMark = if (clamped) RibbonMark.CLAMPED else RibbonMark.PLAIN
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onSetColor(rawKind: String): RibbonState {
        val kind = rawKind.trim()
        val resolved = if (kind in VALID_COLORS) kind else FALLBACK_COLOR
        val invalid = resolved != kind
        if (invalid) {
            // 判据④：非法配色回落兜底，计 invalid。
            anyInvalid = true
            lastMark = RibbonMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else {
            lastMark = RibbonMark.PLAIN
        }
        state = state.copy(colorKind = resolved)
        stats = stats.copy(successCount = stats.successCount + 1)
        if (!failed) {
            refreshStage()
        }
        return state
    }

    private fun onReset(): RibbonState {
        hasProgress = false
        anyClamped = false
        anyInvalid = false
        failed = false
        currentProgress = 0f
        state = RibbonState(
            spec = RibbonSpec(progress = 0f, lengthDp = LEN_MIN, knot = KNOT_MIN),
            colorKind = FALLBACK_COLOR,
        )
        stage = RibbonStage.Empty
        reason = null
        lastMark = RibbonMark.PLAIN
        return state
    }

    /** 状态收口：失败态优先保留；其余按 有进度 → Degraded/Ready → Empty 重算覆盖。 */
    private fun refreshStage() {
        stage = when {
            failed -> RibbonStage.Failed
            !hasProgress -> RibbonStage.Empty
            anyClamped || anyInvalid -> RibbonStage.Degraded
            else -> RibbonStage.Ready
        }
    }

    companion object {
        /** 带长基准（dp）：progress = 0 时的垂带长度。 */
        private const val LEN_BASE: Float = 40f

        /** 带长斜率：progress 每走 1，带长增 160dp。 */
        private const val LEN_SLOPE: Float = 160f

        /** 带长合法域 [40,200]（dp）。 */
        private const val LEN_MIN: Float = 40f
        private const val LEN_MAX: Float = 200f

        /** 打结位置合法域 [0.05,0.95]：贴边打结会被书脊遮住。 */
        private const val KNOT_MIN: Float = 0.05f
        private const val KNOT_MAX: Float = 0.95f

        /** 合法配色白名单；不在表内的配色一律回落 [FALLBACK_COLOR]。 */
        private val VALID_COLORS = setOf("朱", "靛", "墨", "金")

        /** 非法配色的兜底颜色。 */
        private const val FALLBACK_COLOR = "朱"
    }
}
