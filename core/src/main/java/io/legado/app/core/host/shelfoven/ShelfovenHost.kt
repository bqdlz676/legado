package io.legado.app.core.host.shelfoven

import io.legado.app.core.host.shelfoven.OvenSpec
import io.legado.app.core.host.shelfoven.OvenState
import io.legado.app.core.host.shelfoven.ShelfovenEvent
import io.legado.app.core.host.shelfoven.ShelfovenMark
import io.legado.app.core.host.shelfoven.ShelfovenStage
import io.legado.app.core.host.shelfoven.ShelfovenStats

/**
 * 书架烘托状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 未进入书架时收到 [ShelfovenEvent.Tick] 一律空跳，计 noop，不改动快照。
 * - ② elapsedMs 由 Tick 以 (nowMs - atMs) 计算；nowMs 早于 atMs 被拒，计 rejected。
 * - ③ glow 在 600ms 内线性升到 0.45，到点后保持；全程钳到 [0, 0.45]。
 * - ④ bookCount 钳到 [0, 200]，越界计 clamped；书越多目标亮度越低，乘 (1 - bookCount/400)。
 * - ⑤ elapsedMs ≥ 600ms 时 settled=true，跨阈值那一刻计 settled。
 * - ⑥ 四态 Ready / Degraded(有 clamped) / Empty(未进入) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；时间量全部由事件携带。
 */
class ShelfovenHost {

    private companion object {
        /** 烘托落定时长（ms，判据③⑤）。 */
        const val RAMP_MS = 600L

        /** 亮度上限（判据③）。 */
        const val GLOW_MAX = 0.45f

        /** 在册书数下限（判据④）。 */
        const val BOOK_MIN = 0

        /** 在册书数上限。 */
        const val BOOK_MAX = 200

        /** 书数亮度衰减分母：每册把目标亮度拉低 1/400（判据④）。 */
        const val BOOK_DENOM = 400

        /** 兜底进入时刻。 */
        const val DEFAULT_AT = 0L
    }

    /** 当前烘托快照（不可变，外部只读）。 */
    var state: OvenState = OvenState(
        spec = OvenSpec(elapsedMs = 0L, bookCount = 0),
        glow = 0f,
        settled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfovenStage = ShelfovenStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfovenMark = ShelfovenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfovenStats = ShelfovenStats.Empty
        private set

    /** 是否已进入书架（判据①⑥ Empty 判据）。 */
    private var entered = false

    /** 进入时刻（事件携带，不取系统时钟）。 */
    private var atMs = DEFAULT_AT

    /** 归一化之后的在册书数。 */
    private var bookCount = BOOK_MIN

    /** 经过时长（ms）。 */
    private var elapsedMs = 0L

    /** 烘托是否落定。 */
    private var settled = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfovenEvent): OvenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfovenEvent.Enter -> onEnter(event.atMs, event.bookCount)
            is ShelfovenEvent.Tick -> onTick(event.nowMs)
            is ShelfovenEvent.Leave -> onLeave()
            is ShelfovenEvent.Reset -> onReset()
        }
    }

    private fun onEnter(at: Long, rawBook: Int): OvenState {
        if (stage == ShelfovenStage.Failed) {
            return reject()
        }
        val clamped = rawBook < BOOK_MIN || rawBook > BOOK_MAX
        val books = rawBook.coerceIn(BOOK_MIN, BOOK_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        entered = true
        atMs = at
        bookCount = books
        elapsedMs = 0L
        settled = false
        lastMark = if (clamped) ShelfovenMark.CLAMPED else ShelfovenMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(nowMs: Long): OvenState {
        if (stage == ShelfovenStage.Failed) {
            return reject()
        }
        if (!entered) {
            // 判据①：未进入时 Tick 空跳，不改快照、不累计成功。
            lastMark = ShelfovenMark.NOOP
            stats = stats.copy(noopCount = stats.noopCount + 1)
            return publish()
        }
        if (nowMs < atMs) {
            // 判据②：时钟回拨早于进入时刻，驳回。
            return reject()
        }
        elapsedMs = nowMs - atMs
        val wasSettled = settled
        settled = elapsedMs >= RAMP_MS
        if (settled && !wasSettled) {
            // 判据⑤：跨落定阈值那一刻记一次 settled。
            stats = stats.copy(settledCount = stats.settledCount + 1)
            lastMark = ShelfovenMark.SETTLED
        } else {
            lastMark = ShelfovenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onLeave(): OvenState {
        entered = false
        elapsedMs = 0L
        settled = false
        lastMark = ShelfovenMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): OvenState {
        entered = false
        atMs = DEFAULT_AT
        bookCount = BOOK_MIN
        elapsedMs = 0L
        settled = false
        degraded = false
        stage = ShelfovenStage.Empty
        lastMark = ShelfovenMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfovenStage.Failed) {
            return
        }
        stage = when {
            !entered -> ShelfovenStage.Empty
            degraded -> ShelfovenStage.Degraded
            else -> ShelfovenStage.Ready
        }
    }

    private fun reject(): OvenState {
        lastMark = ShelfovenMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun computeGlow(): Float {
        // 判据③：600ms 内线性爬升；判据④：书数越多目标亮度越低。
        val progress = (elapsedMs.toFloat() / RAMP_MS.toFloat()).coerceIn(0f, 1f)
        val target = GLOW_MAX * (1f - bookCount.toFloat() / BOOK_DENOM.toFloat())
        return (progress * target).coerceIn(0f, GLOW_MAX)
    }

    private fun publish(): OvenState {
        val next = OvenState(
            spec = OvenSpec(elapsedMs = elapsedMs, bookCount = bookCount),
            glow = computeGlow(),
            settled = settled,
        )
        state = next
        return next
    }
}
