package io.legado.app.core.host.shelfarchivolt

import io.legado.app.core.host.shelfarchivolt.ArchivoltSpec
import io.legado.app.core.host.shelfarchivolt.ArchivoltState
import io.legado.app.core.host.shelfarchivolt.ShelfarchivoltEvent
import io.legado.app.core.host.shelfarchivolt.ShelfarchivoltMark
import io.legado.app.core.host.shelfarchivolt.ShelfarchivoltStage
import io.legado.app.core.host.shelfarchivolt.ShelfarchivoltStats
import kotlin.math.min

/**
 * 拱缘线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，道数 / 拱心角钳制、
 * 层次折算与塌陷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandCount 钳到 [1, 8]，越界计 clamped。
 * - ② springAngleDeg 钳到 [0, 180]，越界计 clamped。
 * - ③ layering = min(1, 道/8×0.5 + 角/180×0.5)，钳到 [0, 1]。
 * - ④ springAngleDeg < 20 时 sunken=true，计 sunken。
 * - ⑤ 同道同角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sunken）/ Empty（未设道数）/ Failed。
 */
class ShelfarchivoltHost {

    private companion object {
        /** 线脚道数下限（判据①）。 */
        const val BAND_MIN = 1

        /** 线脚道数上限（判据①）。 */
        const val BAND_MAX = 8

        /** 道数折算基准：8 道时道数项为 1（判据③）。 */
        const val BAND_NORM = 8f

        /** 道数项权重（判据③）。 */
        const val BAND_WEIGHT = 0.5f

        /** 拱心角下限（判据②）。 */
        const val ANGLE_MIN = 0

        /** 拱心角上限（判据②）。 */
        const val ANGLE_MAX = 180

        /** 拱心角折算基准：180 度时角度项为 1（判据③）。 */
        const val ANGLE_NORM = 180f

        /** 角度项权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.5f

        /** 层次归一下限（判据③）。 */
        const val LAYERING_MIN = 0f

        /** 层次归一上限（判据③）。 */
        const val LAYERING_MAX = 1f

        /** 塌陷闸门：拱心角严格小于 20 度才判塌陷（判据④）。 */
        const val SUNKEN_GATE = 20
    }

    /** 当前拱缘线快照（不可变，外部只读）。 */
    var state: ArchivoltState = ArchivoltState(
        spec = ArchivoltSpec(bandCount = BAND_MIN, springAngleDeg = ANGLE_MIN),
        layering = 0f,
        sunken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfarchivoltStage = ShelfarchivoltStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfarchivoltMark = ShelfarchivoltMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfarchivoltStats = ShelfarchivoltStats.Empty
        private set

    /** 当前线脚道数（已钳制）。 */
    private var bands: Int = BAND_MIN

    /** 当前拱心角（已钳制）。 */
    private var angle: Int = ANGLE_MIN

    /** 是否已设道数（判据⑥ Empty 口径）。 */
    private var bandsKnown: Boolean = false

    /** 是否已设拱心角；未设前不触发塌陷标记，避免空数据误报。 */
    private var angleKnown: Boolean = false

    /** 当前塌陷标记（快照回读）。 */
    private var sunken: Boolean = false

    /** 当前层次感（快照回读）。 */
    private var layering: Float = 0f

    /** 上一条原始道数；用于判据⑤幂等比对。 */
    private var rawBands: Int? = null

    /** 上一条原始拱心角；用于判据⑤幂等比对。 */
    private var rawAngle: Int? = null

    /** 降级置位：发生过 clamped / sunken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfarchivoltEvent): ArchivoltState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfarchivoltEvent.SetBands -> onSetBands(event.n)
            is ShelfarchivoltEvent.SetAngle -> onSetAngle(event.n)
            ShelfarchivoltEvent.Reset -> onReset()
        }
    }

    private fun onSetBands(n: Int): ArchivoltState {
        if (stage == ShelfarchivoltStage.Failed) {
            return reject()
        }
        bandsKnown = true

        // 判据⑤：连续同道同角幂等，早退不改状态，避免重复累加塌陷 / 钳制计数。
        val idempotent = rawBands != null && rawBands == n && rawAngle != null && rawAngle == angle
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarchivoltMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAND_MIN || n > BAND_MAX
        bands = n.coerceIn(BAND_MIN, BAND_MAX)
        rawBands = n
        rawAngle = angle

        recomputeLayering()
        // 塌陷由拱心角闸门判定；道数事件只回读快照标记，不重复累计塌陷计数，避免同态双计。
        sunken = bandsKnown && angle < SUNKEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfarchivoltMark.CLAMPED
        } else {
            lastMark = ShelfarchivoltMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAngle(n: Int): ArchivoltState {
        if (stage == ShelfarchivoltStage.Failed) {
            return reject()
        }
        // 判据⑥：未设道数时拱心角上报被拒，快照保持 Empty。
        if (!bandsKnown) {
            return reject()
        }
        angleKnown = true

        // 判据⑤：连续同角同道幂等，早退不改状态。
        val idempotent = rawBands != null && rawAngle != null && rawAngle == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarchivoltMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < ANGLE_MIN || n > ANGLE_MAX
        angle = n.coerceIn(ANGLE_MIN, ANGLE_MAX)
        rawAngle = n

        recomputeLayering()
        sunken = angle < SUNKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfarchivoltMark.CLAMPED
            }
            sunken -> {
                degraded = true
                stats = stats.copy(sunkenCount = stats.sunkenCount + 1)
                lastMark = ShelfarchivoltMark.SUNKEN
            }
            else -> lastMark = ShelfarchivoltMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：层次 = min(1, 道/8×0.5 + 角/180×0.5)，再钳到 [0, 1]。 */
    private fun recomputeLayering() {
        val bandPart = bands.toFloat() / BAND_NORM * BAND_WEIGHT
        val anglePart = angle.toFloat() / ANGLE_NORM * ANGLE_WEIGHT
        val rawLayering = bandPart + anglePart
        layering = min(LAYERING_MAX, rawLayering.coerceIn(LAYERING_MIN, LAYERING_MAX))
    }

    private fun onReset(): ArchivoltState {
        bands = BAND_MIN
        angle = ANGLE_MIN
        bandsKnown = false
        angleKnown = false
        sunken = false
        layering = 0f
        rawBands = null
        rawAngle = null
        degraded = false
        stage = ShelfarchivoltStage.Empty
        reason = null
        lastMark = ShelfarchivoltMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfarchivoltStage.Failed) {
            return
        }
        stage = when {
            !bandsKnown -> ShelfarchivoltStage.Empty
            degraded -> ShelfarchivoltStage.Degraded
            else -> ShelfarchivoltStage.Ready
        }
    }

    private fun reject(): ArchivoltState {
        lastMark = ShelfarchivoltMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ShelfarchivoltStage.Failed
        lastMark = ShelfarchivoltMark.INVALID
    }

    private fun publish(): ArchivoltState {
        state = ArchivoltState(
            spec = ArchivoltSpec(bandCount = bands, springAngleDeg = angle),
            layering = layering,
            sunken = sunken,
        )
        return state
    }
}
