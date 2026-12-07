package io.legado.app.core.host.shelfcatillus

/**
 * 滚轴状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，轮径 / 轴径钳制、顺滑度折算与卡滞判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① rollerDiaMm 钳到 [10, 80]，越界计 clamped。
 * - ② axleMm 钳到 [2, 20]，越界计 clamped。
 * - ③ smoothness = min(1, 轮径/80×0.6 + 轴径/20×0.4)，钳到 [0,1]。
 * - ④ axleMm×6 < rollerDiaMm 时 jamming = true，计 jamming。
 * - ⑤ 同一 (轮径, 轴径) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / jamming）/ Empty（未设轮径）/ Failed。
 */
class ShelfcatillusHost {

    private companion object {
        /** 轮径下限 mm（判据①）。 */
        const val DIA_MIN = 10

        /** 轮径上限 mm（判据①）。 */
        const val DIA_MAX = 80

        /** 轴径下限 mm（判据②）。 */
        const val AXLE_MIN = 2

        /** 轴径上限 mm（判据②）。 */
        const val AXLE_MAX = 20

        /** 轮径折算分母 mm（判据③）。 */
        const val DIA_DIVISOR = 80f

        /** 轴径折算分母 mm（判据③）。 */
        const val AXLE_DIVISOR = 20f

        /** 轮径折合顺滑度权重（判据③）。 */
        const val WEIGHT_DIA = 0.6f

        /** 轴径折合顺滑度权重（判据③）。 */
        const val WEIGHT_AXLE = 0.4f

        /** 顺滑度归一上限（判据③）。 */
        const val SMOOTH_MAX = 1f

        /** 卡滞倍率：轴径×此值仍小于轮径即卡滞（判据④）。 */
        const val JAM_RATIO = 6
    }

    /** 当前滚轴快照（不可变，外部只读）。 */
    var state: CatillusState = CatillusState(
        spec = CatillusSpec(rollerDiaMm = 0, axleMm = 0),
        smoothness = 0f,
        jamming = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcatillusStage = ShelfcatillusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcatillusMark = ShelfcatillusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcatillusStats = ShelfcatillusStats.Empty
        private set

    /** 轮径是否已设置；未设置落 Empty（判据⑥）。 */
    private var diaSet: Boolean = false

    /** 当前归一后的轮径（mm）。 */
    private var dia: Int = 0

    /** 当前归一后的轴径（mm）。 */
    private var axle: Int = 0

    /** 轴径是否已设置；未设置前不触发顺滑度折算（边界守卫）。 */
    private var axleSet: Boolean = false

    /** 当前滚动顺滑度。 */
    private var smoothness: Float = 0f

    /** 当前是否卡滞。 */
    private var jamming: Boolean = false

    /** 降级置位：发生过 clamped / jamming 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CatillusEvent): CatillusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CatillusEvent.SetDia -> onSetDia(event.mm)
            is CatillusEvent.SetAxle -> onSetAxle(event.mm)
            CatillusEvent.Reset -> onReset()
        }
    }

    private fun onSetDia(mm: Int): CatillusState {
        if (stage == ShelfcatillusStage.Failed) {
            return reject()
        }
        val clamped = mm < DIA_MIN || mm > DIA_MAX
        val diaClamped = mm.coerceIn(DIA_MIN, DIA_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (diaSet && dia == diaClamped && axle == this.axle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcatillusMark.IDEMPOTENT
            return publish()
        }
        dia = diaClamped
        diaSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (jamming) {
            degraded = true
            stats = stats.copy(jammingCount = stats.jammingCount + 1)
        }
        lastMark = when {
            jamming -> ShelfcatillusMark.JAMMING
            clamped -> ShelfcatillusMark.CLAMPED
            else -> ShelfcatillusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAxle(mm: Int): CatillusState {
        if (stage == ShelfcatillusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设轮径时轴径动作被拒，快照保持空态。
        if (!diaSet) {
            return reject()
        }
        val clamped = mm < AXLE_MIN || mm > AXLE_MAX
        val axleClamped = mm.coerceIn(AXLE_MIN, AXLE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (axleSet && axle == axleClamped && dia == this.dia) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcatillusMark.IDEMPOTENT
            return publish()
        }
        axle = axleClamped
        axleSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (jamming) {
            degraded = true
            stats = stats.copy(jammingCount = stats.jammingCount + 1)
        }
        lastMark = when {
            jamming -> ShelfcatillusMark.JAMMING
            clamped -> ShelfcatillusMark.CLAMPED
            else -> ShelfcatillusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 顺滑度 = min(1, 轮径/80×0.6 + 轴径/20×0.4)；卡滞 = 轴径×6 < 轮径（判据③④）。 */
    private fun recompute() {
        if (!diaSet || !axleSet) {
            smoothness = 0f
            jamming = false
            return
        }
        val diaPart = dia.toFloat() / DIA_DIVISOR * WEIGHT_DIA
        val axlePart = axle.toFloat() / AXLE_DIVISOR * WEIGHT_AXLE
        val raw = diaPart + axlePart
        smoothness = minOf(1f, raw).coerceIn(0f, SMOOTH_MAX)
        jamming = axle * JAM_RATIO < dia
    }

    private fun onReset(): CatillusState {
        diaSet = false
        dia = 0
        axle = 0
        axleSet = false
        smoothness = 0f
        jamming = false
        degraded = false
        stage = ShelfcatillusStage.Empty
        reason = null
        lastMark = ShelfcatillusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcatillusStage.Failed) {
            return
        }
        stage = when {
            !diaSet -> ShelfcatillusStage.Empty
            degraded -> ShelfcatillusStage.Degraded
            else -> ShelfcatillusStage.Ready
        }
    }

    private fun reject(): CatillusState {
        lastMark = ShelfcatillusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CatillusState {
        state = CatillusState(
            spec = CatillusSpec(rollerDiaMm = dia, axleMm = axle),
            smoothness = smoothness,
            jamming = jamming,
        )
        return state
    }
}
