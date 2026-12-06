package io.legado.app.core.host.inkantimony

import io.legado.app.core.host.inkantimony.AntimonySpec
import io.legado.app.core.host.inkantimony.AntimonyState
import io.legado.app.core.host.inkantimony.InkantimonyEvent
import io.legado.app.core.host.inkantimony.InkantimonyMark
import io.legado.app.core.host.inkantimony.InkantimonyStage
import io.legado.app.core.host.inkantimony.InkantimonyStats

/**
 * 锑黄墨状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，覆盖度 / 析出公式与钳制回落规则收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① powderMicron 钳到 [1, 80]，越界计 clamped。
 * - ② fireTempC 钳到 [200, 1100]，越界计 clamped。
 * - ③ coverage = min(1, (80-细度)/79×0.5 + 温度/1100×0.5)，钳到 [0,1]。
 * - ④ fireTempC > 900℃ 时 exuded = true，计 exuded。
 * - ⑤ 同一 (powderMicron, fireTempC) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / exuded）/ Empty（未设矿粉）/ Failed。
 */
class InkantimonyHost {

    private companion object {
        /** 矿粉细度下限（微米，判据①）。 */
        const val POWDER_MIN = 1f

        /** 矿粉细度上限（微米，判据①）。 */
        const val POWDER_MAX = 80f

        /** 烧成温度下限（℃，判据②）。 */
        const val TEMP_MIN = 200

        /** 烧成温度上限（℃，判据②）。 */
        const val TEMP_MAX = 1100

        /** 覆盖度归一上限（判据③）。 */
        const val COVER_MAX = 1f

        /** 析出温度阈值（℃，判据④）。 */
        const val EXUDE_TEMP = 900
    }

    /** 当前锑墨快照（不可变，外部只读）。 */
    var state: AntimonyState = AntimonyState(
        spec = AntimonySpec(powderMicron = 0f, fireTempC = 0),
        coverage = 0f,
        exuded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkantimonyStage = InkantimonyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkantimonyMark = InkantimonyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkantimonyStats = InkantimonyStats.Empty
        private set

    /** 矿粉是否已设置；未设置落 Empty（判据⑥）。 */
    private var powderSet: Boolean = false

    /** 当前归一后的矿粉细度（微米）。 */
    private var powder: Float = 0f

    /** 当前归一后的烧成温度（℃）。 */
    private var fireTemp: Int = 0

    /** 当前金黄覆盖度。 */
    private var coverage: Float = 0f

    /** 当前是否析出。 */
    private var exuded: Boolean = false

    /** 降级置位：发生过 clamped / exuded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkantimonyEvent): AntimonyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkantimonyEvent.SetPowder -> onSetPowder(event.v)
            is InkantimonyEvent.SetTemp -> onSetTemp(event.t)
            InkantimonyEvent.Reset -> onReset()
        }
    }

    private fun onSetPowder(v: Float): AntimonyState {
        if (stage == InkantimonyStage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("矿粉细度含非有限浮点：$v")
            return state
        }
        val clamped = v < POWDER_MIN || v > POWDER_MAX
        val powderClamped = v.coerceIn(POWDER_MIN, POWDER_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (powderSet && powder == powderClamped && fireTemp == this.fireTemp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkantimonyMark.IDEMPOTENT
            return publish()
        }

        powder = powderClamped
        powderSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (exuded) {
            degraded = true
            stats = stats.copy(exudedCount = stats.exudedCount + 1)
        }
        lastMark = when {
            clamped -> InkantimonyMark.CLAMPED
            exuded -> InkantimonyMark.EXUDED
            else -> InkantimonyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Int): AntimonyState {
        if (stage == InkantimonyStage.Failed) {
            return reject()
        }
        // 判据⑥：未设矿粉时温度动作被拒，快照保持空态。
        if (!powderSet) {
            return reject()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        val tempClamped = t.coerceIn(TEMP_MIN, TEMP_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (powderSet && fireTemp == tempClamped && powder == this.powder) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkantimonyMark.IDEMPOTENT
            return publish()
        }

        fireTemp = tempClamped
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (exuded) {
            degraded = true
            stats = stats.copy(exudedCount = stats.exudedCount + 1)
        }
        lastMark = when {
            clamped -> InkantimonyMark.CLAMPED
            exuded -> InkantimonyMark.EXUDED
            else -> InkantimonyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 覆盖度 = (80-细度)/79×0.5 + 温度/1100×0.5，钳到 [0,1]；析出 = 温度 > 900（判据③④）。 */
    private fun recompute() {
        val raw = (POWDER_MAX - powder) / 79f * 0.5f + fireTemp.toFloat() / 1100f * 0.5f
        coverage = raw.coerceIn(0f, COVER_MAX)
        exuded = fireTemp > EXUDE_TEMP
    }

    private fun onReset(): AntimonyState {
        powderSet = false
        powder = 0f
        fireTemp = 0
        coverage = 0f
        exuded = false
        degraded = false
        stage = InkantimonyStage.Empty
        reason = null
        lastMark = InkantimonyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkantimonyStage.Failed) {
            return
        }
        stage = when {
            !powderSet -> InkantimonyStage.Empty
            degraded -> InkantimonyStage.Degraded
            else -> InkantimonyStage.Ready
        }
    }

    private fun reject(): AntimonyState {
        lastMark = InkantimonyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkantimonyStage.Failed
        lastMark = InkantimonyMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): AntimonyState {
        state = AntimonyState(
            spec = AntimonySpec(powderMicron = powder, fireTempC = fireTemp),
            coverage = coverage,
            exuded = exuded,
        )
        return state
    }
}
