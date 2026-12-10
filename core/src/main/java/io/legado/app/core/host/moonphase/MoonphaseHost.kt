package io.legado.app.core.host.moonphase

import io.legado.app.core.host.moonphase.MoonSpec
import io.legado.app.core.host.moonphase.MoonState
import io.legado.app.core.host.moonphase.MoonphaseEvent
import io.legado.app.core.host.moonphase.MoonphaseRole
import io.legado.app.core.host.moonphase.MoonphaseStage
import io.legado.app.core.host.moonphase.MoonphaseStats

/**
 * 月相状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，月龄推算与盈亏判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，日期索引由事件携带，快照内不出现越界月龄。
 *
 * 迁移要点（对应派单判据）：
 * - ① dayIndex < 0 被拒，计 rejected。
 * - ② ageDays = dayIndex mod 29.53 取整，归一到 [0, 29]。
 * - ③ waxing = ageDays < 15。
 * - ④ 新月（0 / 29）visible=false 计 newMoon；满月（14 / 15）计 fullMoon，visible=true。
 * - ⑤ 同一 dayIndex 重复下发幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（newMoon / fullMoon）/ Empty（未设日）/ Failed。
 */
class MoonphaseHost {

    private companion object {
        /** 朔望月长度（天，判据②）。 */
        const val SYNODIC_MONTH = 29.53

        /** 月龄下限（判据②）。 */
        const val AGE_MIN = 0

        /** 月龄上限（判据②）。 */
        const val AGE_MAX = 29

        /** 盈亏分界：ageDays < 15 为盈（判据③）。 */
        const val WAXING_BELOW = 15

        /** 新月月龄集合（判据④）。 */
        val NEW_AGES = setOf(0, 29)

        /** 满月月龄集合（判据④）。 */
        val FULL_AGES = setOf(14, 15)
    }

    /** 当前月相快照（不可变，外部只读）。 */
    var state: MoonState = MoonState(
        spec = MoonSpec(0L),
        ageDays = 0,
        waxing = false,
        visible = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: MoonphaseStage = MoonphaseStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MoonphaseRole = MoonphaseRole.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MoonphaseStats = MoonphaseStats.Empty
        private set

    /** 当前日期索引；null 表示未设置（判据⑥ Empty 口径）。 */
    private var dayIndex: Long? = null

    /** 当前月龄、盈亏、可见度派生缓存。 */
    private var ageDays: Int = 0
    private var waxing: Boolean = false
    private var visible: Boolean = false

    /** 降级置位：发生过 newMoon / fullMoon 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口。
     * 为什么月龄推算、盈亏与可见度收口在本入口：索引归一、新月满月判定与幂等去重只随本入口推进，
     * 接线侧只发事件不就地改快照，同一索引重复下发结论一致，复位只清视图而累计台账由统计层另起。
     */
    fun dispatch(event: MoonphaseEvent): MoonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MoonphaseEvent.SetDay -> onSetDay(event.dayIndex)
            is MoonphaseEvent.Reset -> onReset()
        }
    }

    private fun onSetDay(raw: Long): MoonState {
        if (stage == MoonphaseStage.Failed) {
            return reject()
        }
        // 判据①：负索引被拒。
        if (raw < 0L) {
            return reject()
        }
        // 判据⑤：同一索引重复下发幂等，不下发新快照。
        val current = dayIndex
        if (current != null && raw == current) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = MoonphaseRole.IDEMPOTENT
            return publish()
        }
        dayIndex = raw
        // 判据②：mod 朔望月后取整，防御性钳到 [0, 29]。
        val mod = raw.toDouble() % SYNODIC_MONTH
        ageDays = mod.toInt().coerceIn(AGE_MIN, AGE_MAX)
        // 判据③：盈缺分界。
        waxing = ageDays < WAXING_BELOW
        val newMoon = NEW_AGES.contains(ageDays)
        val fullMoon = FULL_AGES.contains(ageDays)
        // 判据④：新月不可见；满月可见。
        visible = !newMoon
        if (newMoon) {
            degraded = true
            stats = stats.copy(newMoonCount = stats.newMoonCount + 1)
        }
        if (fullMoon) {
            degraded = true
            stats = stats.copy(fullMoonCount = stats.fullMoonCount + 1)
        }
        lastMark = when {
            newMoon -> MoonphaseRole.NEW_MOON
            fullMoon -> MoonphaseRole.FULL_MOON
            else -> MoonphaseRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MoonState {
        dayIndex = null
        ageDays = 0
        waxing = false
        visible = false
        degraded = false
        stage = MoonphaseStage.Empty
        reason = null
        lastMark = MoonphaseRole.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == MoonphaseStage.Failed) {
            return
        }
        stage = when {
            dayIndex == null -> MoonphaseStage.Empty
            degraded -> MoonphaseStage.Degraded
            else -> MoonphaseStage.Ready
        }
    }

    private fun reject(): MoonState {
        lastMark = MoonphaseRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): MoonState {
        val current = dayIndex
        val spec = MoonSpec(current ?: 0L)
        state = MoonState(
            spec = spec,
            ageDays = ageDays,
            waxing = waxing,
            visible = visible,
        )
        return state
    }
}
