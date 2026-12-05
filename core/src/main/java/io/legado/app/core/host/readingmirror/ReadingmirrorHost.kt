package io.legado.app.core.host.readingmirror

import io.legado.app.core.host.readingmirror.MirrorSpec
import io.legado.app.core.host.readingmirror.MirrorState
import io.legado.app.core.host.readingmirror.ReadingmirrorEvent
import io.legado.app.core.host.readingmirror.ReadingmirrorMark
import io.legado.app.core.host.readingmirror.ReadingmirrorStage
import io.legado.app.core.host.readingmirror.ReadingmirrorStats

/**
 * 阅读镜双镜视图状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，页距 / 字号
 * 钳制与镜位可见性收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pageGap 钳到 [1, 5]，越界计 clamped。
 * - ② fontSizeSp 钳到 [12, 32]，越界计 clamped。
 * - ③ 字号 ≥ 20 时左镜隐藏（版面放不下两栏），计 hidden。
 * - ④ pageGap 为 0 或负值时被拒，计 rejected。
 * - ⑤ 两镜同时不可见归 Empty，仅一镜可见归 Degraded。
 * - ⑥ 四态 Ready / Degraded（clamped / hidden）/ Empty（未设页距）/ Failed。
 */
class ReadingmirrorHost {

    private companion object {
        /** 页距下限（判据①）。 */
        const val GAP_MIN = 1

        /** 页距上限（判据①）。 */
        const val GAP_MAX = 5

        /** 字号下限 sp（判据②）。 */
        const val FONT_MIN = 12f

        /** 字号上限 sp（判据②）。 */
        const val FONT_MAX = 32f

        /** 字号让位阈值：≥ 此值左镜隐藏（判据③）。 */
        const val HIDE_LEFT_AT = 20f
    }

    /** 当前阅读镜快照（不可变，外部只读）。 */
    var state: MirrorState = MirrorState(MirrorSpec(pageGap = 0, fontSizeSp = 0f), leftVisible = false, rightVisible = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingmirrorStage = ReadingmirrorStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingmirrorMark = ReadingmirrorMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingmirrorStats = ReadingmirrorStats.Empty
        private set

    /** 当前页距；null 表示未设页距（Empty）。 */
    private var gap: Int? = null

    /** 当前字号 sp；null 表示未设字号。 */
    private var fontSize: Float? = null

    /** 降级置位：发生过 clamped / hidden 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingmirrorEvent): MirrorState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingmirrorEvent.SetGap -> onSetGap(event.n)
            is ReadingmirrorEvent.SetFontSize -> onSetFontSize(event.v)
            is ReadingmirrorEvent.Reset -> onReset()
        }
    }

    private fun onSetGap(rawGap: Int): MirrorState {
        if (stage == ReadingmirrorStage.Failed) {
            return reject()
        }
        if (rawGap <= 0) {
            return reject()
        }
        val clamped = rawGap < GAP_MIN || rawGap > GAP_MAX
        gap = rawGap.coerceIn(GAP_MIN, GAP_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingmirrorMark.CLAMPED
        } else {
            lastMark = ReadingmirrorMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFontSize(rawFont: Float): MirrorState {
        if (stage == ReadingmirrorStage.Failed) {
            return reject()
        }
        if (rawFont.isNaN() || rawFont.isInfinite()) {
            fail("字号含非有限浮点值：$rawFont")
            return state
        }
        val clamped = rawFont < FONT_MIN || rawFont > FONT_MAX
        val normalized = rawFont.coerceIn(FONT_MIN, FONT_MAX)
        fontSize = normalized
        val hidden = normalized >= HIDE_LEFT_AT
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (hidden) {
            degraded = true
            stats = stats.copy(hiddenCount = stats.hiddenCount + 1)
        }
        lastMark = when {
            hidden -> ReadingmirrorMark.HIDDEN
            clamped -> ReadingmirrorMark.CLAMPED
            else -> ReadingmirrorMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MirrorState {
        gap = null
        fontSize = null
        degraded = false
        stage = ReadingmirrorStage.Empty
        reason = null
        lastMark = ReadingmirrorMark.PLAIN
        return publish()
    }

    /** 左镜可见性：未设页距不可见；字号 ≥ 20 让位隐藏（判据③⑤）。 */
    private fun leftVisible(): Boolean {
        if (gap == null) {
            return false
        }
        val current = fontSize ?: return true
        return current < HIDE_LEFT_AT
    }

    /** 右镜可见性：未设页距不可见（判据⑤）。 */
    private fun rightVisible(): Boolean = gap != null

    private fun refreshStage() {
        if (stage == ReadingmirrorStage.Failed) {
            return
        }
        val left = leftVisible()
        val right = rightVisible()
        stage = when {
            gap == null -> ReadingmirrorStage.Empty
            !left && !right -> ReadingmirrorStage.Empty
            !left || !right -> ReadingmirrorStage.Degraded
            degraded -> ReadingmirrorStage.Degraded
            else -> ReadingmirrorStage.Ready
        }
    }

    private fun reject(): MirrorState {
        lastMark = ReadingmirrorMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingmirrorStage.Failed
        lastMark = ReadingmirrorMark.INVALID
    }

    private fun publish(): MirrorState {
        val spec = MirrorSpec(pageGap = gap ?: 0, fontSizeSp = fontSize ?: 0f)
        state = MirrorState(spec = spec, leftVisible = leftVisible(), rightVisible = rightVisible())
        return state
    }
}
