package io.legado.app.core.host.readingdawn

import io.legado.app.core.host.readingdawn.DawnSpec
import io.legado.app.core.host.readingdawn.DawnState
import io.legado.app.core.host.readingdawn.ReadingdawnEvent
import io.legado.app.core.host.readingdawn.ReadingdawnMark
import io.legado.app.core.host.readingdawn.ReadingdawnStage
import io.legado.app.core.host.readingdawn.ReadingdawnStats

/**
 * 晨读状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，色温渐变与
 * 钳制回绕规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不读取系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dawnMinute 钳到 [240, 660]（4:00–11:00），越界计 clamped。
 * - ② nowMinute 归一化到 [0, 1440)，越界按取模回绕计 wrapped。
 * - ③ 日出后 90 分钟内 warmth 从 0.65 线性降到 0，结果钳到 [0, 0.65]。
 * - ④ nowMinute 早于 dawnMinute 时 warmth 恒 0，计 preDawn。
 * - ⑤ 超过 90 分钟置 done=true，计 finished。
 * - ⑥ 四态 Ready / Degraded（有 clamped / wrapped / preDawn）/ Empty（未设日出）/ Failed。
 */
class ReadingdawnHost {

    private companion object {
        /** 日出时刻下限（当日分钟，判据①）。 */
        const val DAWN_MIN = 240

        /** 日出时刻上限（当日分钟，判据①）。 */
        const val DAWN_MAX = 660

        /** 一日分钟数（判据②）。 */
        const val DAY_MINUTES = 1440

        /** 暖色占比峰值（判据③）。 */
        const val WARMTH_PEAK = 0.65f

        /** 暖色渐变时长（分钟，判据③⑤）。 */
        const val WARMTH_DROP_MINUTES = 90f

        /** 暖色占比下限（判据③）。 */
        const val WARMTH_MIN = 0f

        /** 暖色占比上限（判据③）。 */
        const val WARMTH_MAX = 0.65f
    }

    /** 当前晨读快照（不可变，外部只读）。 */
    var state: DawnState = DawnState(
        spec = DawnSpec(dawnMinute = DAWN_MIN, nowMinute = 0),
        warmth = 0f,
        done = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingdawnStage = ReadingdawnStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingdawnMark = ReadingdawnMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingdawnStats = ReadingdawnStats.Empty
        private set

    /** 日出时刻是否已设置；未设置落 Empty（判据⑥）。 */
    private var dawnSet: Boolean = false

    /** 当前日出时刻（当日分钟）。 */
    private var dawnMinute: Int = DAWN_MIN

    /** 当前分钟（归一化后）。 */
    private var nowMinute: Int = 0

    /** 当前暖色占比。 */
    private var warmth: Float = 0f

    /** 渐变是否已结束（判据⑤）。 */
    private var done: Boolean = false

    /** 降级置位：发生过 clamped / wrapped / preDawn 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingdawnEvent): DawnState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingdawnEvent.SetDawn -> onSetDawn(event.min)
            is ReadingdawnEvent.Tick -> onTick(event.nowMinute)
            ReadingdawnEvent.Reset -> onReset()
        }
    }

    private fun onSetDawn(min: Int): DawnState {
        if (stage == ReadingdawnStage.Failed) {
            return reject()
        }
        val clamped = min < DAWN_MIN || min > DAWN_MAX
        dawnMinute = min.coerceIn(DAWN_MIN, DAWN_MAX)
        dawnSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingdawnMark.CLAMPED
        } else {
            lastMark = ReadingdawnMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(nowRaw: Int): DawnState {
        if (stage == ReadingdawnStage.Failed) {
            return reject()
        }
        // 判据⑥：未设日出时推进分钟被拒，快照保持 Empty。
        if (!dawnSet) {
            return reject()
        }

        // 判据②：越界按取模回绕到 [0, 1440)。
        val wrapped = nowRaw < 0 || nowRaw >= DAY_MINUTES
        val now = ((nowRaw % DAY_MINUTES) + DAY_MINUTES) % DAY_MINUTES
        nowMinute = now
        val elapsed = now - dawnMinute

        when {
            // 判据④：早于日出，暖色恒 0。
            elapsed < 0 -> {
                warmth = 0f
                done = false
                degraded = true
                stats = stats.copy(preDawnCount = stats.preDawnCount + 1)
                lastMark = ReadingdawnMark.PREDOWN
            }
            // 判据③：日出后 90 分钟内线性衰减。
            elapsed <= WARMTH_DROP_MINUTES.toInt() -> {
                warmth = WARMTH_PEAK * (1f - elapsed.toFloat() / WARMTH_DROP_MINUTES)
                done = false
                lastMark = ReadingdawnMark.PLAIN
            }
            // 判据⑤：超过 90 分钟，渐变结束。
            else -> {
                warmth = 0f
                done = true
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = ReadingdawnMark.FINISHED
            }
        }
        warmth = warmth.coerceIn(WARMTH_MIN, WARMTH_MAX)
        if (wrapped) {
            degraded = true
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DawnState {
        dawnSet = false
        dawnMinute = DAWN_MIN
        nowMinute = 0
        warmth = 0f
        done = false
        degraded = false
        stage = ReadingdawnStage.Empty
        reason = null
        lastMark = ReadingdawnMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingdawnStage.Failed) {
            return
        }
        stage = when {
            !dawnSet -> ReadingdawnStage.Empty
            degraded -> ReadingdawnStage.Degraded
            else -> ReadingdawnStage.Ready
        }
    }

    private fun reject(): DawnState {
        lastMark = ReadingdawnMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingdawnStage.Failed
        lastMark = ReadingdawnMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): DawnState {
        state = DawnState(
            spec = DawnSpec(dawnMinute = dawnMinute, nowMinute = nowMinute),
            warmth = warmth,
            done = done,
        )
        return state
    }
}
