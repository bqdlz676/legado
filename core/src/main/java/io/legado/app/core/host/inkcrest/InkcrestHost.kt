package io.legado.app.core.host.inkcrest

import io.legado.app.core.host.inkcrest.CrestSpec
import io.legado.app.core.host.inkcrest.CrestState
import io.legado.app.core.host.inkcrest.InkcrestEvent
import io.legado.app.core.host.inkcrest.InkcrestMark
import io.legado.app.core.host.inkcrest.InkcrestStage
import io.legado.app.core.host.inkcrest.InkcrestStats

/**
 * 墨纹冠饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层级钳制与宽幅
 * 判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① level 钳到 [1, 4]，越界计 clamped。
 * - ② arcCount = level × 2 + 1，恒在 [3, 9]。
 * - ③ titleLength > 20 时 wide=true，计 wide。
 * - ④ titleLength ≤ 0 冠饰不绘制，计 rejected。
 * - ⑤ 连续相同 level 与 titleLength 重复事件幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / wide）/ Empty（未设标题）/ Failed。
 */
class InkcrestHost {

    private companion object {
        /** 层级下限（判据①）。 */
        const val LEVEL_MIN = 1

        /** 层级上限（判据①）。 */
        const val LEVEL_MAX = 4

        /** 宽幅标题字数阈值（判据③）。 */
        const val WIDE_THRESHOLD = 20
    }

    /** 当前冠饰快照（不可变，外部只读）；未设标题时字数为 0。 */
    var state: CrestState = CrestState(CrestSpec(level = LEVEL_MIN, titleLength = 0), arcCount = 3, wide = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcrestStage = InkcrestStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcrestMark = InkcrestMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcrestStats = InkcrestStats.Empty
        private set

    /** 当前层级（判据①②）。 */
    private var level: Int = LEVEL_MIN

    /** 当前标题字数；0 表示未设标题（判据④⑥）。 */
    private var titleLength: Int = 0

    /** 是否已设过标题；未设落 Empty（判据⑥）。 */
    private var hasTitle: Boolean = false

    /** 降级置位：发生过 clamped / wide 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcrestEvent): CrestState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcrestEvent.SetLevel -> onSetLevel(event.level)
            is InkcrestEvent.SetTitleLength -> onSetTitleLength(event.length)
            is InkcrestEvent.Reset -> onReset()
        }
    }

    private fun onSetLevel(n: Int): CrestState {
        if (stage == InkcrestStage.Failed) {
            return reject()
        }
        val clamped = n < LEVEL_MIN || n > LEVEL_MAX
        val nextLevel = n.coerceIn(LEVEL_MIN, LEVEL_MAX)
        // 判据⑤：层级与当前值完全相同，重复事件幂等不改状态。
        if (nextLevel == level && n == level) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcrestMark.IDEMPOTENT
            return publish()
        }
        level = nextLevel
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkcrestMark.CLAMPED
        } else {
            lastMark = InkcrestMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTitleLength(n: Int): CrestState {
        if (stage == InkcrestStage.Failed) {
            return reject()
        }
        // 判据④：字数 ≤ 0 不绘制，拒入不改写既有标题。
        if (n <= 0) {
            return reject()
        }
        // 判据⑤：字数与当前值完全相同，重复事件幂等不改状态。
        if (hasTitle && n == titleLength) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcrestMark.IDEMPOTENT
            return publish()
        }
        hasTitle = true
        titleLength = n
        val wide = n > WIDE_THRESHOLD
        if (wide) {
            degraded = true
            stats = stats.copy(wideCount = stats.wideCount + 1)
            lastMark = InkcrestMark.WIDE
        } else {
            lastMark = InkcrestMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CrestState {
        level = LEVEL_MIN
        titleLength = 0
        hasTitle = false
        degraded = false
        stage = InkcrestStage.Empty
        reason = null
        lastMark = InkcrestMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcrestStage.Failed) {
            return
        }
        stage = when {
            !hasTitle -> InkcrestStage.Empty
            degraded -> InkcrestStage.Degraded
            else -> InkcrestStage.Ready
        }
    }

    private fun reject(): CrestState {
        lastMark = InkcrestMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CrestState {
        val arcCount = level * 2 + 1
        state = CrestState(
            spec = CrestSpec(level = level, titleLength = titleLength),
            arcCount = arcCount,
            wide = titleLength > WIDE_THRESHOLD,
        )
        return state
    }
}
