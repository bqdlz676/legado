package io.legado.app.core.host.inksapgreen2

/**
 * 汁绿状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，叶汁 / 明矾钳制、通透度折算与发黄判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机，非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① juiceParts 钳到 [0, 18]，越界计 clamped。
 * - ② alumRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ freshness = min(1, 叶汁/18×0.65 + (1-明矾)×0.35)，钳到 [0,1]。
 * - ④ alumRatio > 0.6 时 yellowing = true，计 yellowing。
 * - ⑤ 同一 (juiceParts, alumRatio) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / yellowing）/ Empty（未设叶汁）/ Failed。
 */
class Inksapgreen2Host {

    private companion object {
        /** 叶汁份下限（判据①）。 */
        const val JUICE_MIN = 0

        /** 叶汁份上限（判据①）。 */
        const val JUICE_MAX = 18

        /** 明矾占比下限（判据②）。 */
        const val ALUM_MIN = 0f

        /** 明矾占比上限（判据②）。 */
        const val ALUM_MAX = 1f

        /** 叶汁项权重（判据③）。 */
        const val JUICE_WEIGHT = 0.65f

        /** 明矾项权重（判据③）。 */
        const val ALUM_WEIGHT = 0.35f

        /** 通透度归一上限（判据③）。 */
        const val FRESHNESS_MAX = 1f

        /** 发黄闸门：明矾占比严格大于此值即发黄（判据④）。 */
        const val YELLOWING_GATE = 0.6f
    }

    /** 当前汁绿快照（不可变，外部只读）。 */
    var state: Inksapgreen2State = Inksapgreen2State(
        spec = Inksapgreen2Spec(juiceParts = 0, alumRatio = 0f),
        freshness = 0f,
        yellowing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inksapgreen2Stage = Inksapgreen2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inksapgreen2Mark = Inksapgreen2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inksapgreen2Stats = Inksapgreen2Stats.Empty
        private set

    /** 叶汁是否已设置；未设置落 Empty（判据⑥）。 */
    private var juiceSet: Boolean = false

    /** 当前归一后的叶汁份。 */
    private var juice: Int = 0

    /** 当前归一后的明矾占比。 */
    private var alum: Float = 0f

    /** 明矾是否已设置；未设置前不触发明矾项折算（边界守卫）。 */
    private var alumSet: Boolean = false

    /** 当前通透度。 */
    private var freshness: Float = 0f

    /** 当前是否发黄。 */
    private var yellowing: Boolean = false

    /** 降级置位：发生过 clamped / yellowing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inksapgreen2Event): Inksapgreen2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inksapgreen2Event.SetJuice -> onSetJuice(event.n)
            is Inksapgreen2Event.SetAlum -> onSetAlum(event.v)
            Inksapgreen2Event.Reset -> onReset()
        }
    }

    private fun onSetJuice(n: Int): Inksapgreen2State {
        if (stage == Inksapgreen2Stage.Failed) {
            return reject()
        }
        val clamped = n < JUICE_MIN || n > JUICE_MAX
        val juiceClamped = n.coerceIn(JUICE_MIN, JUICE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (juiceSet && juice == juiceClamped && alum == this.alum) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inksapgreen2Mark.IDEMPOTENT
            return publish()
        }
        juice = juiceClamped
        juiceSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (yellowing) {
            degraded = true
            stats = stats.copy(yellowingCount = stats.yellowingCount + 1)
        }
        lastMark = when {
            clamped -> Inksapgreen2Mark.CLAMPED
            yellowing -> Inksapgreen2Mark.YELLOWING
            else -> Inksapgreen2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlum(v: Float): Inksapgreen2State {
        if (stage == Inksapgreen2Stage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (!v.isFinite()) {
            fail("明矾占比含非有限浮点：$v")
            return state
        }
        // 判据⑥：未设叶汁时明矾动作被拒，快照保持空态。
        if (!juiceSet) {
            return reject()
        }
        val clamped = v < ALUM_MIN || v > ALUM_MAX
        val alumClamped = v.coerceIn(ALUM_MIN, ALUM_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (alumSet && alum == alumClamped && juice == this.juice) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inksapgreen2Mark.IDEMPOTENT
            return publish()
        }
        alum = alumClamped
        alumSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (yellowing) {
            degraded = true
            stats = stats.copy(yellowingCount = stats.yellowingCount + 1)
        }
        lastMark = when {
            clamped -> Inksapgreen2Mark.CLAMPED
            yellowing -> Inksapgreen2Mark.YELLOWING
            else -> Inksapgreen2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 通透度 = 叶汁/18×0.65 + (1-明矾)×0.35，钳到 [0,1]；发黄 = 明矾 > 0.6（判据③④）。 */
    private fun recompute() {
        val alumTerm = if (alumSet) {
            (1f - alum) * ALUM_WEIGHT
        } else {
            0f
        }
        val raw = juice.toFloat() / JUICE_MAX * JUICE_WEIGHT + alumTerm
        freshness = raw.coerceIn(0f, FRESHNESS_MAX)
        yellowing = alumSet && alum > YELLOWING_GATE
    }

    private fun onReset(): Inksapgreen2State {
        juiceSet = false
        juice = 0
        alum = 0f
        alumSet = false
        freshness = 0f
        yellowing = false
        degraded = false
        stage = Inksapgreen2Stage.Empty
        reason = null
        lastMark = Inksapgreen2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inksapgreen2Stage.Failed) {
            return
        }
        stage = when {
            !juiceSet -> Inksapgreen2Stage.Empty
            degraded -> Inksapgreen2Stage.Degraded
            else -> Inksapgreen2Stage.Ready
        }
    }

    private fun reject(): Inksapgreen2State {
        lastMark = Inksapgreen2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inksapgreen2Stage.Failed
        lastMark = Inksapgreen2Mark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): Inksapgreen2State {
        state = Inksapgreen2State(
            spec = Inksapgreen2Spec(juiceParts = juice, alumRatio = alum),
            freshness = freshness,
            yellowing = yellowing,
        )
        return state
    }
}
