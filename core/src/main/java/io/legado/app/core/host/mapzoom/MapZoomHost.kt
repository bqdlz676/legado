package io.legado.app.core.host.mapzoom

import io.legado.app.core.host.mapzoom.MapZoomStats
import io.legado.app.core.host.mapzoom.ZoomEvent
import io.legado.app.core.host.mapzoom.ZoomMark
import io.legado.app.core.host.mapzoom.ZoomStage
import io.legado.app.core.host.mapzoom.ZoomState
import kotlin.math.abs

/**
 * 地图缩放状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 抬手吸附到档位集合 [1, 2, 3, 5, 8, 13, 20] 的最近值；与两档等距时取小档。
 * - ② 惯性甩动最多跨 2 档；速度绝对值不超过阈值时不跨档，只做就近吸附。
 * - ③ 缩放级钳到 [1, 20]，越界计 `clamped`。
 * - ④ 焦点钳到视口 [0, 1]；越界被钳回即记一次退化。
 * - ⑤ `labelVisible = level >= 5`。
 * - ⑥ 四态 Ready / Degraded（焦点曾被边界钳回）/ Empty（未初始化）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class MapZoomHost {

    private companion object {
        /** 吸附档位集合（判据①）。 */
        val TIERS: List<Float> = listOf(1f, 2f, 3f, 5f, 8f, 13f, 20f)
        const val MIN_LEVEL = 1f
        const val MAX_LEVEL = 20f
        const val FOCAL_MIN = 0f
        const val FOCAL_MAX = 1f

        /** 惯性跨档速度阈值：绝对值 ≤ 阈值不跨档（判据②）。 */
        const val INERTIA_THRESHOLD = 0.15f

        /** 惯性单次最大跨档数（判据②）。 */
        const val MAX_TIER_STEP = 2

        /** 标签显隐临界级（判据⑤）。 */
        const val LABEL_VISIBLE_AT = 5f

        /** 浮点就近比较容差，避免边界抖动。 */
        const val EPS = 1e-6f
    }

    /** 当前视图快照（不可变，外部只读）。 */
    var state: ZoomState = ZoomState(
        level = 0f,
        focalX = 0.5f,
        focalY = 0.5f,
        dragging = false,
        labelVisible = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ZoomStage = ZoomStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ZoomMark = ZoomMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MapZoomStats = MapZoomStats.Empty
        private set

    /** 焦点是否曾被视口边界钳回；一旦发生，后续常规态按 Degraded 出。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么档位吸附、焦点钳制与标签显隐收口在本入口：手势归一、就近吸附与惯性跨档只随本入口推进，
     * 外部不就地改缩放级与焦点坐标，保证同一组手势重复迁移四态结论一致，复位只清视图而累计台账不清零。
     */
    fun dispatch(event: ZoomEvent): ZoomState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ZoomEvent.Pinch -> onPinch(event.scale)
            is ZoomEvent.Drag -> onDrag(event.dx, event.dy)
            is ZoomEvent.End -> onEnd(event.velocity)
            is ZoomEvent.DoubleTap -> onDoubleTap(event.x, event.y)
            is ZoomEvent.ZoomTo -> onZoomTo(event.level)
            is ZoomEvent.Reset -> onReset()
        }
    }

    private fun onPinch(scale: Float): ZoomState {
        if (!scale.isFinite()) {
            fail("捏合倍率非有限值：$scale")
            return state
        }
        if (scale <= 0f) {
            lastMark = ZoomMark.INVALID
            stats = stats.copy(
                rejectedCount = stats.rejectedCount + 1,
                invalidCount = stats.invalidCount + 1,
            )
            return state
        }
        val base = if (stage == ZoomStage.Empty) MIN_LEVEL else state.level
        val raw = base * scale
        val clamped = raw.coerceIn(MIN_LEVEL, MAX_LEVEL)
        if (clamped != raw) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        applyLevel(clamped)
        stage = if (degraded) ZoomStage.Degraded else ZoomStage.Ready
        lastMark = ZoomMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onDrag(dx: Float, dy: Float): ZoomState {
        if (stage == ZoomStage.Empty || stage == ZoomStage.Failed) {
            lastMark = ZoomMark.INVALID
            stats = stats.copy(
                rejectedCount = stats.rejectedCount + 1,
                invalidCount = stats.invalidCount + 1,
            )
            return state
        }
        if (!dx.isFinite() || !dy.isFinite()) {
            fail("拖拽增量非有限值：($dx, $dy)")
            return state
        }
        val rawX = state.focalX + dx
        val rawY = state.focalY + dy
        val nx = rawX.coerceIn(FOCAL_MIN, FOCAL_MAX)
        val ny = rawY.coerceIn(FOCAL_MIN, FOCAL_MAX)
        if (nx != rawX || ny != rawY) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = state.copy(focalX = nx, focalY = ny, dragging = true)
        stage = if (degraded) ZoomStage.Degraded else ZoomStage.Ready
        lastMark = ZoomMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onEnd(velocity: Float): ZoomState {
        if (stage == ZoomStage.Empty || stage == ZoomStage.Failed) {
            lastMark = ZoomMark.INVALID
            stats = stats.copy(
                rejectedCount = stats.rejectedCount + 1,
                invalidCount = stats.invalidCount + 1,
            )
            return state
        }
        if (!velocity.isFinite()) {
            fail("抬手速度非有限值：$velocity")
            return state
        }
        val baseIndex = nearestTierIndex(state.level)
        var step = 0
        // 方向必须先于分支计算：targetIndex 在分支外消费 dir，写在分支内会 Unresolved。
        val dir = if (velocity > 0f) 1 else -1
        if (abs(velocity) > INERTIA_THRESHOLD) {
            step = if (abs(velocity) >= 1f) MAX_TIER_STEP else 1
        }
        val targetIndex = (baseIndex + dir * step).coerceIn(0, TIERS.lastIndex)
        if (targetIndex != baseIndex && (targetIndex == 0 || targetIndex == TIERS.lastIndex)) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        applyLevel(TIERS[targetIndex])
        state = state.copy(dragging = false)
        lastMark = ZoomMark.SNAPPED
        stats = stats.copy(
            snappedCount = stats.snappedCount + 1,
            successCount = stats.successCount + 1,
        )
        return state
    }

    private fun onDoubleTap(x: Float, y: Float): ZoomState {
        if (!x.isFinite() || !y.isFinite()) {
            fail("双击坐标非有限值：($x, $y)")
            return state
        }
        val nx = x.coerceIn(FOCAL_MIN, FOCAL_MAX)
        val ny = y.coerceIn(FOCAL_MIN, FOCAL_MAX)
        if (nx != x || ny != y) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val idx = nearestTierIndex(state.level)
        val next = if (idx < TIERS.lastIndex) idx + 1 else idx
        applyLevel(TIERS[next])
        state = state.copy(focalX = nx, focalY = ny)
        stage = if (degraded) ZoomStage.Degraded else ZoomStage.Ready
        lastMark = ZoomMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onZoomTo(level: Float): ZoomState {
        if (!level.isFinite()) {
            fail("目标缩放级非有限值：$level")
            return state
        }
        val clamped = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        if (clamped != level) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ZoomMark.CLAMPED
        } else {
            lastMark = ZoomMark.PLAIN
        }
        applyLevel(clamped)
        stage = if (degraded) ZoomStage.Degraded else ZoomStage.Ready
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): ZoomState {
        degraded = false
        stage = ZoomStage.Empty
        reason = null
        lastMark = ZoomMark.PLAIN
        state = ZoomState(level = 0f, focalX = 0.5f, focalY = 0.5f, dragging = false, labelVisible = false)
        return state
    }

    /** 写缩放级并同步标签显隐（判据⑤）。 */
    private fun applyLevel(level: Float) {
        state = state.copy(level = level, labelVisible = level >= LABEL_VISIBLE_AT)
    }

    /** 档位集合中与 level 最近的档下标；等距时取先遍历到的小档（判据①）。 */
    private fun nearestTierIndex(level: Float): Int {
        var bestIndex = 0
        var bestDist = abs(level - TIERS[0])
        for (i in 1 until TIERS.size) {
            val d = abs(level - TIERS[i])
            if (d < bestDist - EPS) {
                bestIndex = i
                bestDist = d
            }
        }
        return bestIndex
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = ZoomStage.Failed
        lastMark = ZoomMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
