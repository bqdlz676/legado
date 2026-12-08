package io.legado.app.core.host.shelfbackboard

import io.legado.app.core.host.shelfbackboard.BackboardSpec
import io.legado.app.core.host.shelfbackboard.BackboardState
import io.legado.app.core.host.shelfbackboard.ShelfbackboardEvent
import io.legado.app.core.host.shelfbackboard.ShelfbackboardMark
import io.legado.app.core.host.shelfbackboard.ShelfbackboardStage
import io.legado.app.core.host.shelfbackboard.ShelfbackboardStats
import kotlin.math.min

/**
 * 书架背板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，刚度指数折算与
 * 中撑判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① thicknessMm 钳到 [3,25] 毫米，越界计 clamped。
 * - ② cabinetWidthMm 钳到 [300,2400] 毫米，越界计 clamped。
 * - ③ rigidity = min(1, 厚/25 × 0.7 + (1 - 宽/2400) × 0.3)，钳到 [0,1]。
 * - ④ rigidity < 0.4 时 needsMidBrace = true，计 midBrace。
 * - ⑤ 同一 (thicknessMm, cabinetWidthMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / midBrace）/ Empty（未设板厚）/ Failed。
 */
class ShelfbackboardHost {

    private companion object {
        /** 板厚下限（毫米，判据①）。 */
        const val THICK_MIN = 3f

        /** 板厚上限（毫米，判据①）。 */
        const val THICK_MAX = 25f

        /** 柜宽下限（毫米，判据②）。 */
        const val WIDTH_MIN = 300f

        /** 柜宽上限（毫米，判据②）。 */
        const val WIDTH_MAX = 2400f

        /** 板厚满档折算分母（判据③）。 */
        const val THICK_FULL = 25f

        /** 柜宽满档折算分母（判据③）。 */
        const val WIDTH_FULL = 2400f

        /** 板厚在刚度指数中的权重（判据③）。 */
        const val THICK_WEIGHT = 0.7f

        /** 柜宽在刚度指数中的权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.3f

        /** 刚度指数下限（判据③）。 */
        const val RIGIDITY_MIN = 0f

        /** 刚度指数上限（判据③）。 */
        const val RIGIDITY_MAX = 1f

        /** 中撑触发刚度阈值（判据④）：严格小于才需中撑。 */
        const val MID_BRACE_THRESHOLD = 0.4f
    }

    /** 当前书架背板快照（不可变，外部只读）。 */
    var state: BackboardState = BackboardState(
        spec = BackboardSpec(thicknessMm = 0f, cabinetWidthMm = 0f),
        rigidity = 0f,
        needsMidBrace = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbackboardStage = ShelfbackboardStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbackboardMark = ShelfbackboardMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbackboardStats = ShelfbackboardStats.Empty
        private set

    /** 板厚是否已设置；未设置落 Empty（判据⑥）。 */
    private var thicknessSet: Boolean = false

    /** 是否已设柜宽；中撑判定需两维齐套（判据④）。 */
    private var widthSet: Boolean = false

    /** 当前归一后的板厚（毫米）。 */
    private var thicknessMm: Float = 0f

    /** 当前归一后的柜宽（毫米）。 */
    private var cabinetWidthMm: Float = 0f

    /** 当前刚度指数。 */
    private var rigidity: Float = 0f

    /** 当前是否需中撑。 */
    private var needsMidBrace: Boolean = false

    /** 降级置位：发生过 clamped / midBrace 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbackboardEvent): BackboardState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbackboardEvent.SetThickness -> onSetThickness(event.t)
            is ShelfbackboardEvent.SetWidth -> onSetWidth(event.w)
            ShelfbackboardEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(t: Float): BackboardState {
        if (stage == ShelfbackboardStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("背板厚含非有限浮点：$t")
            return state
        }

        val clamped = t < THICK_MIN || t > THICK_MAX
        val thick = t.coerceIn(THICK_MIN, THICK_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (thicknessSet && thick == thicknessMm && cabinetWidthMm == this.cabinetWidthMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbackboardMark.IDEMPOTENT
            return publish()
        }

        thicknessMm = thick
        thicknessSet = true
        recompute()
        // 判据④：次维柜宽未上报时不据默认零值判中撑；齐套后按 false→true 跃迁落账一次。
        val wasMidBrace = needsMidBrace
        val midBraceNow = widthSet && rigidity < MID_BRACE_THRESHOLD - 1e-6f
        needsMidBrace = midBraceNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (midBraceNow) {
            degraded = true
            if (!wasMidBrace) {
                stats = stats.copy(midBraceCount = stats.midBraceCount + 1)
            }
        }
        lastMark = when {
            clamped -> ShelfbackboardMark.CLAMPED
            midBraceNow -> ShelfbackboardMark.MID_BRACE
            else -> ShelfbackboardMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(w: Float): BackboardState {
        if (stage == ShelfbackboardStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("柜体宽含非有限浮点：$w")
            return state
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        val width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (thicknessSet && width == cabinetWidthMm && thicknessMm == this.thicknessMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbackboardMark.IDEMPOTENT
            return publish()
        }

        cabinetWidthMm = width
        widthSet = true
        recompute()
        val wasMidBrace = needsMidBrace
        val midBraceNow = rigidity < MID_BRACE_THRESHOLD - 1e-6f
        needsMidBrace = midBraceNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (midBraceNow) {
            degraded = true
            if (!wasMidBrace) {
                stats = stats.copy(midBraceCount = stats.midBraceCount + 1)
            }
        }
        lastMark = when {
            clamped -> ShelfbackboardMark.CLAMPED
            midBraceNow -> ShelfbackboardMark.MID_BRACE
            else -> ShelfbackboardMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 刚度指数 = 厚/25 × 0.7 + (1 - 宽/2400) × 0.3（钳到 [0,1]）；中撑 = rigidity < 0.4（判据③④）。 */
    private fun recompute() {
        val thickPart = thicknessMm / THICK_FULL * THICK_WEIGHT
        val widthPart = (1f - cabinetWidthMm / WIDTH_FULL) * WIDTH_WEIGHT
        rigidity = min(RIGIDITY_MAX, (thickPart + widthPart).coerceIn(RIGIDITY_MIN, RIGIDITY_MAX))
    }

    private fun onReset(): BackboardState {
        thicknessSet = false
        widthSet = false
        thicknessMm = 0f
        cabinetWidthMm = 0f
        rigidity = 0f
        needsMidBrace = false
        degraded = false
        stage = ShelfbackboardStage.Empty
        reason = null
        lastMark = ShelfbackboardMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfbackboardStage.Failed) {
            return
        }
        stage = when {
            !thicknessSet -> ShelfbackboardStage.Empty
            degraded -> ShelfbackboardStage.Degraded
            else -> ShelfbackboardStage.Ready
        }
    }

    private fun reject(): BackboardState {
        lastMark = ShelfbackboardMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfbackboardStage.Failed
        lastMark = ShelfbackboardMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): BackboardState {
        state = BackboardState(
            spec = BackboardSpec(thicknessMm = thicknessMm, cabinetWidthMm = cabinetWidthMm),
            rigidity = rigidity,
            needsMidBrace = needsMidBrace,
        )
        return state
    }
}
