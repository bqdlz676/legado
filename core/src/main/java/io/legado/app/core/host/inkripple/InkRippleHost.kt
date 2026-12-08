package io.legado.app.core.host.inkripple

import io.legado.app.core.host.inkripple.InkRippleStats
import io.legado.app.core.host.inkripple.Ripple
import io.legado.app.core.host.inkripple.RippleEvent
import io.legado.app.core.host.inkripple.RippleMark
import io.legado.app.core.host.inkripple.RippleStage
import io.legado.app.core.host.inkripple.RippleState

/**
 * 墨滴涟漪状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 同时存活不超过 maxActive（默认 4）；超限时最早出生者下岗让位，计 displaced。
 * - ② 存活超过 lifeMs（默认 900ms）的涟漪在 [RippleEvent.Tick] 时移除，计 expired。
 * - ③ x/y 钳到 [0,1]，越界计 clamped。
 * - ④ 同一毫秒内多次 [RippleEvent.Drop] 只保留最后一个，被顶替者计 debounced。
 * - ⑤ [RippleEvent.Tick] 时间回退（nowMs < bornMs）不移除任何涟漪，计 invalid。
 * - ⑥ 四态 Ready / Degraded(displaced/expired/clamped) / Empty(无活跃) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 快照。
 */
class InkRippleHost {

    private companion object {
        /** 默认同时存活上限（判据①）。 */
        const val DEFAULT_MAX_ACTIVE = 4

        /** 默认单圈寿命毫秒（判据②，保守耐看，不糊屏）。 */
        const val DEFAULT_LIFE_MS = 900L
    }

    /** 当前涟漪墙快照（不可变，外部只读）。 */
    var state: RippleState = RippleState(
        active = emptyList(),
        maxActive = DEFAULT_MAX_ACTIVE,
        lifeMs = DEFAULT_LIFE_MS,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RippleStage = RippleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RippleMark = RippleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkRippleStats = InkRippleStats.Empty
        private set

    /** 当前存活涟漪，按出生先后排列。 */
    private val active = mutableListOf<Ripple>()

    /** 同时存活上限。 */
    private var maxActive = DEFAULT_MAX_ACTIVE

    /** 单圈寿命毫秒。 */
    private var lifeMs = DEFAULT_LIFE_MS

    /** 下一圈涟漪序号。 */
    private var nextId = 0

    /** 降级置位：发生过 displaced / expired / clamped 即保持，Reset 才清。 */
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RippleEvent): RippleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RippleEvent.Drop -> onDrop(event.x, event.y, event.atMs)
            is RippleEvent.Tick -> onTick(event.nowMs)
            is RippleEvent.SetMax -> onSetMax(event.n)
            is RippleEvent.Reset -> onReset()
        }
    }

    private fun onDrop(rawX: Float, rawY: Float, atMs: Long): RippleState {
        if (stage == RippleStage.Failed) {
            return reject()
        }
        if (!rawX.isFinite() || !rawY.isFinite()) {
            fail("落点坐标含非有限浮点：($rawX, $rawY)")
            return state
        }
        val x = rawX.coerceIn(0f, 1f)
        val y = rawY.coerceIn(0f, 1f)
        var clampedFields = 0
        if (x != rawX) {
            clampedFields += 1
        }
        if (y != rawY) {
            clampedFields += 1
        }
        if (clampedFields > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        }
        // 判据④：同毫秒重复落点只留最后一个，被顶替的既有涟漪计 debounced。
        val dupIndex = active.indexOfFirst { it.bornMs == atMs }
        if (dupIndex >= 0) {
            active.removeAt(dupIndex)
            stats = stats.copy(debouncedCount = stats.debouncedCount + 1)
            lastMark = RippleMark.DEBOUNCED
        }
        // 判据①：超容量上限，最早出生者下岗让位。
        while (active.size >= maxActive) {
            active.removeAt(0)
            degraded = true
            stats = stats.copy(displacedCount = stats.displacedCount + 1)
        }
        active.add(Ripple(id = nextId, x = x, y = y, bornMs = atMs))
        nextId += 1
        if (dupIndex < 0) {
            lastMark = RippleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(nowMs: Long): RippleState {
        if (stage == RippleStage.Failed) {
            return reject()
        }
        if (active.isEmpty()) {
            return reject()
        }
        // 判据⑤：时间回退，不移除任何涟漪，记 invalid。
        val rollback = active.any { nowMs < it.bornMs }
        if (rollback) {
            lastMark = RippleMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return publish()
        }
        val expired = active.filter { nowMs - it.bornMs > lifeMs }
        if (expired.isNotEmpty()) {
            active.removeAll(expired.toSet())
            degraded = true
            stats = stats.copy(expiredCount = stats.expiredCount + expired.size)
            lastMark = RippleMark.EXPIRED
        } else {
            lastMark = RippleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMax(n: Int): RippleState {
        if (stage == RippleStage.Failed) {
            return reject()
        }
        if (n < 1) {
            lastMark = RippleMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        maxActive = n
        while (active.size > maxActive) {
            active.removeAt(0)
            degraded = true
            stats = stats.copy(displacedCount = stats.displacedCount + 1)
        }
        lastMark = RippleMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): RippleState {
        active.clear()
        maxActive = DEFAULT_MAX_ACTIVE
        lifeMs = DEFAULT_LIFE_MS
        nextId = 0
        degraded = false
        stage = RippleStage.Empty
        reason = null
        lastMark = RippleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == RippleStage.Failed) {
            return
        }
        stage = when {
            active.isEmpty() -> RippleStage.Empty
            degraded -> RippleStage.Degraded
            else -> RippleStage.Ready
        }
    }

    private fun reject(): RippleState {
        lastMark = RippleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RippleStage.Failed
        lastMark = RippleMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): RippleState {
        val next = RippleState(
            active = active.toList(),
            maxActive = maxActive,
            lifeMs = lifeMs,
        )
        state = next
        return next
    }
}
