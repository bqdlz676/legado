package io.legado.app.core.text.layout.scroll

/**
 * 惯性甩动估算：给定初速度与减速度，按整数衰减步进估算落点；步数封顶，撞纸带边界即停。
 *
 * 〔为什么不用闭式解〕匀减速闭式落点 v²/(2a) 假设连续介质、恒定减速度；真实甩动是逐帧
 * 离散衰减（每帧速度再折一次），且动画需要逐帧位移对接回调。本件按整数步进逐帧估算，
 * 速度降到 0、步数达上限或撞边界任一条件成立即收口；不做分数位移累计，避免长纸带浮点漂移。
 *
 * @property targetOffset 估算落点（px，已钳入 [0, maxOffset]）。
 * @property steps 实际步进数；速度为 0 时为 0。
 */
data class ScrollThrow(
    val targetOffset: Int,
    val steps: Int,
) {
    companion object {
        /** 步数硬顶默认值：兜底防高速甩动一次扫完整条长纸带。 */
        const val DEFAULT_MAX_STEPS: Int = 256

        /**
         * 估算甩动落点。
         *
         * @param startOffset 甩出时视口 offset。
         * @param velocity 初速度（px/步），正负定方向；0 表示无甩动。
         * @param deceleration 每步速度衰减量（px/步²）；非正按 1 收口，防零衰减空转。
         * @param maxSteps 步数上限；越过上限即停。
         * @param maxOffset 纸带可滚动末端（含）；落点钳入 [0, maxOffset]。
         */
        fun fling(
            startOffset: Int,
            velocity: Int,
            deceleration: Int,
            maxSteps: Int = DEFAULT_MAX_STEPS,
            maxOffset: Int,
        ): ScrollThrow {
            val ceiling = maxOffset.coerceAtLeast(0)
            val safeStart = startOffset.coerceIn(0, ceiling)
            if (velocity == 0 || maxSteps <= 0) {
                return ScrollThrow(safeStart, 0)
            }
            val decay = deceleration.takeIf { it > 0 } ?: 1
            val direction = if (velocity > 0) 1 else -1
            var speed = if (velocity < 0) -velocity else velocity
            var offset = safeStart
            var steps = 0

            while (steps < maxSteps && speed > 0) {
                val stepDistance = speed
                speed = (speed - decay).coerceAtLeast(0)
                offset += direction * stepDistance
                steps += 1
                if (offset <= 0) {
                    offset = 0
                    break
                }
                if (offset >= ceiling) {
                    offset = ceiling
                    break
                }
            }
            return ScrollThrow(offset.coerceIn(0, ceiling), steps)
        }
    }
}
