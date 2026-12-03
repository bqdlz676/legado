package io.legado.app.core.text.layout.gesture

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 一次触摸序列判出的手势类别；[NONE] 表示未命中任何可解释手势，不抛、不猜默认意图。
 */
enum class Gesture {
    TAP,
    DOUBLE_TAP,
    LONG_PRESS,
    SWIPE_HORIZONTAL,
    SWIPE_VERTICAL,
    NONE,
}

/**
 * 判定阈值；全部以 px / ms 计，不写百分比。集中一处便于调手感，调用方可整体注入覆盖。
 *
 * @param tapMaxDurationMillis 轻点时长上限：按住超过此时长不再记轻点。
 * @param tapMaxMovementPx 轻点位移容差：相对起点最大偏移超过此值不算轻点。
 * @param longPressMinDurationMillis 长按时长下限：按住满此时长且未漂移才记长按。
 * @param longPressMaxMovementPx 长按位移容差：按住期间偏移超过此值转滑动判定。
 * @param swipeMinDistancePx 滑动距离下限：首末跨度达到此值才主张滑动。
 * @param doubleTapIntervalMillis 双击间隔上限：两次轻点起手时刻差在此内才配双击。
 * @param doubleTapProximityPx 双击邻近半径：两次落点距离在此内才配双击。
 * @param axisTieTolerancePx 主轴容差：横 / 竖位移差在此内视为两轴可主张，标歧义。
 */
data class GestureThresholds(
    val tapMaxDurationMillis: Long = 250L,
    val tapMaxMovementPx: Float = 10f,
    val longPressMinDurationMillis: Long = 400L,
    val longPressMaxMovementPx: Float = 12f,
    val swipeMinDistancePx: Float = 64f,
    val doubleTapIntervalMillis: Long = 300L,
    val doubleTapProximityPx: Float = 32f,
    val axisTieTolerancePx: Float = 4f,
)

/**
 * 判定结论：手势类别、落点区位、是否触边、是否歧义，以及中性方向位移。
 *
 * 〔歧义口径〕双阈值同时满足即标歧义：
 * - 横 / 竖主轴位移差在 [GestureThresholds.axisTieTolerancePx] 内且过滑动距离阈值，
 *   两轴都可主张；
 * - 相对起点偏移本在轻点容差内，首末跨度却已过滑动阈值（抖动拖拽）。
 * 歧义不改首选类别，只留痕交统计与上层取舍。
 *
 * 〔触边口径〕起点落在上下热区即触边；供策略层区分「翻页」与「调光 / 系统手势」，
 * 判定器本身不解释动作。
 */
data class Classification(
    val gesture: Gesture,
    val zone: GestureZone,
    val edgeTouch: Boolean,
    val ambiguous: Boolean,
    val dx: Float,
    val dy: Float,
)

/**
 * 触点序列 → 阅读动作前的纯判定器（core 纯 JVM，不起定时器、不读全局时钟、不调平台 API）。
 *
 * 〔判定顺序·冻结〕先长按，再滑动，最后轻点；顺序即互斥口径，后一类不得翻前一类的案。
 * 双击靠跨段状态：保留上一次轻点的落点与时刻，下一段轻点落在此间隔与邻近半径内即配双击。
 *
 * 〔非法口径〕空段、时间戳倒流、坐标非有限，一律落 [Gesture.NONE]，不抛空指针、不静默降级。
 */
class GestureClassifier(
    private val thresholds: GestureThresholds = GestureThresholds(),
    private val zone: GestureZoneCalculator = GestureZoneCalculator(),
) {

    /** 上一次成功轻点的落点；配成双击后清空，第三击重新起算。 */
    private var lastTap: TouchPoint? = null

    /**
     * 判定一段触摸序列。[width] / [height] 为视口尺寸（px），供区位与热区划分。
     */
    fun classify(track: TouchTrack?, width: Float, height: Float): Classification {
        if (track == null) {
            return Classification(Gesture.NONE, GestureZone.MIDDLE, edgeTouch = false, ambiguous = false, dx = 0f, dy = 0f)
        }

        val zone = zone.zoneOf(track.start.x, track.start.y, width, height)
        val edgeTouch = zone == GestureZone.TOP_EDGE || zone == GestureZone.BOTTOM_EDGE
        val dur = track.durationMillis
        val move = track.maxOffsetPx
        val span = track.spanPx
        val dx = track.dx
        val dy = track.dy

        if (dur < 0L || !dx.isFinite() || !dy.isFinite()) {
            return Classification(Gesture.NONE, zone, edgeTouch, ambiguous = false, dx, dy)
        }

        // 1. 长按：时长够且按住未漂移。
        if (dur >= thresholds.longPressMinDurationMillis &&
            move <= thresholds.longPressMaxMovementPx
        ) {
            lastTap = null
            return Classification(Gesture.LONG_PRESS, zone, edgeTouch, ambiguous = false, dx, dy)
        }

        // 2. 滑动：首末跨度过阈值；主轴按 |dx| 与 |dy| 比。
        if (span >= thresholds.swipeMinDistancePx) {
            val absDx = abs(dx)
            val absDy = abs(dy)
            val axisTie = abs(absDx - absDy) <= thresholds.axisTieTolerancePx
            val wiggle = move <= thresholds.tapMaxMovementPx
            val gesture = if (absDx > absDy) Gesture.SWIPE_HORIZONTAL else Gesture.SWIPE_VERTICAL
            return Classification(gesture, zone, edgeTouch, ambiguous = axisTie || wiggle, dx, dy)
        }

        // 3. 轻点：时长短、位移小；与上一轻点构成双击。
        if (dur <= thresholds.tapMaxDurationMillis && move <= thresholds.tapMaxMovementPx) {
            val prev = lastTap
            val paired = prev != null &&
                track.start.timestampMillis - prev.timestampMillis <= thresholds.doubleTapIntervalMillis &&
                hypot(track.start.x - prev.x, track.start.y - prev.y) <= thresholds.doubleTapProximityPx
            if (paired) {
                lastTap = null
                return Classification(Gesture.DOUBLE_TAP, zone, edgeTouch, ambiguous = false, dx, dy)
            }
            lastTap = track.end
            return Classification(Gesture.TAP, zone, edgeTouch, ambiguous = false, dx, dy)
        }

        // 4. 其余：时长过长或漂移不足滑动距离，未命中；不主张任何手势。
        return Classification(Gesture.NONE, zone, edgeTouch, ambiguous = false, dx, dy)
    }
}
