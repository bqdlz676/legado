package io.legado.app.core.host.bleedspread

/**
 * 渗化状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨量 / 吸水性钳制、
 * 半径折算、整数面积近似与糊字判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，全程整数，除法除数先判零）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ink 钳到 [0, 1000]，越界计 clamped。
 * - ② absorbency 钳到 [0, 1000]，越界计 clamped。
 * - ③ radius = ink × absorbency / 40000（整数下取整）。
 * - ④ area = 半径 0 时为 0；否则 radius² × 314 / 100（整数平方近似 πr²）。
 * - ⑤ radius ≥ 10 判糊字，计 blurred。
 * - ⑥ Ready / Degraded（clamped / blurred）/ Empty（未设墨量）/ Failed。
 */
class BleedspreadHost {

    private companion object {
        /** 墨量下限（判据①）。 */
        const val INK_MIN = 0

        /** 墨量上限（判据①）。 */
        const val INK_MAX = 1000

        /** 吸水性下限（判据②）。 */
        const val ABS_MIN = 0

        /** 吸水性上限（判据②）。 */
        const val ABS_MAX = 1000

        /** 半径折算除数：墨量 × 吸水性后除以此值取整（判据③）。 */
        const val RADIUS_DIVISOR = 40_000

        /** 面积近似 π 的分子：314 代表 3.14（判据④）。 */
        const val AREA_PI_NUM = 314

        /** 面积近似 π 的分母（判据④）。 */
        const val AREA_PI_DEN = 100

        /** 糊字半径闸门：半径严格达到 10 即糊字（判据⑤）。 */
        const val BLUR_GATE = 10
    }

    /** 当前渗化快照（不可变，外部只读）。 */
    var state: SpreadState = SpreadState(
        spec = SpreadSpec(ink = INK_MIN, absorbency = ABS_MIN),
        radius = 0,
        area = 0,
        blurred = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpreadStage = SpreadStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpreadMark = SpreadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpreadStats = SpreadStats.Empty
        private set

    /** 当前墨量（已钳制）。 */
    private var ink: Int = INK_MIN

    /** 当前吸水性（已钳制）。 */
    private var absorbency: Int = ABS_MIN

    /** 是否已设墨量（判据⑥ Empty 口径）。 */
    private var inkKnown: Boolean = false

    /** 当前糊字标记（快照回读）。 */
    private var blurred: Boolean = false

    /** 上一帧糊字状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasBlurred: Boolean = false

    /** 当前半径（快照回读）。 */
    private var radius: Int = 0

    /** 当前面积（快照回读）。 */
    private var area: Int = 0

    /** 上一条原始墨量；用于判据⑤幂等比对。 */
    private var rawInk: Int? = null

    /** 上一条原始吸水性；用于判据⑤幂等比对。 */
    private var rawAbs: Int? = null

    /** 降级置位：发生过 clamped / blurred 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SpreadEvent): SpreadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SpreadEvent.SetInk -> onSetInk(event.ink)
            is SpreadEvent.SetAbsorbency -> onSetAbsorbency(event.absorbency)
            is SpreadEvent.Invalidate -> onInvalidate(event.reason)
            SpreadEvent.Reset -> onReset()
        }
    }

    private fun onSetInk(inkValue: Int): SpreadState {
        if (stage == SpreadStage.Failed) {
            return reject()
        }
        inkKnown = true

        // 判据⑤：连续同墨量同吸水性幂等，早退不改状态，避免重复累加糊字 / 钳制计数。
        val idempotent = rawInk != null && rawInk == inkValue && rawAbs != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = SpreadMark.IDEMPOTENT
            return publish()
        }

        val clamped = inkValue < INK_MIN || inkValue > INK_MAX
        ink = inkValue.coerceIn(INK_MIN, INK_MAX)
        rawInk = inkValue

        recomputeSpread()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SpreadMark.CLAMPED
        } else if (blurred) {
            lastMark = SpreadMark.BLURRED
        } else {
            lastMark = SpreadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAbsorbency(absValue: Int): SpreadState {
        if (stage == SpreadStage.Failed) {
            return reject()
        }
        // 判据⑥：未设墨量时吸水性上报被拒，快照保持 Empty。
        if (!inkKnown) {
            return reject()
        }

        val idempotent = rawInk != null && rawAbs != null && rawAbs == absValue
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = SpreadMark.IDEMPOTENT
            return publish()
        }

        val clamped = absValue < ABS_MIN || absValue > ABS_MAX
        absorbency = absValue.coerceIn(ABS_MIN, ABS_MAX)
        rawAbs = absValue

        recomputeSpread()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = SpreadMark.CLAMPED
            }
            blurred -> lastMark = SpreadMark.BLURRED
            else -> lastMark = SpreadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③④⑤：半径 = 墨量 × 吸水性 / 40000；面积 = 半径² × 314 / 100；半径达 10 糊字。 */
    private fun recomputeSpread() {
        radius = ink * absorbency / RADIUS_DIVISOR
        area = if (radius == 0) {
            0
        } else {
            radius * radius * AREA_PI_NUM / AREA_PI_DEN
        }
        val nextBlurred = radius >= BLUR_GATE
        // 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。
        if (nextBlurred && !wasBlurred) {
            degraded = true
            stats = stats.copy(blurredCount = stats.blurredCount + 1)
        }
        wasBlurred = nextBlurred
        blurred = nextBlurred
    }

    private fun onInvalidate(reasonText: String): SpreadState {
        reason = reasonText
        stage = SpreadStage.Failed
        lastMark = SpreadMark.INVALID
        return publish()
    }

    private fun onReset(): SpreadState {
        ink = INK_MIN
        absorbency = ABS_MIN
        inkKnown = false
        blurred = false
        wasBlurred = false
        radius = 0
        area = 0
        rawInk = null
        rawAbs = null
        degraded = false
        reason = ""
        stage = SpreadStage.Empty
        lastMark = SpreadMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == SpreadStage.Failed) {
            return
        }
        stage = when {
            !inkKnown -> SpreadStage.Empty
            degraded -> SpreadStage.Degraded
            else -> SpreadStage.Ready
        }
    }

    private fun reject(): SpreadState {
        lastMark = SpreadMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): SpreadState {
        state = SpreadState(
            spec = SpreadSpec(ink = ink, absorbency = absorbency),
            radius = radius,
            area = area,
            blurred = blurred,
        )
        return state
    }
}
