package io.legado.app.core.host.readingalipterion

import io.legado.app.core.host.readingalipterion.AlipterionSpec
import io.legado.app.core.host.readingalipterion.AlipterionState
import io.legado.app.core.host.readingalipterion.ReadingalipterionEvent
import io.legado.app.core.host.readingalipterion.ReadingalipterionMark
import io.legado.app.core.host.readingalipterion.ReadingalipterionStage
import io.legado.app.core.host.readingalipterion.ReadingalipterionStats

/**
 * 油浴室状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，油膏 / 室温钳制、舒展度折算与黏滞判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① unguentG 钳到 [0, 200]，越界计 clamped。
 * - ② roomTempC 钳到 [10, 40]，越界计 clamped。
 * - ③ ease = min(1, 油膏/200×0.5 + (室温−10)/30×0.5)，钳到 [0,1]。
 * - ④ 室温 > 32 时 sticky = true，计 sticky。
 * - ⑤ 同一 (油膏, 室温) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / sticky）/ Empty（未设油膏量）/ Failed。
 */
class ReadingalipterionHost {

    private companion object {
        /** 油膏下限 g（判据①）。 */
        const val UNGUENT_MIN = 0

        /** 油膏上限 g（判据①）。 */
        const val UNGUENT_MAX = 200

        /** 室温下限 ℃（判据②）。 */
        const val TEMP_MIN = 10

        /** 室温上限 ℃（判据②）。 */
        const val TEMP_MAX = 40

        /** 室温归一跨度 ℃（判据③）。 */
        const val TEMP_SPAN = 30

        /** 油膏项权重（判据③）。 */
        const val UNGUENT_WEIGHT = 0.5f

        /** 室温项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.5f

        /** 舒展度归一上限（判据③）。 */
        const val EASE_MAX = 1f

        /** 黏滞闸门：室温严格大于该值判 sticky（判据④）。 */
        const val STICKY_ABOVE = 32
    }

    /** 当前油浴室快照（不可变，外部只读）。 */
    var state: AlipterionState = AlipterionState(
        spec = AlipterionSpec(unguentG = 0, roomTempC = 0),
        ease = 0f,
        sticky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingalipterionStage = ReadingalipterionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingalipterionMark = ReadingalipterionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingalipterionStats = ReadingalipterionStats.Empty
        private set

    /** 油膏是否已设置；未设置落 Empty（判据⑥）。 */
    private var unguentSet: Boolean = false

    /** 当前归一后的油膏量（g）。 */
    private var unguent: Int = 0

    /** 当前归一后的室温（℃）。 */
    private var temp: Int = 0

    /** 室温是否已设置；未设置前不触发黏滞判定（边界守卫）。 */
    private var tempSet: Boolean = false

    /** 当前舒展度。 */
    private var ease: Float = 0f

    /** 当前是否黏滞。 */
    private var sticky: Boolean = false

    /** 降级置位：发生过 clamped / sticky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingalipterionEvent): AlipterionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingalipterionEvent.SetUnguent -> onSetUnguent(event.g)
            is ReadingalipterionEvent.SetTemp -> onSetTemp(event.c)
            ReadingalipterionEvent.Reset -> onReset()
        }
    }

    private fun onSetUnguent(g: Int): AlipterionState {
        if (stage == ReadingalipterionStage.Failed) {
            return reject()
        }
        val clamped = g < UNGUENT_MIN || g > UNGUENT_MAX
        val unguentClamped = g.coerceIn(UNGUENT_MIN, UNGUENT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (unguentSet && unguent == unguentClamped && temp == this.temp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingalipterionMark.IDEMPOTENT
            return publish()
        }
        unguent = unguentClamped
        unguentSet = true
        val wasSticky = sticky
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (!wasSticky && sticky) {
            degraded = true
            stats = stats.copy(stickyCount = stats.stickyCount + 1)
        }
        lastMark = when {
            clamped -> ReadingalipterionMark.CLAMPED
            sticky -> ReadingalipterionMark.STICKY
            else -> ReadingalipterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(c: Int): AlipterionState {
        if (stage == ReadingalipterionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设油膏量时室温动作被拒，快照保持空态。
        if (!unguentSet) {
            return reject()
        }
        val clamped = c < TEMP_MIN || c > TEMP_MAX
        val tempClamped = c.coerceIn(TEMP_MIN, TEMP_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (tempSet && temp == tempClamped && unguent == this.unguent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingalipterionMark.IDEMPOTENT
            return publish()
        }
        temp = tempClamped
        tempSet = true
        val wasSticky = sticky
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (!wasSticky && sticky) {
            degraded = true
            stats = stats.copy(stickyCount = stats.stickyCount + 1)
        }
        lastMark = when {
            clamped -> ReadingalipterionMark.CLAMPED
            sticky -> ReadingalipterionMark.STICKY
            else -> ReadingalipterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 舒展度 = min(1, 油膏/200×0.5 + (室温−10)/30×0.5)，钳到 [0,1]；黏滞 = 室温 > 32（判据③④）。 */
    private fun recompute() {
        val unguentTerm = unguent.toFloat() / UNGUENT_MAX * UNGUENT_WEIGHT
        val tempTerm = if (tempSet) {
            (temp - TEMP_MIN).toFloat() / TEMP_SPAN * TEMP_WEIGHT
        } else {
            0f
        }
        ease = minOf(EASE_MAX, unguentTerm + tempTerm).coerceIn(0f, EASE_MAX)
        sticky = unguentSet && tempSet && temp > STICKY_ABOVE
    }

    private fun onReset(): AlipterionState {
        unguentSet = false
        unguent = 0
        temp = 0
        tempSet = false
        ease = 0f
        sticky = false
        degraded = false
        stage = ReadingalipterionStage.Empty
        reason = null
        lastMark = ReadingalipterionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingalipterionStage.Failed) {
            return
        }
        stage = when {
            !unguentSet -> ReadingalipterionStage.Empty
            degraded -> ReadingalipterionStage.Degraded
            else -> ReadingalipterionStage.Ready
        }
    }

    private fun reject(): AlipterionState {
        lastMark = ReadingalipterionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AlipterionState {
        state = AlipterionState(
            spec = AlipterionSpec(unguentG = unguent, roomTempC = temp),
            ease = ease,
            sticky = sticky,
        )
        return state
    }
}
