package io.legado.app.core.host.gildedglow

import io.legado.app.core.host.gildedglow.GildedGlowEvent
import io.legado.app.core.host.gildedglow.GildedGlowStats
import io.legado.app.core.host.gildedglow.GlowMark
import io.legado.app.core.host.gildedglow.GlowMode
import io.legado.app.core.host.gildedglow.GlowSpec
import io.legado.app.core.host.gildedglow.GlowStage
import io.legado.app.core.host.gildedglow.GlowState
import kotlin.math.max
import kotlin.math.min

/**
 * 暖金辉光状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① intensity 钳到 [0, 1]、radiusDp 钳到 [0, 48]、hueShift 钳到 [-30, 30]，越界计 clamped。
 * - ② [Trigger] 记录 atMs 并置 activeMs=0；[Decay] 按经过时间线性衰减，衰减完清 atMs 计 faded。
 * - ③ OUTER / INNER / NONE 三模式；NONE 下 [Trigger] 不生效计 ignored。
 * - ④ 同一时刻重复 [Trigger] 取更晚者；同时刻或更早者防抖计 debounced。
 * - ⑤ 衰减曲线单调：activeMs 不回拨，强度不得回升，回拨被拦计 monotonic。
 * - ⑥ 四态 Ready / Degraded（clamped / ignored）/ Empty（未触发）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class GildedGlowHost {

    private companion object {
        /** 强度下限（判据①）。 */
        const val INTENSITY_MIN = 0f

        /** 强度上限。 */
        const val INTENSITY_MAX = 1f

        /** 半径下限（dp）。 */
        const val RADIUS_MIN = 0f

        /** 半径上限（dp）。 */
        const val RADIUS_MAX = 48f

        /** 色相偏移下限（度）。 */
        const val HUE_MIN = -30f

        /** 色相偏移上限（度）。 */
        const val HUE_MAX = 30f

        /** 线性衰减时长（ms，判据②，保守省电）。 */
        const val FADE_MS = 600L

        /** 兜底强度（未设规格前的快照值）。 */
        const val DEFAULT_INTENSITY = 0.6f

        /** 兜底半径（dp）。 */
        const val DEFAULT_RADIUS = 24f
    }

    /** 当前辉光快照（不可变，外部只读）。 */
    var state: GlowState = GlowState(
        spec = GlowSpec(intensity = DEFAULT_INTENSITY, radiusDp = DEFAULT_RADIUS, hueShift = 0f),
        mode = GlowMode.OUTER.name,
        activeMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GlowStage = GlowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GlowMark = GlowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GildedGlowStats = GildedGlowStats.Empty
        private set

    /** 当前规格。 */
    private var spec: GlowSpec = GlowSpec(intensity = DEFAULT_INTENSITY, radiusDp = DEFAULT_RADIUS, hueShift = 0f)

    /** 当前模式。 */
    private var mode: GlowMode = GlowMode.OUTER

    /** 触发时间戳；衰减完毕或未触发为 null。 */
    private var activeAtMs: Long? = null

    /** 距触发经过的毫秒数；刚触发为 0。 */
    private var activeMs: Long = 0L

    /** 是否接过任何一次有效触发。 */
    private var everTriggered: Boolean = false

    /** 降级置位：发生过 clamped / ignored 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GildedGlowEvent): GlowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GildedGlowEvent.SetSpec -> onSetSpec(event.spec)
            is GildedGlowEvent.Trigger -> onTrigger(event.atMs)
            is GildedGlowEvent.Decay -> onDecay(event.nowMs)
            is GildedGlowEvent.SetMode -> onSetMode(event.mode)
            is GildedGlowEvent.Reset -> onReset()
        }
    }

    private fun onSetSpec(raw: GlowSpec): GlowState {
        if (stage == GlowStage.Failed) {
            return reject()
        }
        if (!raw.intensity.isFinite() || !raw.radiusDp.isFinite() || !raw.hueShift.isFinite()) {
            fail("规格含非有限浮点值：$raw")
            return publish()
        }
        var clampedFields = 0
        val intensity = raw.intensity.coerceIn(INTENSITY_MIN, INTENSITY_MAX)
        if (intensity != raw.intensity) {
            clampedFields += 1
        }
        val radius = raw.radiusDp.coerceIn(RADIUS_MIN, RADIUS_MAX)
        if (radius != raw.radiusDp) {
            clampedFields += 1
        }
        val hue = raw.hueShift.coerceIn(HUE_MIN, HUE_MAX)
        if (hue != raw.hueShift) {
            clampedFields += 1
        }
        spec = GlowSpec(intensity = intensity, radiusDp = radius, hueShift = hue)
        if (clampedFields > 0) {
            degraded = true
            lastMark = GlowMark.CLAMPED
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        } else {
            lastMark = GlowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTrigger(atMs: Long): GlowState {
        if (stage == GlowStage.Failed) {
            return reject()
        }
        if (mode == GlowMode.NONE) {
            degraded = true
            lastMark = GlowMark.IGNORED
            stats = stats.copy(ignoredCount = stats.ignoredCount + 1)
            return publish()
        }
        val existing = activeAtMs
        if (existing != null) {
            if (atMs > existing) {
                activeAtMs = atMs
                activeMs = 0L
            } else {
                // 同时刻或更早：保留更晚的既有时间戳，防抖计 debounced（判据④）。
                lastMark = GlowMark.DEBOUNCED
                stats = stats.copy(debouncedCount = stats.debouncedCount + 1)
                return publish()
            }
        } else {
            activeAtMs = atMs
            activeMs = 0L
        }
        everTriggered = true
        lastMark = GlowMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDecay(nowMs: Long): GlowState {
        if (stage == GlowStage.Failed) {
            return reject()
        }
        val activeAt = activeAtMs
        if (activeAt == null) {
            return reject()
        }
        val elapsed = nowMs - activeAt
        if (elapsed < 0) {
            // 时间回拨：activeMs 不得降低，强度不得回升（判据⑤）。
            stats = stats.copy(monotonicCount = stats.monotonicCount + 1)
            return publish()
        }
        if (elapsed < activeMs) {
            stats = stats.copy(monotonicCount = stats.monotonicCount + 1)
        }
        val guarded = max(activeMs, elapsed)
        activeMs = min(guarded, FADE_MS)
        if (elapsed >= FADE_MS) {
            activeAtMs = null
            activeMs = 0L
            lastMark = GlowMark.FADED
            stats = stats.copy(fadedCount = stats.fadedCount + 1)
        } else {
            lastMark = GlowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMode(name: String): GlowState {
        if (stage == GlowStage.Failed) {
            return reject()
        }
        val resolved = GlowMode.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (resolved == null) {
            lastMark = GlowMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return publish()
        }
        mode = resolved
        lastMark = GlowMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GlowState {
        spec = GlowSpec(intensity = DEFAULT_INTENSITY, radiusDp = DEFAULT_RADIUS, hueShift = 0f)
        mode = GlowMode.OUTER
        activeAtMs = null
        activeMs = 0L
        everTriggered = false
        degraded = false
        stage = GlowStage.Empty
        reason = null
        lastMark = GlowMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == GlowStage.Failed) {
            return
        }
        stage = when {
            !everTriggered -> GlowStage.Empty
            degraded -> GlowStage.Degraded
            else -> GlowStage.Ready
        }
    }

    private fun reject(): GlowState {
        lastMark = GlowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = GlowStage.Failed
        lastMark = GlowMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): GlowState {
        state = GlowState(
            spec = spec,
            mode = mode.name,
            activeMs = activeMs,
        )
        return state
    }
}
