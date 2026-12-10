package io.legado.app.core.host.shelfsima2

/**
 * 反曲线状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，起翘 / 出挑钳制、柔和度折算与生硬判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① liftMm 钳到 [0, 90]，越界计 clamped。
 * - ② overhangMm 钳到 [10, 260]，越界计 clamped。
 * - ③ softness = min(1, 起翘/90×0.6 + 出挑/260×0.4)，钳到 [0,1]。
 * - ④ liftMm×4 < overhangMm 时 harsh = true，计 harsh。
 * - ⑤ 同一 (liftMm, overhangMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / harsh）/ Empty（未设起翘）/ Failed。
 */
class Shelfsima2Host {

    private companion object {
        /** 起翘下限 mm（判据①）。 */
        const val LIFT_MIN = 0

        /** 起翘上限 mm（判据①）。 */
        const val LIFT_MAX = 90

        /** 出挑下限 mm（判据②）。 */
        const val OVERHANG_MIN = 10

        /** 出挑上限 mm（判据②）。 */
        const val OVERHANG_MAX = 260

        /** 起翘项权重（判据③）。 */
        const val LIFT_WEIGHT = 0.6f

        /** 出挑项权重（判据③）。 */
        const val OVERHANG_WEIGHT = 0.4f

        /** 柔和度归一上限（判据③）。 */
        const val SOFTNESS_MAX = 1f

        /** 生硬倍率：起翘×该倍率 < 出挑长即生硬（判据④）。 */
        const val HARSH_RATIO = 4
    }

    /** 当前角线快照（不可变，外部只读）。 */
    var state: Shelfsima2State = Shelfsima2State(
        spec = Shelfsima2Spec(liftMm = 0, overhangMm = 0),
        softness = 0f,
        harsh = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfsima2Stage = Shelfsima2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfsima2Mark = Shelfsima2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfsima2Stats = Shelfsima2Stats.Empty
        private set

    /** 起翘是否已设置；未设置落 Empty（判据⑥）。 */
    private var liftSet: Boolean = false

    /** 当前归一后的起翘高（mm）。 */
    private var lift: Int = 0

    /** 当前归一后的出挑长（mm）。 */
    private var overhang: Int = 0

    /** 出挑是否已设置；未设置前不触发出挑项折算（边界守卫）。 */
    private var overhangSet: Boolean = false

    /** 当前柔和度。 */
    private var softness: Float = 0f

    /** 当前是否生硬。 */
    private var harsh: Boolean = false

    /** 降级置位：发生过 clamped / harsh 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧生硬状态：用于 false→true 边沿触发，避免同一条记录被两个 setter 重复计次。 */
    private var wasHarsh: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfsima2Event): Shelfsima2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfsima2Event.SetLift -> onSetLift(event.mm)
            is Shelfsima2Event.SetOverhang -> onSetOverhang(event.mm)
            Shelfsima2Event.Reset -> onReset()
        }
    }

    private fun onSetLift(mm: Int): Shelfsima2State {
        if (stage == Shelfsima2Stage.Failed) {
            return reject()
        }
        val clamped = mm < LIFT_MIN || mm > LIFT_MAX
        val liftClamped = mm.coerceIn(LIFT_MIN, LIFT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (liftSet && lift == liftClamped && overhang == this.overhang) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfsima2Mark.IDEMPOTENT
            return publish()
        }
        lift = liftClamped
        liftSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> Shelfsima2Mark.CLAMPED
            harsh -> Shelfsima2Mark.HARSH
            else -> Shelfsima2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOverhang(mm: Int): Shelfsima2State {
        if (stage == Shelfsima2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设起翘时出挑动作被拒，快照保持空态。
        if (!liftSet) {
            return reject()
        }
        val clamped = mm < OVERHANG_MIN || mm > OVERHANG_MAX
        val overhangClamped = mm.coerceIn(OVERHANG_MIN, OVERHANG_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (overhangSet && overhang == overhangClamped && lift == this.lift) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfsima2Mark.IDEMPOTENT
            return publish()
        }
        overhang = overhangClamped
        overhangSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> Shelfsima2Mark.CLAMPED
            harsh -> Shelfsima2Mark.HARSH
            else -> Shelfsima2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 柔和度 = 起翘/90×0.6 + 出挑/260×0.4，钳到 [0,1]；生硬 = 起翘×4 < 出挑（判据③④）。 */
    private fun recompute() {
        val overhangTerm = if (overhangSet) {
            overhang.toFloat() / OVERHANG_MAX * OVERHANG_WEIGHT
        } else {
            0f
        }
        val raw = lift.toFloat() / LIFT_MAX * LIFT_WEIGHT + overhangTerm
        softness = raw.coerceIn(0f, SOFTNESS_MAX)
        val nextHarsh = overhangSet && lift * HARSH_RATIO < overhang
        // 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。
        if (nextHarsh && !wasHarsh) {
            degraded = true
            stats = stats.copy(harshCount = stats.harshCount + 1)
        }
        wasHarsh = nextHarsh
        harsh = nextHarsh
    }

    private fun onReset(): Shelfsima2State {
        liftSet = false
        lift = 0
        overhang = 0
        overhangSet = false
        softness = 0f
        harsh = false
        wasHarsh = false
        degraded = false
        stage = Shelfsima2Stage.Empty
        reason = null
        lastMark = Shelfsima2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfsima2Stage.Failed) {
            return
        }
        stage = when {
            !liftSet -> Shelfsima2Stage.Empty
            degraded -> Shelfsima2Stage.Degraded
            else -> Shelfsima2Stage.Ready
        }
    }

    private fun reject(): Shelfsima2State {
        lastMark = Shelfsima2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Shelfsima2State {
        state = Shelfsima2State(
            spec = Shelfsima2Spec(liftMm = lift, overhangMm = overhang),
            softness = softness,
            harsh = harsh,
        )
        return state
    }
}
