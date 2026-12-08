package io.legado.app.core.host.readingplinth

import io.legado.app.core.host.readingplinth.PlinthSpec
import io.legado.app.core.host.readingplinth.PlinthState
import io.legado.app.core.host.readingplinth.ReadingplinthEvent
import io.legado.app.core.host.readingplinth.ReadingplinthMark
import io.legado.app.core.host.readingplinth.ReadingplinthStage
import io.legado.app.core.host.readingplinth.ReadingplinthStats

/**
 * 读台座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，重心偏移 /
 * 配重公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tiltDeg 钳到 [0,60] 度，越界计 clamped。
 * - ② bookThickMm 钳到 [3,80] 毫米，越界计 clamped。
 * - ③ centerShift = (书厚/80) × (倾角/60) × 1.6，钳到 [0,1.6]。
 * - ④ centerShift > 1.0 时 needWeight = true，计 needWeight；配重判定需两维齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同一 (tiltDeg, bookThickMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / needWeight）/ Empty（未设倾角）/ Failed。
 */
class ReadingplinthHost {

    private companion object {
        /** 倾角下限（度，判据①）。 */
        const val TILT_MIN = 0f

        /** 倾角上限（度，判据①）。 */
        const val TILT_MAX = 60f

        /** 书厚下限（毫米，判据②）。 */
        const val THICK_MIN = 3f

        /** 书厚上限（毫米，判据②）。 */
        const val THICK_MAX = 80f

        /** 书厚满档折算分母（判据③）。 */
        const val SHIFT_FULL_THICK = 80f

        /** 倾角满档折算分母（判据③）。 */
        const val SHIFT_FULL_TILT = 60f

        /** 重心偏移放大系数（判据③）。 */
        const val SHIFT_FACTOR = 1.6f

        /** 重心偏移下限（判据③）。 */
        const val SHIFT_MIN = 0f

        /** 重心偏移上限（判据③）。 */
        const val SHIFT_MAX = 1.6f

        /** 配重触发偏移阈值（判据④）。 */
        const val NEED_WEIGHT = 1.0f
    }

    /** 当前读台座快照（不可变，外部只读）。 */
    var state: PlinthState = PlinthState(
        spec = PlinthSpec(tiltDeg = 0f, bookThickMm = 0f),
        centerShift = 0f,
        needWeight = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingplinthStage = ReadingplinthStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingplinthMark = ReadingplinthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingplinthStats = ReadingplinthStats.Empty
        private set

    /** 倾角是否已设置；未设置落 Empty（判据⑥）。 */
    private var tiltSet: Boolean = false

    /** 书厚是否已设置；配重判定需两维齐套（判据④）。 */
    private var thickSet: Boolean = false

    /** 当前归一后的倾角（度）。 */
    private var tiltDeg: Float = 0f

    /** 当前归一后的书厚（毫米）。 */
    private var bookThickMm: Float = 0f

    /** 当前重心偏移。 */
    private var centerShift: Float = 0f

    /** 当前是否需配重。 */
    private var needWeight: Boolean = false

    /** 降级置位：发生过 clamped / needWeight 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingplinthEvent): PlinthState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingplinthEvent.SetTilt -> onSetTilt(event.deg)
            is ReadingplinthEvent.SetThick -> onSetThick(event.mm)
            ReadingplinthEvent.Reset -> onReset()
        }
    }

    private fun onSetTilt(deg: Float): PlinthState {
        if (stage == ReadingplinthStage.Failed) {
            return reject()
        }
        if (deg.isNaN() || deg.isInfinite()) {
            fail("倾角含非有限浮点：$deg")
            return state
        }

        val clamped = deg < TILT_MIN || deg > TILT_MAX
        val tilt = deg.coerceIn(TILT_MIN, TILT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (tiltSet && tilt == tiltDeg && bookThickMm == this.bookThickMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingplinthMark.IDEMPOTENT
            return publish()
        }

        tiltDeg = tilt
        tiltSet = true
        val wasNeedWeight = needWeight
        recompute()
        // 判据④：次维（书厚）未上报时不据默认零值判配重；齐套后按 false→true 跃迁落账一次。
        val needWeightNow = thickSet && centerShift > NEED_WEIGHT
        needWeight = needWeightNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (needWeightNow) {
            degraded = true
            if (!wasNeedWeight) {
                stats = stats.copy(needWeightCount = stats.needWeightCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingplinthMark.CLAMPED
            needWeightNow -> ReadingplinthMark.NEED_WEIGHT
            else -> ReadingplinthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetThick(mm: Float): PlinthState {
        if (stage == ReadingplinthStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("书厚含非有限浮点：$mm")
            return state
        }

        val clamped = mm < THICK_MIN || mm > THICK_MAX
        val thick = mm.coerceIn(THICK_MIN, THICK_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (tiltSet && thick == bookThickMm && tiltDeg == this.tiltDeg) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingplinthMark.IDEMPOTENT
            return publish()
        }

        bookThickMm = thick
        thickSet = true
        val wasNeedWeight = needWeight
        recompute()
        val needWeightNow = centerShift > NEED_WEIGHT
        needWeight = needWeightNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (needWeightNow) {
            degraded = true
            if (!wasNeedWeight) {
                stats = stats.copy(needWeightCount = stats.needWeightCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingplinthMark.CLAMPED
            needWeightNow -> ReadingplinthMark.NEED_WEIGHT
            else -> ReadingplinthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 重心偏移 = (书厚/80) × (倾角/60) × 1.6（钳到 [0,1.6]）（判据③）；配重判定在分发侧落账。 */
    private fun recompute() {
        centerShift = (bookThickMm / SHIFT_FULL_THICK * (tiltDeg / SHIFT_FULL_TILT) * SHIFT_FACTOR)
            .coerceIn(SHIFT_MIN, SHIFT_MAX)
    }

    private fun onReset(): PlinthState {
        tiltSet = false
        thickSet = false
        tiltDeg = 0f
        bookThickMm = 0f
        centerShift = 0f
        needWeight = false
        degraded = false
        stage = ReadingplinthStage.Empty
        reason = null
        lastMark = ReadingplinthMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingplinthStage.Failed) {
            return
        }
        stage = when {
            !tiltSet -> ReadingplinthStage.Empty
            degraded -> ReadingplinthStage.Degraded
            else -> ReadingplinthStage.Ready
        }
    }

    private fun reject(): PlinthState {
        lastMark = ReadingplinthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingplinthStage.Failed
        lastMark = ReadingplinthMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): PlinthState {
        state = PlinthState(
            spec = PlinthSpec(tiltDeg = tiltDeg, bookThickMm = bookThickMm),
            centerShift = centerShift,
            needWeight = needWeight,
        )
        return state
    }
}
