package io.legado.app.core.host.shelfpulvinus2

import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Event
import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Mark
import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Stage
import io.legado.app.core.host.shelfpulvinus2.Shelfpulvinus2Stats
import io.legado.app.core.host.shelfpulvinus2.Pulvinus2Spec
import io.legado.app.core.host.shelfpulvinus2.Pulvinus2State

/**
 * 垫枕饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，垫数 / 垫床宽钳制、
 * 柔软感折算与压扁判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cushions 钳到 [1, 8]，越界计 clamped。
 * - ② bedMm 钳到 [60, 320]，越界计 clamped。
 * - ③ pillow = min(1, 垫数/8×0.5 + 床宽/320×0.5)，coerceIn [0,1]。
 * - ④ bedMm < 100 时 flattened=true，计 flattened（100 不判）。
 * - ⑤ 同垫数同床宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ Ready / Degraded（clamped / flattened）/ Empty（未设垫数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ShelfPulvinus2Host {

    private companion object {
        /** 垫数下限（判据①）。 */
        const val CUSH_MIN = 1

        /** 垫数上限（判据①）。 */
        const val CUSH_MAX = 8

        /** 床宽下限（判据②）。 */
        const val BED_MIN = 60

        /** 床宽上限（判据②）。 */
        const val BED_MAX = 320

        /** 垫数归一基准（判据③）。 */
        const val CUSH_NORM = 8f

        /** 床宽归一基准（判据③）。 */
        const val BED_NORM = 320f

        /** 垫数折算柔软感权重（判据③）。 */
        const val WEIGHT_CUSH = 0.5f

        /** 床宽折算柔软感权重（判据③）。 */
        const val WEIGHT_BED = 0.5f

        /** 压扁阈值：床宽严格小于该值判 flattened（判据④）。 */
        const val FLATTENED_BELOW = 100
    }

    /** 当前垫枕快照（不可变，外部只读）；未设垫数时规格为零值。 */
    var state: Pulvinus2State = Pulvinus2State(
        spec = Pulvinus2Spec(cushions = 0, bedMm = 0),
        pillow = 0f,
        flattened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfpulvinus2Stage = Shelfpulvinus2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfpulvinus2Mark = Shelfpulvinus2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfpulvinus2Stats = Shelfpulvinus2Stats.Empty
        private set

    /** 当前垫数；null 表示未设垫数（Empty）。 */
    private var cushions: Int? = null

    /** 当前床宽（已钳制）。 */
    private var bedMm: Int = 0

    /** 是否已设垫数（判据⑥ Empty 口径）。 */
    private var cushionsSet: Boolean = false

    /** 床宽是否已设过；用于压扁判定守卫与同值幂等区分。 */
    private var bedSet: Boolean = false

    /** 当前柔软感（快照回读）。 */
    private var pillow: Float = 0f

    /** 上一条原始垫数；用于判据⑤幂等比对。 */
    private var rawCushions: Int? = null

    /** 上一条原始床宽；用于判据⑤幂等比对。 */
    private var rawBed: Int? = null

    /** 降级置位：发生过 clamped / flattened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfpulvinus2Event): Pulvinus2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfpulvinus2Event.SetCushions -> onSetCushions(event.n)
            is Shelfpulvinus2Event.SetBed -> onSetBed(event.mm)
            Shelfpulvinus2Event.Reset -> onReset()
        }
    }

    private fun onSetCushions(n: Int): Pulvinus2State {
        if (stage == Shelfpulvinus2Stage.Failed) {
            return reject()
        }

        // 判据⑤：连续同垫数同床宽幂等，早退不改状态，避免重复累计压扁 / 钳制计数。
        val idempotent = rawCushions != null && rawCushions == n && rawBed != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfpulvinus2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = n < CUSH_MIN || n > CUSH_MAX
        cushions = n.coerceIn(CUSH_MIN, CUSH_MAX)
        rawCushions = n
        cushionsSet = true

        recomputePillow()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfpulvinus2Mark.CLAMPED
            }
            flattenedOf() -> {
                degraded = true
                stats = stats.copy(flattenedCount = stats.flattenedCount + 1)
                lastMark = Shelfpulvinus2Mark.FLATTENED
            }
            else -> lastMark = Shelfpulvinus2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBed(mm: Int): Pulvinus2State {
        if (stage == Shelfpulvinus2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设垫数时床宽上报被拒，快照保持 Empty。
        if (!cushionsSet) {
            return reject()
        }

        // 判据⑤：连续同床宽同垫数幂等，早退不改状态。
        val idempotent = rawBed != null && rawBed == mm && rawCushions != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfpulvinus2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = mm < BED_MIN || mm > BED_MAX
        bedMm = mm.coerceIn(BED_MIN, BED_MAX)
        rawBed = mm
        bedSet = true

        recomputePillow()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfpulvinus2Mark.CLAMPED
            }
            flattenedOf() -> {
                degraded = true
                stats = stats.copy(flattenedCount = stats.flattenedCount + 1)
                lastMark = Shelfpulvinus2Mark.FLATTENED
            }
            else -> lastMark = Shelfpulvinus2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Pulvinus2State {
        cushions = null
        bedMm = 0
        cushionsSet = false
        bedSet = false
        pillow = 0f
        rawCushions = null
        rawBed = null
        degraded = false
        reason = null
        stage = Shelfpulvinus2Stage.Empty
        lastMark = Shelfpulvinus2Mark.PLAIN
        return publish()
    }

    /** 判据③：柔软感 = min(1, 垫数/8×0.5 + 床宽/320×0.5)，再钳到 [0, 1]。 */
    private fun recomputePillow() {
        if (!bedSet) {
            pillow = 0f
            return
        }
        val cushPart = (cushions ?: 0).toFloat() / CUSH_NORM * WEIGHT_CUSH
        val bedPart = bedMm.toFloat() / BED_NORM * WEIGHT_BED
        pillow = minOf(1f, cushPart + bedPart).coerceIn(0f, 1f)
    }

    /** 判据④：床宽严格小于 100；床宽未设前守卫回读 false，避免拿默认下限误判。 */
    private fun flattenedOf(): Boolean = bedSet && bedMm < FLATTENED_BELOW

    private fun refreshStage() {
        if (stage == Shelfpulvinus2Stage.Failed) {
            return
        }
        stage = when {
            !cushionsSet -> Shelfpulvinus2Stage.Empty
            degraded -> Shelfpulvinus2Stage.Degraded
            else -> Shelfpulvinus2Stage.Ready
        }
    }

    private fun reject(): Pulvinus2State {
        lastMark = Shelfpulvinus2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = Shelfpulvinus2Stage.Failed
        lastMark = Shelfpulvinus2Mark.INVALID
    }

    private fun publish(): Pulvinus2State {
        val spec = Pulvinus2Spec(cushions = cushions ?: 0, bedMm = bedMm)
        state = Pulvinus2State(spec = spec, pillow = pillow, flattened = flattenedOf())
        return state
    }
}
