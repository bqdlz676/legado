package io.legado.app.core.host.bookridge

import io.legado.app.core.host.bookridge.BookridgeEvent
import io.legado.app.core.host.bookridge.BookridgeMark
import io.legado.app.core.host.bookridge.BookridgeStage
import io.legado.app.core.host.bookridge.BookridgeState
import io.legado.app.core.host.bookridge.BookridgeStats
import io.legado.app.core.host.bookridge.BookridgeSpec
import kotlin.math.min

/**
 * 书脊棱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，棱深 / 高光宽度
 * 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① thicknessMm 钳到 [8, 80] mm，越界计 clamped。
 * - ② volumeNo < 1 回落 1，计 invalid。
 * - ③ ridgeDepth = 2 + min(4, thicknessMm/20)，钳到 [2, 6]。
 * - ④ highlightDp = 1.5 + volumeNo × 0.2，钳到 [1.5, 6]。
 * - ⑤ 同一 (thickness, volumeNo) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / invalid）/ Empty（未设厚度）/ Failed。
 */
class BookridgeHost {

    private companion object {
        /** 书厚下限（毫米，判据①）。 */
        const val THICK_MIN = 8f

        /** 书厚上限（毫米，判据①）。 */
        const val THICK_MAX = 80f

        /** 卷册序号下限（判据②）。 */
        const val VOLUME_MIN = 1

        /** 棱深基数（判据③）。 */
        const val DEPTH_BASE = 2f

        /** 棱深随厚度增长的上限增量（判据③）。 */
        const val DEPTH_CAP = 4f

        /** 厚度折算系数：每 20mm 贡献 1 份增量（判据③）。 */
        const val DEPTH_PER_20MM = 20f

        /** 棱深下限（判据③）。 */
        const val DEPTH_MIN = 2f

        /** 棱深上限（判据③）。 */
        const val DEPTH_MAX = 6f

        /** 高光宽度基数（判据④）。 */
        const val HIGHLIGHT_BASE = 1.5f

        /** 每卷册序号贡献的高光宽度（判据④）。 */
        const val HIGHLIGHT_PER_VOLUME = 0.2f

        /** 高光宽度下限（判据④）。 */
        const val HIGHLIGHT_MIN = 1.5f

        /** 高光宽度上限（判据④）。 */
        const val HIGHLIGHT_MAX = 6f
    }

    /** 当前书脊棱快照（不可变，外部只读）。 */
    var state: BookridgeState = BookridgeState(
        spec = BookridgeSpec(thicknessMm = 0f, volumeNo = 1),
        ridgeDepth = 0f,
        highlightDp = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookridgeStage = BookridgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookridgeMark = BookridgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookridgeStats = BookridgeStats.Empty
        private set

    /** 厚度是否已设置；未设置落 Empty（判据⑥）。 */
    private var thicknessSet: Boolean = false

    /** 当前归一后的书厚（毫米）。 */
    private var thicknessMm: Float = 0f

    /** 当前卷册序号。 */
    private var volumeNo: Int = VOLUME_MIN

    /** 当前棱深。 */
    private var ridgeDepth: Float = 0f

    /** 当前高光宽度。 */
    private var highlightDp: Float = 0f

    /** 降级置位：发生过 clamped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改内部规格，钳制与回落口径只此一处。 */
    fun dispatch(event: BookridgeEvent): BookridgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookridgeEvent.SetThickness -> onSetThickness(event.v)
            is BookridgeEvent.SetVolume -> onSetVolume(event.n)
            BookridgeEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(v: Float): BookridgeState {
        if (stage == BookridgeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("厚度含非有限浮点：$v")
            return state
        }

        val clamped = v < THICK_MIN || v > THICK_MAX
        val thick = v.coerceIn(THICK_MIN, THICK_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (thicknessSet && thick == thicknessMm && volumeNo == this.volumeNo) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BookridgeMark.IDEMPOTENT
            return publish()
        }

        thicknessMm = thick
        thicknessSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) BookridgeMark.CLAMPED else BookridgeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVolume(n: Int): BookridgeState {
        if (stage == BookridgeStage.Failed) {
            return reject()
        }

        val invalid = n < VOLUME_MIN
        val vol = if (invalid) VOLUME_MIN else n
        // 判据⑤：非法回落不算幂等；归一后规格完全相同才幂等。
        if (!invalid && thicknessSet && vol == volumeNo && thicknessMm == this.thicknessMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BookridgeMark.IDEMPOTENT
            return publish()
        }

        volumeNo = vol
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = if (invalid) BookridgeMark.INVALID else BookridgeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 棱深 = 2 + min(4, 厚度/20)；高光 = 1.5 + 卷册 × 0.2（判据③④）。 */
    private fun recompute() {
        ridgeDepth = (DEPTH_BASE + min(DEPTH_CAP, thicknessMm / DEPTH_PER_20MM))
            .coerceIn(DEPTH_MIN, DEPTH_MAX)
        highlightDp = (HIGHLIGHT_BASE + volumeNo.toFloat() * HIGHLIGHT_PER_VOLUME)
            .coerceIn(HIGHLIGHT_MIN, HIGHLIGHT_MAX)
    }

    private fun onReset(): BookridgeState {
        thicknessSet = false
        thicknessMm = 0f
        volumeNo = VOLUME_MIN
        ridgeDepth = 0f
        highlightDp = 0f
        degraded = false
        stage = BookridgeStage.Empty
        reason = null
        lastMark = BookridgeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == BookridgeStage.Failed) {
            return
        }
        stage = when {
            !thicknessSet -> BookridgeStage.Empty
            degraded -> BookridgeStage.Degraded
            else -> BookridgeStage.Ready
        }
    }

    private fun reject(): BookridgeState {
        lastMark = BookridgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BookridgeStage.Failed
        lastMark = BookridgeMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): BookridgeState {
        state = BookridgeState(
            spec = BookridgeSpec(thicknessMm = thicknessMm, volumeNo = volumeNo),
            ridgeDepth = ridgeDepth,
            highlightDp = highlightDp,
        )
        return state
    }
}
