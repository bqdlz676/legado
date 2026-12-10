package io.legado.app.core.host.bookinlay

import io.legado.app.core.host.bookinlay.BookinlayEvent
import io.legado.app.core.host.bookinlay.BookinlayMark
import io.legado.app.core.host.bookinlay.BookinlayStage
import io.legado.app.core.host.bookinlay.BookinlayStats
import io.legado.app.core.host.bookinlay.InlaySpec
import io.legado.app.core.host.bookinlay.InlayState
import kotlin.math.max

/**
 * 镶嵌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，种类白名单 / 宽度钳制与
 * 嵌位留边判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① kind 只允许 "玉"/"贝"/"漆"/"木"，其他回落 "漆"，计 invalid。
 * - ② widthMm 钳到 [10, 200] mm，越界计 clamped。
 * - ③ insetMm = max(6, widthMm × 0.06)，恒在 [6, 12]。
 * - ④ widthMm 超过封面估算宽 120mm 时 fit=false，计 oversize。
 * - ⑤ 同 kind 重复下发幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（invalid / clamped / oversize）/ Empty（未设种类）/ Failed。
 */
class BookinlayHost {

    private companion object {
        /** 合法嵌片种类白名单（判据①）。 */
        val KINDS: Set<String> = setOf("玉", "贝", "漆", "木")

        /** 回落种类（判据①）。 */
        const val FALLBACK_KIND = "漆"

        /** 宽度区间（判据②）。 */
        const val WIDTH_MIN = 10f
        const val WIDTH_MAX = 200f

        /** 嵌位留边下限（判据③）。 */
        const val INSET_MIN = 6f

        /** 嵌位留边斜率（判据③）。 */
        const val INSET_RATIO = 0.06f

        /** 封面估算宽（mm，判据④）。 */
        const val COVER_WIDTH = 120f
    }

    /** 当前镶嵌快照（不可变，外部只读）；未设种类时留边为下限、嵌片视为合身。 */
    var state: InlayState = InlayState(InlaySpec(kind = FALLBACK_KIND, widthMm = WIDTH_MIN), insetMm = INSET_MIN, fit = true)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookinlayStage = BookinlayStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookinlayMark = BookinlayMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookinlayStats = BookinlayStats.Empty
        private set

    /** 当前嵌片种类；null 表示未设种类（判据⑥）。 */
    private var kind: String? = null

    /** 当前嵌片宽度（判据②③④）。 */
    private var width: Float = WIDTH_MIN

    /** 是否已设过宽度；未设时 fit 取合身默认。 */
    private var widthSet: Boolean = false

    /** 降级置位：发生过 invalid / clamped / oversize 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，白名单与钳制口径只此一处。 */
    fun dispatch(event: BookinlayEvent): InlayState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookinlayEvent.SetKind -> onSetKind(event.kind)
            is BookinlayEvent.SetWidth -> onSetWidth(event.widthMm)
            is BookinlayEvent.Reset -> onReset()
        }
    }

    private fun onSetKind(k: String): InlayState {
        if (stage == BookinlayStage.Failed) {
            return reject()
        }
        val valid = KINDS.contains(k)
        val resolved = if (valid) k else FALLBACK_KIND
        // 判据⑤：种类与当前值完全相同，重复事件幂等不改状态。
        val current = kind
        if (current != null && resolved == current && k == current) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BookinlayMark.IDEMPOTENT
            return publish()
        }
        kind = resolved
        if (!valid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BookinlayMark.INVALID
        } else {
            lastMark = BookinlayMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(w: Float): InlayState {
        if (stage == BookinlayStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            return fail("widthMm 非有限值：$w")
        }
        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        val nextWidth = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        // 判据幂等：宽度与当前值完全相同，重复事件不改状态。
        if (widthSet && nextWidth == width && w == width) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BookinlayMark.IDEMPOTENT
            return publish()
        }
        width = nextWidth
        widthSet = true
        val oversize = width > COVER_WIDTH
        // 超宽优先于钳位：钳位后仍超封面宽的，只记 oversize，clamped 计数让位；未超宽才记钳位。
        if (oversize) {
            degraded = true
            stats = stats.copy(oversizeCount = stats.oversizeCount + 1)
        } else if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            oversize -> BookinlayMark.OVERSIZE
            clamped -> BookinlayMark.CLAMPED
            else -> BookinlayMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): InlayState {
        kind = null
        width = WIDTH_MIN
        widthSet = false
        degraded = false
        stage = BookinlayStage.Empty
        reason = null
        lastMark = BookinlayMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == BookinlayStage.Failed) {
            return
        }
        stage = when {
            kind == null -> BookinlayStage.Empty
            degraded -> BookinlayStage.Degraded
            else -> BookinlayStage.Ready
        }
    }

    private fun reject(): InlayState {
        lastMark = BookinlayMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): InlayState {
        stage = BookinlayStage.Failed
        reason = message
        lastMark = BookinlayMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): InlayState {
        val inset = max(INSET_MIN, width * INSET_RATIO)
        val fit = if (widthSet) width <= COVER_WIDTH else true
        state = InlayState(
            spec = InlaySpec(kind = kind ?: FALLBACK_KIND, widthMm = width),
            insetMm = inset,
            fit = fit,
        )
        return state
    }
}
