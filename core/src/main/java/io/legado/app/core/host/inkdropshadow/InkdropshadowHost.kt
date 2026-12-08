package io.legado.app.core.host.inkdropshadow

import io.legado.app.core.host.inkdropshadow.DropShadow
import io.legado.app.core.host.inkdropshadow.DropshadowEvent
import io.legado.app.core.host.inkdropshadow.DropshadowMark
import io.legado.app.core.host.inkdropshadow.DropshadowStage
import io.legado.app.core.host.inkdropshadow.DropshadowState
import io.legado.app.core.host.inkdropshadow.InkdropshadowStats

/**
 * 墨滴投影状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cx/cy 钳到 [0, 1]，rx 钳到 [0, 0.5]，越界字段各计 clamped。
 * - ② 同时最多 3 个投影，超出时最早落下的一滴被挤散，计 displaced。
 * - ③ opacity 随 Fade 递减 delta 并钳到 [0, 1]，delta ≤0 被拒计 rejected。
 * - ④ opacity 归 0 时清空 shadows，计 cleared。
 * - ⑤ shadows 按 cx 稳定排序（同 cx 保持落墨先后）。
 * - ⑥ 四态 Ready / Degraded(clamped/displaced) / Empty(无投影) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，快照内不产生 NaN。
 */
class InkdropshadowHost {

    private companion object {
        /** 落点坐标下限（判据①）。 */
        const val COORD_MIN = 0f

        /** 落点坐标上限。 */
        const val COORD_MAX = 1f

        /** 扩散半径下限（判据①）。 */
        const val RADIUS_MIN = 0f

        /** 扩散半径上限。 */
        const val RADIUS_MAX = 0.5f

        /** 同时存活投影上限（判据②）。 */
        const val MAX_SHADOWS = 3

        /** 初始墨色浓度。 */
        const val DEFAULT_OPACITY = 1f
    }

    /** 当前墨滴快照（不可变，外部只读）。 */
    var state: DropshadowState = DropshadowState(
        shadows = emptyList(),
        opacity = DEFAULT_OPACITY,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DropshadowStage = DropshadowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DropshadowMark = DropshadowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkdropshadowStats = InkdropshadowStats.Empty
        private set

    /** 当前存活投影清单。 */
    private var shadows: List<DropShadow> = emptyList()

    /** 当前墨色浓度 [0,1]。 */
    private var opacity: Float = DEFAULT_OPACITY

    /** 降级置位：发生过 clamped / displaced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DropshadowEvent): DropshadowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DropshadowEvent.Drop -> onDrop(event.cx, event.cy, event.rx)
            is DropshadowEvent.Fade -> onFade(event.delta)
            is DropshadowEvent.Reset -> onReset()
        }
    }

    private fun onDrop(rawCx: Float, rawCy: Float, rawRx: Float): DropshadowState {
        if (stage == DropshadowStage.Failed) {
            return reject()
        }
        if (!rawCx.isNaN() && !rawCx.isInfinite() && !rawCy.isNaN() && !rawCy.isInfinite()
            && !rawRx.isNaN() && !rawRx.isInfinite()
        ) {
            // 判据①：坐标与半径分别钳制，越界字段逐字段计数。
            var clampedFields = 0
            val cx = rawCx.coerceIn(COORD_MIN, COORD_MAX)
            if (cx != rawCx) {
                clampedFields += 1
            }
            val cy = rawCy.coerceIn(COORD_MIN, COORD_MAX)
            if (cy != rawCy) {
                clampedFields += 1
            }
            val rx = rawRx.coerceIn(RADIUS_MIN, RADIUS_MAX)
            if (rx != rawRx) {
                clampedFields += 1
            }
            val next = shadows + DropShadow(cx = cx, cy = cy, rx = rx)
            // 判据②：超上限挤散最早落下的一滴（按插入序剔除，再稳定排序）。
            val displaced = if (next.size > MAX_SHADOWS) next.size - MAX_SHADOWS else 0
            val kept = if (displaced > 0) next.drop(displaced) else next
            shadows = kept.sortedBy { it.cx }
            if (clampedFields > 0) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
            }
            if (displaced > 0) {
                degraded = true
                stats = stats.copy(displacedCount = stats.displacedCount + displaced)
            }
            lastMark = when {
                clampedFields > 0 -> DropshadowMark.CLAMPED
                displaced > 0 -> DropshadowMark.DISPLACED
                else -> DropshadowMark.PLAIN
            }
            stats = stats.copy(successCount = stats.successCount + 1)
            refreshStage()
            return publish()
        }
        fail("落墨参数含非有限浮点：cx=$rawCx cy=$rawCy rx=$rawRx")
        return state
    }

    private fun onFade(delta: Float): DropshadowState {
        if (stage == DropshadowStage.Failed) {
            return reject()
        }
        if (delta.isNaN() || delta.isInfinite()) {
            fail("衰减量含非有限浮点：$delta")
            return state
        }
        // 判据③：delta ≤0 拒入；正衰减才递减并钳到 [0,1]。
        if (delta <= 0f) {
            return reject()
        }
        opacity = (opacity - delta).coerceIn(COORD_MIN, COORD_MAX)
        if (opacity == 0f) {
            // 判据④：浓度归 0，投影清单一并清空。
            shadows = emptyList()
            stats = stats.copy(clearedCount = stats.clearedCount + 1)
            lastMark = DropshadowMark.CLEARED
        } else {
            lastMark = DropshadowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DropshadowState {
        shadows = emptyList()
        opacity = DEFAULT_OPACITY
        degraded = false
        stage = DropshadowStage.Empty
        reason = null
        lastMark = DropshadowMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == DropshadowStage.Failed) {
            return
        }
        stage = when {
            shadows.isEmpty() -> DropshadowStage.Empty
            degraded -> DropshadowStage.Degraded
            else -> DropshadowStage.Ready
        }
    }

    private fun reject(): DropshadowState {
        lastMark = DropshadowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = DropshadowStage.Failed
        lastMark = DropshadowMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): DropshadowState {
        val next = DropshadowState(
            shadows = shadows,
            opacity = opacity,
        )
        state = next
        return next
    }
}
