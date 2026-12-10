package io.legado.app.core.host.inkshade

import io.legado.app.core.host.inkshade.InkshadeEvent
import io.legado.app.core.host.inkshade.InkshadeMark
import io.legado.app.core.host.inkshade.InkshadeStage
import io.legado.app.core.host.inkshade.InkshadeStats
import io.legado.app.core.host.inkshade.ShadeSpec
import io.legado.app.core.host.inkshade.ShadeState
import kotlin.math.min

/**
 * 墨阴状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，背光比 / 灰度钳制、
 * 阴翳深度折算与死黑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shadowAreaRatio 钳到 [0, 1]，越界计 clamped。
 * - ② inkGrayness 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, shadowAreaRatio × 0.6 + inkGrayness × 0.4)，钳到 [0, 1]。
 * - ④ inkGrayness > 0.92 时 deadBlack=true，计 deadBlack；死黑判定需灰度齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同比同灰度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / deadBlack）/ Empty（未设背光比）/ Failed。
 */
class InkshadeHost {

    private companion object {
        /** 背光比下限（判据①）。 */
        const val AREA_MIN = 0f

        /** 背光比上限（判据①）。 */
        const val AREA_MAX = 1f

        /** 灰度下限（判据②）。 */
        const val GRAY_MIN = 0f

        /** 灰度上限（判据②）。 */
        const val GRAY_MAX = 1f

        /** 背光比折算权重（判据③）。 */
        const val AREA_WEIGHT = 0.6f

        /** 灰度折算权重（判据③）。 */
        const val GRAY_WEIGHT = 0.4f

        /** 深度下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 深度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 死黑阈值：灰度严格大于该值判死黑（判据④）。 */
        const val DEAD_GATE = 0.92f
    }

    /** 当前墨阴快照（不可变，外部只读）。 */
    var state: ShadeState = ShadeState(
        spec = ShadeSpec(shadowAreaRatio = 0f, inkGrayness = 0f),
        depth = 0f,
        deadBlack = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkshadeStage = InkshadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkshadeMark = InkshadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkshadeStats = InkshadeStats.Empty
        private set

    /** 当前背光面比（已钳制）。 */
    private var shadowAreaRatio: Float = 0f

    /** 当前墨面灰度（已钳制）。 */
    private var inkGrayness: Float = 0f

    /** 是否已设背光比（判据⑥ Empty 口径）。 */
    private var areaKnown: Boolean = false

    /** 当前死黑标记（快照回读）。 */
    private var deadBlack: Boolean = false

    /** 当前阴翳深度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始背光比；用于判据⑤幂等比对。 */
    private var rawArea: Float? = null

    /** 上一条原始灰度；用于判据⑤幂等比对。 */
    private var rawGray: Float? = null

    /** 降级置位：发生过 clamped / deadBlack 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkshadeEvent): ShadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkshadeEvent.SetArea -> onSetArea(event.a)
            is InkshadeEvent.SetGrayness -> onSetGrayness(event.g)
            InkshadeEvent.Reset -> onReset()
        }
    }

    private fun onSetArea(a: Float): ShadeState {
        if (stage == InkshadeStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("背光比非有限值：$a")
            return state
        }
        areaKnown = true

        // 判据⑤：两维均已上报且同比同灰度才幂等；缺维重复事件不早退，再次计钳制。
        val idempotent = rawArea != null && rawGray != null && rawArea == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkshadeMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < AREA_MIN || a > AREA_MAX
        shadowAreaRatio = a.coerceIn(AREA_MIN, AREA_MAX)
        rawArea = a

        recomputeDepth()
        // 判据④：次维（灰度）未上报时不据默认零值判死黑；齐套后按 false→true 跃迁落账一次。
        val wasDeadBlack = deadBlack
        val deadBlackNow = rawGray != null && inkGrayness > DEAD_GATE
        deadBlack = deadBlackNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkshadeMark.CLAMPED
            }
            deadBlackNow -> {
                degraded = true
                if (!wasDeadBlack) {
                    stats = stats.copy(deadBlackCount = stats.deadBlackCount + 1)
                }
                lastMark = InkshadeMark.DEAD_BLACK
            }
            else -> lastMark = InkshadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGrayness(g: Float): ShadeState {
        if (stage == InkshadeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设背光比时灰度上报被拒，快照保持 Empty。
        if (!areaKnown) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("灰度非有限值：$g")
            return state
        }

        // 判据⑤：两维均已上报且同比同灰度才幂等；缺维重复事件不早退。
        val idempotent = rawArea != null && rawGray != null && rawGray == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkshadeMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GRAY_MIN || g > GRAY_MAX
        inkGrayness = g.coerceIn(GRAY_MIN, GRAY_MAX)
        rawGray = g

        recomputeDepth()
        val wasDeadBlack = deadBlack
        val deadBlackNow = inkGrayness > DEAD_GATE
        deadBlack = deadBlackNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkshadeMark.CLAMPED
            }
            deadBlackNow -> {
                degraded = true
                if (!wasDeadBlack) {
                    stats = stats.copy(deadBlackCount = stats.deadBlackCount + 1)
                }
                lastMark = InkshadeMark.DEAD_BLACK
            }
            else -> lastMark = InkshadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ShadeState {
        shadowAreaRatio = 0f
        inkGrayness = 0f
        areaKnown = false
        deadBlack = false
        depth = 0f
        rawArea = null
        rawGray = null
        degraded = false
        stage = InkshadeStage.Empty
        reason = null
        lastMark = InkshadeMark.PLAIN
        return publish()
    }

    /** 判据③：深度 = min(1, 背光比×0.6 + 灰度×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val areaPart = shadowAreaRatio * AREA_WEIGHT
        val grayPart = inkGrayness * GRAY_WEIGHT
        val rawValue = areaPart + grayPart
        depth = min(1f, rawValue).coerceIn(DEPTH_MIN, DEPTH_MAX)
    }

    private fun refreshStage() {
        if (stage == InkshadeStage.Failed) {
            return
        }
        stage = when {
            !areaKnown -> InkshadeStage.Empty
            degraded -> InkshadeStage.Degraded
            else -> InkshadeStage.Ready
        }
    }

    private fun reject(): ShadeState {
        lastMark = InkshadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkshadeStage.Failed
        lastMark = InkshadeMark.INVALID
    }

    private fun publish(): ShadeState {
        state = ShadeState(
            spec = ShadeSpec(shadowAreaRatio = shadowAreaRatio, inkGrayness = inkGrayness),
            depth = depth,
            deadBlack = deadBlack,
        )
        return state
    }
}
