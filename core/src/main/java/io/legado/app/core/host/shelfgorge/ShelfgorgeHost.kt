package io.legado.app.core.host.shelfgorge

/**
 * 槽口状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，槽宽 / 槽深钳制、牢固度折算与夹伤判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① slotWidthMm 钳到 [6, 80]，越界计 clamped。
 * - ② slotDepthMm 钳到 [3, 60]，越界计 clamped。
 * - ③ holding = min(1, 槽深/槽宽×1.4)，钳到 [0,1]。
 * - ④ slotWidthMm < 12 时 pinching = true，计 pinched。
 * - ⑤ 同一 (槽宽, 槽深) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / pinched）/ Empty（未设槽宽）/ Failed。
 */
class ShelfgorgeHost {

    private companion object {
        /** 槽宽下限 mm（判据①）。 */
        const val WIDTH_MIN = 6

        /** 槽宽上限 mm（判据①）。 */
        const val WIDTH_MAX = 80

        /** 槽深下限 mm（判据②）。 */
        const val DEPTH_MIN = 3

        /** 槽深上限 mm（判据②）。 */
        const val DEPTH_MAX = 60

        /** 夹伤闸门：槽宽严格小于此值即夹伤（判据④）。 */
        const val PINCH_BELOW = 12

        /** 槽深折合牢固度倍率（判据③）。 */
        const val HOLD_DEPTH_RATIO = 1.4f

        /** 牢固度归一上限（判据③）。 */
        const val HOLD_MAX = 1f
    }

    /** 当前槽口快照（不可变，外部只读）。 */
    var state: GorgeState = GorgeState(
        spec = GorgeSpec(slotWidthMm = 0, slotDepthMm = 0),
        holding = 0f,
        pinching = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfgorgeStage = ShelfgorgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfgorgeMark = ShelfgorgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfgorgeStats = ShelfgorgeStats.Empty
        private set

    /** 槽宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var widthSet: Boolean = false

    /** 当前归一后的槽宽（mm）。 */
    private var width: Int = 0

    /** 当前归一后的槽深（mm）。 */
    private var depth: Int = 0

    /** 槽深是否已设置；未设置前不触发牢固度折算（边界守卫）。 */
    private var depthSet: Boolean = false

    /** 当前卡卷牢固度。 */
    private var holding: Float = 0f

    /** 当前是否夹伤。 */
    private var pinching: Boolean = false

    /** 降级置位：发生过 clamped / pinched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GorgeEvent): GorgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GorgeEvent.SetWidth -> onSetWidth(event.mm)
            is GorgeEvent.SetDepth -> onSetDepth(event.mm)
            GorgeEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(mm: Int): GorgeState {
        if (stage == ShelfgorgeStage.Failed) {
            return reject()
        }
        val clamped = mm < WIDTH_MIN || mm > WIDTH_MAX
        val widthClamped = mm.coerceIn(WIDTH_MIN, WIDTH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (widthSet && width == widthClamped && depth == this.depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfgorgeMark.IDEMPOTENT
            return publish()
        }
        width = widthClamped
        widthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (pinching) {
            degraded = true
            stats = stats.copy(pinchedCount = stats.pinchedCount + 1)
        }
        lastMark = when {
            pinching -> ShelfgorgeMark.PINCHED
            clamped -> ShelfgorgeMark.CLAMPED
            else -> ShelfgorgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(mm: Int): GorgeState {
        if (stage == ShelfgorgeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设槽宽时槽深动作被拒，快照保持空态。
        if (!widthSet) {
            return reject()
        }
        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        val depthClamped = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (depthSet && depth == depthClamped && width == this.width) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfgorgeMark.IDEMPOTENT
            return publish()
        }
        depth = depthClamped
        depthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (pinching) {
            degraded = true
            stats = stats.copy(pinchedCount = stats.pinchedCount + 1)
        }
        lastMark = when {
            pinching -> ShelfgorgeMark.PINCHED
            clamped -> ShelfgorgeMark.CLAMPED
            else -> ShelfgorgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 牢固度 = min(1, 槽深/槽宽×1.4)；夹伤 = 槽宽 < 12（判据③④）。 */
    private fun recompute() {
        if (!widthSet) {
            holding = 0f
            pinching = false
            return
        }
        if (!depthSet) {
            holding = 0f
            pinching = width < PINCH_BELOW
            return
        }
        val raw = depth.toFloat() / width.toFloat() * HOLD_DEPTH_RATIO
        holding = minOf(1f, raw).coerceIn(0f, HOLD_MAX)
        pinching = width < PINCH_BELOW
    }

    private fun onReset(): GorgeState {
        widthSet = false
        width = 0
        depth = 0
        depthSet = false
        holding = 0f
        pinching = false
        degraded = false
        stage = ShelfgorgeStage.Empty
        reason = null
        lastMark = ShelfgorgeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfgorgeStage.Failed) {
            return
        }
        stage = when {
            !widthSet -> ShelfgorgeStage.Empty
            degraded -> ShelfgorgeStage.Degraded
            else -> ShelfgorgeStage.Ready
        }
    }

    private fun reject(): GorgeState {
        lastMark = ShelfgorgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): GorgeState {
        state = GorgeState(
            spec = GorgeSpec(slotWidthMm = width, slotDepthMm = depth),
            holding = holding,
            pinching = pinching,
        )
        return state
    }
}
