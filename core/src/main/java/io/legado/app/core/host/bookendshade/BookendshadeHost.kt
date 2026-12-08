package io.legado.app.core.host.bookendshade

import io.legado.app.core.host.bookendshade.BookendshadeEvent
import io.legado.app.core.host.bookendshade.BookendshadeStats
import io.legado.app.core.host.bookendshade.ShadeMark
import io.legado.app.core.host.bookendshade.ShadeSpec
import io.legado.app.core.host.bookendshade.ShadeStage
import io.legado.app.core.host.bookendshade.ShadeState
import kotlin.math.min

/**
 * 书挡阴影状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，衰减与限额规则
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① count ≤ 0 不放阴影，计 rejected。
 * - ② 每侧阴影强度 0.35 封顶，按到端点距离线性衰减，距离 ≥ 3 本为 0。
 * - ③ 结果钳到 [0, 0.35]，越界计 clamped。
 * - ④ shades 按 index 升序稳定排序。
 * - ⑤ count 超过 40 时只给端点各 3 本放阴影，计 limited。
 * - ⑥ 四态 Ready / Degraded（clamped / limited）/ Empty（无书）/ Failed。
 */
class BookendshadeHost {

    private companion object {
        /** 单条阴影强度封顶（判据②③）。 */
        const val MAX_INTENSITY = 0.35f

        /** 衰减距离：距端点 ≥ 3 本强度归 0（判据②）。 */
        const val REACH = 3

        /** 限额阈值：超过 40 本只压端点阴影（判据⑤）。 */
        const val LIMITED_BOOKS = 40

        /** 限额模式下每侧保留的端侧本数（判据⑤）。 */
        const val LIMITED_EACH_SIDE = 3
    }

    /** 当前阴影快照（不可变，外部只读）。 */
    var state: ShadeState = ShadeState(shades = emptyList(), totalBooks = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShadeStage = ShadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShadeMark = ShadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookendshadeStats = BookendshadeStats.Empty
        private set

    /** 当前书架书本总数；0 表示无书（Empty 判据⑥）。 */
    private var totalBooks: Int = 0

    /** 当前参与阴影的条目序列。 */
    private var shades: List<ShadeSpec> = emptyList()

    /** 降级置位：发生过 clamped / limited 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，衰减与限额口径只此一处。 */
    fun dispatch(event: BookendshadeEvent): ShadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookendshadeEvent.DataReady -> onDataReady(event.count)
            is BookendshadeEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(count: Int): ShadeState {
        if (stage == ShadeStage.Failed) {
            return reject()
        }
        if (count <= 0) {
            totalBooks = 0
            shades = emptyList()
            lastMark = ShadeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return publish()
        }

        totalBooks = count
        val limited = count > LIMITED_BOOKS
        val indices = mutableListOf<Int>()
        if (limited) {
            for (side in 0 until LIMITED_EACH_SIDE) {
                indices.add(side)
                indices.add(count - 1 - side)
            }
        } else {
            for (i in 0 until count) {
                indices.add(i)
            }
        }

        val built = mutableListOf<ShadeSpec>()
        var clamped = 0
        for (i in indices) {
            val distance = min(i, count - 1 - i)
            val raw = if (distance >= REACH) {
                0f
            } else {
                MAX_INTENSITY * (1f - distance.toFloat() / REACH.toFloat())
            }
            val safe = raw.coerceIn(0f, MAX_INTENSITY)
            if (raw < 0f || raw > MAX_INTENSITY) {
                clamped += 1
            }
            if (safe > 0f) {
                built.add(ShadeSpec(index = i, intensity = safe))
            }
        }
        shades = built.sortedBy { it.index }

        if (limited) {
            degraded = true
            stats = stats.copy(limitedCount = stats.limitedCount + 1)
        }
        if (clamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        lastMark = when {
            limited -> ShadeMark.LIMITED
            clamped > 0 -> ShadeMark.CLAMPED
            else -> ShadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ShadeState {
        totalBooks = 0
        shades = emptyList()
        degraded = false
        stage = ShadeStage.Empty
        reason = null
        lastMark = ShadeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShadeStage.Failed) {
            return
        }
        stage = when {
            totalBooks == 0 -> ShadeStage.Empty
            degraded -> ShadeStage.Degraded
            else -> ShadeStage.Ready
        }
    }

    private fun reject(): ShadeState {
        lastMark = ShadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ShadeState {
        state = ShadeState(shades = shades, totalBooks = totalBooks)
        return state
    }
}
