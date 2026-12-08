package io.legado.app.core.host.readingplatea

import io.legado.app.core.host.readingplatea.PlateaSpec
import io.legado.app.core.host.readingplatea.PlateaState
import io.legado.app.core.host.readingplatea.ReadingPlateaStats
import io.legado.app.core.host.readingplatea.ReadingplateaEvent
import io.legado.app.core.host.readingplatea.ReadingplateaMark
import io.legado.app.core.host.readingplatea.ReadingplateaStage

/**
 * 观众席前平场状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，场宽 / 起坡钳制与下沉判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① widthMm 钳到 [800, 6000]，越界计 clamped。
 * - ② riseMm 钳到 [0, 400]，越界计 clamped。
 * - ③ expanse = min(1, 场宽/6000×0.55 + 起坡/400×0.45)，钳到 [0,1]。
 * - ④ riseMm < 30 时 sunken=true，计 sunken（30 不判）；下沉判定需两维齐套，
 *   且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同一 (widthMm, riseMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / sunken）/ Empty（未设场宽）/ Failed。
 * - ⑦ 未设场宽时起坡动作被拒，计 rejected。
 */
class ReadingPlateaHost {

    private companion object {
        /** 场宽下限 mm（判据①）。 */
        const val WIDTH_MIN = 800

        /** 场宽上限 mm（判据①）。 */
        const val WIDTH_MAX = 6000

        /** 起坡下限 mm（判据②）。 */
        const val RISE_MIN = 0

        /** 起坡上限 mm（判据②）。 */
        const val RISE_MAX = 400

        /** 下沉阈值：起坡严格小于此值判 sunken（判据④）。 */
        const val SUNKEN_BELOW = 30

        /** 场宽折合开阔度权重（判据③）。 */
        const val WEIGHT_WIDTH = 0.55f

        /** 起坡折合开阔度权重（判据③）。 */
        const val WEIGHT_RISE = 0.45f

        /** 场宽归一满量程 mm（判据③）。 */
        const val WIDTH_FULL = 6000f

        /** 起坡归一满量程 mm（判据③）。 */
        const val RISE_FULL = 400f
    }

    /** 当前平场快照（不可变，外部只读）；未设场宽时规格为下限值。 */
    var state: PlateaState = PlateaState(
        spec = PlateaSpec(widthMm = WIDTH_MIN, riseMm = RISE_MIN),
        expanse = 0f,
        sunken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingplateaStage = ReadingplateaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingplateaMark = ReadingplateaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingPlateaStats = ReadingPlateaStats.Empty
        private set

    /** 场宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var widthSet: Boolean = false

    /** 起坡是否已上报；下沉判定需两维齐套（判据④）。 */
    private var riseSet: Boolean = false

    /** 当前归一后的场宽 mm。 */
    private var width: Int = WIDTH_MIN

    /** 当前归一后的起坡 mm。 */
    private var rise: Int = RISE_MIN

    /** 当前开阔度。 */
    private var expanse: Float = 0f

    /** 当前是否下沉。 */
    private var sunken: Boolean = false

    /** 降级置位：发生过 clamped / sunken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingplateaEvent): PlateaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingplateaEvent.SetWidth -> onSetWidth(event.mm)
            is ReadingplateaEvent.SetRise -> onSetRise(event.mm)
            ReadingplateaEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(mm: Int): PlateaState {
        if (stage == ReadingplateaStage.Failed) {
            return reject()
        }
        val clamped = mm < WIDTH_MIN || mm > WIDTH_MAX
        val widthClamped = mm.coerceIn(WIDTH_MIN, WIDTH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (widthSet && widthClamped == width && rise == this.rise) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingplateaMark.IDEMPOTENT
            return publish()
        }

        width = widthClamped
        widthSet = true

        // 判据④：次维未上报时不据默认零值判下沉；齐套后按 false→true 跃迁落账一次。
        val wasSunken = sunken
        val sunkenNow = riseSet && rise < SUNKEN_BELOW
        sunken = sunkenNow
        recompute()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sunkenNow) {
            degraded = true
            if (!wasSunken) {
                stats = stats.copy(sunkenCount = stats.sunkenCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingplateaMark.CLAMPED
            sunkenNow -> ReadingplateaMark.SUNKEN
            else -> ReadingplateaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRise(mm: Int): PlateaState {
        if (stage == ReadingplateaStage.Failed) {
            return reject()
        }
        // 判据⑦：未设场宽时起坡动作被拒，快照保持空态。
        if (!widthSet) {
            return reject()
        }

        val clamped = mm < RISE_MIN || mm > RISE_MAX
        val riseClamped = mm.coerceIn(RISE_MIN, RISE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (widthSet && riseSet && riseClamped == rise && width == this.width) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingplateaMark.IDEMPOTENT
            return publish()
        }

        rise = riseClamped
        riseSet = true

        val wasSunken = sunken
        val sunkenNow = rise < SUNKEN_BELOW
        sunken = sunkenNow
        recompute()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sunkenNow) {
            degraded = true
            if (!wasSunken) {
                stats = stats.copy(sunkenCount = stats.sunkenCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingplateaMark.CLAMPED
            sunkenNow -> ReadingplateaMark.SUNKEN
            else -> ReadingplateaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 开阔度 = 场宽/6000×0.55 + 起坡/400×0.45，钳到 [0,1]；下沉 = 起坡 < 30（判据③④）。 */
    private fun recompute() {
        val widthPart = width.toFloat() / WIDTH_FULL * WEIGHT_WIDTH
        val risePart = rise.toFloat() / RISE_FULL * WEIGHT_RISE
        expanse = minOf(1f, widthPart + risePart).coerceIn(0f, 1f)
    }

    private fun onReset(): PlateaState {
        widthSet = false
        riseSet = false
        width = WIDTH_MIN
        rise = RISE_MIN
        expanse = 0f
        sunken = false
        degraded = false
        stage = ReadingplateaStage.Empty
        reason = null
        lastMark = ReadingplateaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingplateaStage.Failed) {
            return
        }
        stage = when {
            !widthSet -> ReadingplateaStage.Empty
            degraded -> ReadingplateaStage.Degraded
            else -> ReadingplateaStage.Ready
        }
    }

    private fun reject(): PlateaState {
        lastMark = ReadingplateaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PlateaState {
        // 空态派生量回零：未设场宽时不按钳制下限默认值重算开阔度。
        val currentExpanse = if (widthSet) expanse else 0f
        state = PlateaState(
            spec = PlateaSpec(widthMm = width, riseMm = rise),
            expanse = currentExpanse,
            sunken = widthSet && sunken,
        )
        return state
    }
}
