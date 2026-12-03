package io.legado.app.core.text.layout.gesture

import kotlin.math.hypot

/**
 * 单指采样点：触点坐标、采样时刻（毫秒）与触点编号。
 *
 * 纯不可变值对象；坐标单位与视口同系（px），本件不做 px / dp 换算，不读平台事件、
 * 不取全局时钟。多指场景下同一 [pointerId] 的采样归入同一段 [TouchTrack]。
 *
 * @property pointerId 触点编号；分组由调用方完成，本件不做异编号混段拆分。
 */
data class TouchPoint(
    val x: Float,
    val y: Float,
    val timestampMillis: Long,
    val pointerId: Int,
)

/**
 * 同一根手指在一次按下 → 抬起之间的一段采样序列。
 *
 * 〔留痕口径〕只给首末点、总位移（末 − 首向量与模长）、时长、相对起点的最大偏移；
 * 判定器按这些派生量下结论，不回看原始采样的中间抖动。序列为空时 [from] 返 `null`，
 * 调用方不得拿空段当手势。
 *
 * 〔时间口径〕时长 = 末点 − 首点时间戳；调用方须保证时间戳单调不减。倒流序列本件不钳制，
 * 交判定器按非法输入落 NONE，不猜意图。
 */
data class TouchTrack(
    val pointerId: Int,
    val start: TouchPoint,
    val end: TouchPoint,
    val points: List<TouchPoint>,
) {

    /** 水平总位移（末 − 首，px）。 */
    val dx: Float get() = end.x - start.x

    /** 竖直总位移（末 − 首，px）。 */
    val dy: Float get() = end.y - start.y

    /** 按住时长（ms）；时间戳倒流时为负，判定器据此判非法。 */
    val durationMillis: Long get() = end.timestampMillis - start.timestampMillis

    /** 相对起点的最大欧氏偏移（px）；遍历全部采样取上确界，供长按 / 轻点容差判定。 */
    val maxOffsetPx: Float by lazy {
        var best = 0f
        for (p in points) {
            val d = hypot(p.x - start.x, p.y - start.y)
            if (d > best) best = d
        }
        best
    }

    /** 首末直线位移模长（px）；滑动距离阈值按此量。 */
    val spanPx: Float get() = hypot(dx, dy)

    companion object {

        /**
         * 由采样序列拼段；空序列返 `null`。
         * 异编号混段不拆——调用方须先按 [TouchPoint.pointerId] 分组再入段。
         */
        fun from(points: List<TouchPoint>): TouchTrack? {
            if (points.isEmpty()) return null
            val first = points.first()
            val last = points.last()
            return TouchTrack(
                pointerId = first.pointerId,
                start = first,
                end = last,
                points = points,
            )
        }
    }
}
