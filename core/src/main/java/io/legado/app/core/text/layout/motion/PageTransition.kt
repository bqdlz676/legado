package io.legado.app.core.text.layout.motion

/**
 * 翻页过渡信封：进度 0..1 与方向 → 新旧两页各自的轴向位移与透明度。
 *
 * 坐标口径：位移沿翻页轴向，正方向为「下一页进入侧」；[oldOffset] 是起始页位移，
 * [newOffset] 是目标页位移，幅度按上层注入的行程 [travel] 折算（默认 1，可接视口宽分数）。
 * 本件只算信封数值，不接手势、不计时；快滑时手势层按本结果逐帧插值，不在帧内重算几何，
 * 避免手势一快两页位置互搏而抖。
 *
 * @property progress 已钳入 0..1 的过渡进度。
 * @property direction 翻页方向：向前到下一页 / 向后回上一页。
 * @property oldOffset 起始页轴向位移；退出侧为负、回卷侧为正，见 [Direction]。
 * @property newOffset 目标页轴向位移；进入侧在进度 0 时离屏，进度 1 时归 0。
 * @property oldAlpha 起始页透明度信封：1 渐隐到 0。
 * @property newAlpha 目标页透明度信封：0 渐显到 1。
 * @property clamped 原始进度越界（含非有限值）被钳回 0..1 时为 true。
 */
data class PageTransition(
    val progress: Float,
    val direction: Direction,
    val oldOffset: Float,
    val newOffset: Float,
    val oldAlpha: Float,
    val newAlpha: Float,
    val clamped: Boolean,
) {
    enum class Direction { FORWARD, BACKWARD }

    companion object {
        /**
         * 按进度与方向拆出两页的位移 / 透明度信封。
         *
         * @param progress 过渡进度实数；越界或非有限值钳入 0..1 并标 [clamped]。
         * @param direction 翻页方向。
         * @param travel 满行程位移（与上层坐标系同单位）；负值按 0 收口，防反向行程。
         */
        fun of(progress: Float, direction: Direction, travel: Float = 1f): PageTransition {
            val finite = progress.isFinite()
            val clamped = !finite || progress < 0f || progress > 1f
            val p = if (finite) progress.coerceIn(0f, 1f) else 0f
            val safeTravel = travel.coerceAtLeast(0f)
            val sign = if (direction == Direction.FORWARD) -1f else 1f

            val oldOffset = sign * p * safeTravel
            val newOffset = -sign * (1f - p) * safeTravel
            return PageTransition(
                progress = p,
                direction = direction,
                oldOffset = oldOffset,
                newOffset = newOffset,
                oldAlpha = 1f - p,
                newAlpha = p,
                clamped = clamped,
            )
        }
    }
}
