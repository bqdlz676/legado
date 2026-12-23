package io.legado.app.core.host.shadowdepth

/**
 * 层深投影状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 层深钳到 [0,3]，越界字段计 clamped；方向缺失按中性偏移兜底并计 degraded。
 * - ② 每层偏移 = 层号 ×4，模糊半径 = 2 + 层号 ×3，方向决定横纵正负号。
 * - ③ 不透明度 = 层号 ×180 ×8/10（暖金基调更淡），再扣累计压淡量，钳到 [0,1000]。
 * - ④ Fade 增量 ≤0 被拒；压淡量累计，单层不透明度不得低于 0。
 * - ⑤ 阴影清单按层深升序，深度 0 时清单为空，落 Empty。
 * - ⑥ 四态 Ready / Degraded(方向缺失或钳制) / Empty(无层) / Failed(时间戳非法)。
 *
 * Host 不取系统时钟、不碰平台类型；时间一律由 nowMs 入参携带。
 */
class ShadowdepthHost {

    private companion object {
        /** 层深下限（判据①）。 */
        const val DEPTH_MIN = 0

        /** 层深上限。 */
        const val DEPTH_MAX = 3

        /** 每层偏移增量（判据②）。 */
        const val OFFSET_PER_DEPTH = 4

        /** 模糊半径基底（判据②）。 */
        const val BLUR_BASE = 2

        /** 每层模糊半径增量。 */
        const val BLUR_PER_DEPTH = 3

        /** 每层不透明度基底（千分比，判据③）。 */
        const val OPACITY_PER_DEPTH = 180

        /** 不透明度上限。 */
        const val OPACITY_MAX = 1000

        /** 暖金基调折扣分子（判据③）。 */
        const val WARM_SCALE = 8

        /** 暖金基调折扣分母；恒为正，除法前无需再判零。 */
        const val WARM_DENOM = 10
    }

    /** 当前层深快照（不可变，外部只读）。 */
    var state: DepthState = DepthState(
        depth = DEPTH_MIN,
        direction = LightDirection.Missing,
        shadows = emptyList(),
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DepthStage = DepthStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DepthMark = DepthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShadowdepthStats = ShadowdepthStats.Empty
        private set

    /** 当前层深。 */
    private var depth: Int = DEPTH_MIN

    /** 当前光照方向。 */
    private var direction: LightDirection = LightDirection.Missing

    /** 当前各层阴影。 */
    private var shadows: List<DepthShadow> = emptyList()

    /** 累计压淡量（千分比口径）。 */
    private var fadeCarry: Int = 0

    /** 降级置位：方向缺失或发生过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 最近一次事件时间戳。 */
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DepthEvent): DepthState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DepthEvent.Profile -> onProfile(event.depth, event.direction, event.nowMs)
            is DepthEvent.Fade -> onFade(event.delta, event.nowMs)
            is DepthEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onProfile(rawDepth: Int, rawDirection: LightDirection, nowMs: Long): DepthState {
        if (stage == DepthStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        var clamped = false
        val clampedDepth = rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX)
        if (clampedDepth != rawDepth) {
            clamped = true
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        var directionDegraded = false
        if (rawDirection == LightDirection.Missing) {
            directionDegraded = true
            degraded = true
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        }
        depth = clampedDepth
        direction = rawDirection
        lastMs = nowMs
        shadows = buildShadows()
        lastMark = when {
            clamped -> DepthMark.CLAMPED
            directionDegraded -> DepthMark.DEGRADED
            else -> DepthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onFade(delta: Int, nowMs: Long): DepthState {
        if (stage == DepthStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        if (delta <= 0) {
            return reject()
        }
        fadeCarry += delta
        lastMs = nowMs
        shadows = buildShadows()
        lastMark = DepthMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(nowMs: Long): DepthState {
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        depth = DEPTH_MIN
        direction = LightDirection.Missing
        shadows = emptyList()
        fadeCarry = 0
        degraded = false
        stage = DepthStage.Empty
        reason = ""
        lastMark = DepthMark.PLAIN
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    /** 按当前层深、方向与压淡量重建各层阴影；层深 0 返回空清单。 */
    private fun buildShadows(): List<DepthShadow> {
        if (depth == DEPTH_MIN) {
            return emptyList()
        }
        val out = ArrayList<DepthShadow>()
        val signX = signX(direction)
        val signY = signY(direction)
        for (layer in 1..depth) {
            val mag = layer * OFFSET_PER_DEPTH
            val blur = BLUR_BASE + layer * BLUR_PER_DEPTH
            val warm = layer * OPACITY_PER_DEPTH * WARM_SCALE / WARM_DENOM
            val diluted = warm - fadeCarry
            val opacity = if (diluted < 0) 0 else diluted.coerceIn(0, OPACITY_MAX)
            out.add(
                DepthShadow(
                    depth = layer,
                    offsetX = signX * mag,
                    offsetY = signY * mag,
                    blurRadius = blur,
                    opacity = opacity,
                ),
            )
        }
        return out
    }

    private fun signX(dir: LightDirection): Int = when (dir) {
        LightDirection.LeftTop, LightDirection.LeftBottom -> -1
        LightDirection.RightTop, LightDirection.RightBottom -> 1
        LightDirection.Missing -> 0
    }

    private fun signY(dir: LightDirection): Int = when (dir) {
        LightDirection.LeftTop, LightDirection.RightTop -> -1
        LightDirection.LeftBottom, LightDirection.RightBottom -> 1
        LightDirection.Missing -> 0
    }

    private fun refreshStage() {
        if (stage == DepthStage.Failed) {
            return
        }
        stage = when {
            shadows.isEmpty() -> DepthStage.Empty
            degraded -> DepthStage.Degraded
            else -> DepthStage.Ready
        }
    }

    private fun reject(): DepthState {
        lastMark = DepthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = DepthStage.Failed
        lastMark = DepthMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): DepthState {
        val next = DepthState(
            depth = depth,
            direction = direction,
            shadows = shadows,
            lastMs = lastMs,
        )
        state = next
        return next
    }
}
