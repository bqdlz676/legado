package io.legado.app.core.gesture

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.isFinite

/**
 * 翻页手势判定器（core 纯 JVM · 一次触摸序列 → 封闭手势结论）。
 *
 * 〔为什么存在〕阅读页的翻页 / 轻点 / 长按若由 Compose 手势层各自判一遍，阈值与
 * 互斥口径会散落在视觉代码里；本件把「一次单指触摸序列」收口为一层纯判定：输入
 * 不可变采样列表 + 视口宽，输出封闭 [GestureOutcome]，不读全局时钟、不起定时器、
 * 不取随机数、不调平台 API。动画、震动、翻页曲线全部归接线层 / 渲染层，本件只给
 * 结论与几何留痕。
 *
 * 〔判定顺序·冻结〕先长按（按住 ≥ [LONG_PRESS_DURATION_MILLIS] 且位移 <
 * [LONG_PRESS_MAX_MOVEMENT_PX]），再滑动（距离 ≥ [SWIPE_MIN_DISTANCE_PX] 或速度 ≥
 * [SWIPE_MIN_VELOCITY_PX_PER_MS]），最后轻点三分区（左 1/3 / 中 1/3 / 右 1/3，
 * 分界点归中区）。顺序即互斥口径：后一类不得翻前一类的案。
 *
 * 〔方向口径〕滑动以主轴（|dx| ≥ |dy|）为准：横向左滑 = 下一页，右滑 = 上一页；
 * 纵向滑动归 [GestureOutcome.DragBelowThreshold] 并注明主纵，core 不判卷轴滚动。
 * 横排 / 竖排镜像归接线层解释，本件只带中性方向。
 *
 * 〔边界口径〕空序列、坐标非有限、时间戳倒流、序列未闭合（只有按下没有抬起）、
 * 屏宽非法、事件超量，各落独立 sealed 分支并留痕，禁 `null`、禁静默降级、禁猜
 * 默认意图。纯度闸 `data_scripts/check-core-purity.py` 机械判 android / ui 反向依赖。
 */
object PageTurnGestureClassifier {

    /** 长按时长阈值（毫秒）：规格未给数字，取常用 400ms 兜底；按住满此时长且位移在容差内才判长按。 */
    const val LONG_PRESS_DURATION_MILLIS: Long = 400L

    /** 长按位移容差（px）：按住期间相对起点的最大位移不得超过此值，超过即不算长按而转滑动判定。 */
    const val LONG_PRESS_MAX_MOVEMENT_PX: Double = 12.0

    /** 滑动距离阈值（px）：起终点直线距离达到此值，或速度达到 [SWIPE_MIN_VELOCITY_PX_PER_MS]，才判滑动。 */
    const val SWIPE_MIN_DISTANCE_PX: Double = 64.0

    /** 滑动速度阈值（px/ms）：距离不足距离阈值但速度够快，仍判滑动；规格未给数字，取 0.35 兜底。 */
    const val SWIPE_MIN_VELOCITY_PX_PER_MS: Double = 0.35

    /** 轻点位移容差（px）：起终点直线距离小于此值且未构成长按 / 滑动，才按落点分三轻点区。 */
    const val TAP_MAX_TOLERANCE_PX: Double = 16.0

    /** 序列事件上限：超过即判 [GestureOutcome.EventOverflow]，防脏序列（掌根连点、误触流）拖垮判定。 */
    const val MAX_EVENTS: Int = 512

    /** 单次触摸相位；生命周期必须 DOWN → MOVE* → UP / CANCEL，跳阶段按未闭合处理。 */
    enum class TouchPhase {
        /** 按下：手势起点，为后续 MOVE / UP 提供落点锚点。 */
        DOWN,

        /** 移动：按下后的轨迹采样；无前置 DOWN 属序列缺锚点。 */
        MOVE,

        /** 抬起：手势终点；缺 UP 的序列落未闭合分支。 */
        UP,

        /** 系统取消：手势被打断（滚屏拦截 / 遮罩 / 来电等），按显式取消处置。 */
        CANCEL,
    }

    /** 单次触摸采样（不可变纯数据；判定函数只读它，不就地改字段）。 */
    data class TouchEvent(
        /** 触点相位，标识该采样处在生命周期哪一段。 */
        val phase: TouchPhase,
        /** 触点横坐标（视口像素，须有限；NaN / 无穷由拒入分支接住）。 */
        val x: Double,
        /** 触点纵坐标（视口像素，须有限）。 */
        val y: Double,
        /** 采样时刻（毫秒时间戳，单调不减；由入参显式传入，本件不读系统时钟）。 */
        val timestampMillis: Long,
    )

    /** 手势主轴；NONE 用于静止轻点 / 位移为零的未过阈拖拽。 */
    enum class Axis {
        /** 横向主轴：|dx| ≥ |dy| 且位移非零。 */
        HORIZONTAL,

        /** 纵向主轴：|dy| > |dx| 且位移非零。 */
        VERTICAL,

        /** 位移为零，无主轴。 */
        NONE,
    }

    /** 判定留痕几何量：识别态结论一律携带，接线层回放轨迹与单测断言位移 / 速度都靠它。 */
    data class GestureResidue(
        /** 入参事件条数（含被拒入分支前的原始计数）。 */
        val eventCount: Int,
        /** 起点横坐标（首个 DOWN 采样）。 */
        val startX: Double,
        /** 起点纵坐标。 */
        val startY: Double,
        /** 终点横坐标（最后一个采样）。 */
        val endX: Double,
        /** 终点纵坐标。 */
        val endY: Double,
        /** 横向净位移 = endX - startX，左滑为负。 */
        val displacementX: Double,
        /** 纵向净位移 = endY - startY。 */
        val displacementY: Double,
        /** 起终点直线距离（px），长按 / 轻点容差与滑动距离阈值都对它判。 */
        val distance: Double,
        /** 平均速度（px/ms）= distance / 持续时长；时长为 0 时记 0，不除零。 */
        val velocityPxPerMs: Double,
        /** 持续时长（毫秒）= 末采样时刻 - 首采样时刻。 */
        val durationMillis: Long,
        /** 位移主轴，供接线层区分横向翻页与纵向拖拽。 */
        val mainAxis: Axis,
    )

    /** 手势结论封闭集合：识别态八类 + 拒入态若干；任何分支都不许返回 `null`。 */
    sealed interface GestureOutcome {

        /** 翻下一页：横向左滑（dx < 0）且达滑动阈值；方向中性，横排 / 竖排镜像归接线层解释。 */
        data class NextPage(val residue: GestureResidue) : GestureOutcome

        /** 翻上一页：横向右滑（dx > 0）且达滑动阈值。 */
        data class PrevPage(val residue: GestureResidue) : GestureOutcome

        /** 轻点左侧 1/3 热区；tapX / tapY 为落点坐标，留痕供边缘误触校准。 */
        data class TapLeft(val tapX: Double, val tapY: Double, val residue: GestureResidue) : GestureOutcome

        /** 轻点中间 1/3 热区；两条分界中线都归中区，避免边界点被左右热区抢。 */
        data class TapCenter(val tapX: Double, val tapY: Double, val residue: GestureResidue) : GestureOutcome

        /** 轻点右侧 1/3 热区。 */
        data class TapRight(val tapX: Double, val tapY: Double, val residue: GestureResidue) : GestureOutcome

        /** 长按：按住满长按时长且全程位移在长按容差内；用于起选中 / 弹菜单，不触发翻页。 */
        data class LongPress(val residue: GestureResidue) : GestureOutcome

        /** 拖拽未过阈：位移 / 速度未达滑动阈值，或纵向滑被本件拦下；mainAxis 注明主横 / 主纵 / 无主轴。 */
        data class DragBelowThreshold(val mainAxis: Axis, val residue: GestureResidue) : GestureOutcome

        /** 取消：序列含 CANCEL 相位（系统打断）；reason 留痕打断来源，接线层据此撤销进行中的手势。 */
        data class Cancelled(val reason: String, val residue: GestureResidue) : GestureOutcome

        /** 入参非法：屏宽 ≤ 0 或非有限；reason 记非法取值，不猜默认视口宽。 */
        data class InvalidInput(val reason: String) : GestureOutcome

        /** 序列超量：事件条数超过 [MAX_EVENTS]；count 为实际条数，避免脏序列被静默截断。 */
        data class EventOverflow(val count: Int, val maxAllowed: Int) : GestureOutcome

        /** 空序列：没有任何采样；接线层不得据此触发任何手势。 */
        object EmptySequence : GestureOutcome

        /** 坐标非有限：index 为首个 NaN / 无穷采样下标；reason 记非法坐标分量。 */
        data class CoordinateNonFinite(val index: Int, val reason: String) : GestureOutcome

        /** 时间戳倒流：index 为晚到却更早的采样下标；prevMillis / timestampMillis 记两刻值供排查。 */
        data class TimestampReversed(val index: Int, val prevMillis: Long, val timestampMillis: Long) : GestureOutcome

        /** 序列未闭合：只有按下 / 移动而无抬起（也无取消）；residue 保留已采到的几何量，等后续采样。 */
        data class IncompleteSequence(val reason: String, val residue: GestureResidue) : GestureOutcome
    }

    /**
     * 判定一次单指触摸序列。
     *
     * 纯函数、确定性：同输入两次调用结论与留痕逐字段一致；不读时钟、不调平台 API。
     *
     * @param events 触摸采样序列（不可变列表）；相位、坐标、时间戳口径见 [TouchEvent]
     * @param screenWidth 视口宽（px），用于切左 / 中 / 右三轻点区；≤ 0 落 [GestureOutcome.InvalidInput]
     */
    fun classify(events: List<TouchEvent>, screenWidth: Double): GestureOutcome {
        // 闸 1：屏宽非法——视口都不存在，三分区无从切，先于一切序列检查拒入。
        if (!screenWidth.isFinite() || screenWidth <= 0.0) {
            return GestureOutcome.InvalidInput("屏宽非法：$screenWidth（须为有限正数）")
        }
        // 闸 2：序列超量——上限集中在 [MAX_EVENTS]，防止脏流撑爆判定。
        if (events.size > MAX_EVENTS) {
            return GestureOutcome.EventOverflow(events.size, MAX_EVENTS)
        }
        // 闸 3：空序列——没有采样就没有手势，不猜默认轻点。
        if (events.isEmpty()) {
            return GestureOutcome.EmptySequence
        }
        // 闸 4：坐标非有限——NaN / 无穷不进几何计算，先定位首个坏采样。
        for (i in events.indices) {
            val e = events[i]
            if (!e.x.isFinite() || !e.y.isFinite()) {
                return GestureOutcome.CoordinateNonFinite(i, "第 $i 个采样坐标非有限：x=${e.x}, y=${e.y}")
            }
        }
        // 闸 5：时间戳单调不减——倒流说明采样错乱，不按时序拼位移。
        for (i in 1 until events.size) {
            if (events[i].timestampMillis < events[i - 1].timestampMillis) {
                return GestureOutcome.TimestampReversed(
                    index = i,
                    prevMillis = events[i - 1].timestampMillis,
                    timestampMillis = events[i].timestampMillis,
                )
            }
        }

        val residue = buildResidue(events)

        // 闸 6：系统取消——CANCEL 一旦出现，整段按取消处置，先于生命周期锚点检查，
        // 否则首相位即 CANCEL 的序列会被误判成「缺按下锚点」。
        val cancelIndex = events.indexOfFirst { it.phase == TouchPhase.CANCEL }
        if (cancelIndex >= 0) {
            return GestureOutcome.Cancelled("第 $cancelIndex 个采样为系统取消相位", residue)
        }
        // 闸 7：生命周期——首采样必须是 DOWN；否则序列缺按下锚点，按未闭合留痕。
        if (events.first().phase != TouchPhase.DOWN) {
            return GestureOutcome.IncompleteSequence("首采样相位为 ${events.first().phase}，缺按下锚点", residue)
        }
        // 闸 8：未闭合——末尾既不是 UP 也不是 CANCEL，手势还在进行中，留已采几何量等待后续采样。
        if (events.last().phase != TouchPhase.UP) {
            return GestureOutcome.IncompleteSequence("末采样相位为 ${events.last().phase}，缺少抬起", residue)
        }

        // 判定 1：长按——时长达标且全程贴住起点；先于滑动，避免长按抖动被误判成慢滑。
        if (isLongPress(events, residue)) {
            return GestureOutcome.LongPress(residue)
        }

        // 判定 2：滑动——距离或速度达阈值；纵向滑本件不翻页，归未过阈并注明主纵。
        val isSwipe = residue.distance >= SWIPE_MIN_DISTANCE_PX ||
            residue.velocityPxPerMs >= SWIPE_MIN_VELOCITY_PX_PER_MS
        if (isSwipe) {
            return when (residue.mainAxis) {
                Axis.HORIZONTAL -> when {
                    residue.displacementX < 0.0 -> GestureOutcome.NextPage(residue)
                    residue.displacementX > 0.0 -> GestureOutcome.PrevPage(residue)
                    // 横向主轴但 dx 为 0 不可能成立（主轴由 |dx| ≥ |dy| 推出），兜底归未过阈。
                    else -> GestureOutcome.DragBelowThreshold(Axis.HORIZONTAL, residue)
                }
                Axis.VERTICAL -> GestureOutcome.DragBelowThreshold(Axis.VERTICAL, residue)
                Axis.NONE -> GestureOutcome.DragBelowThreshold(Axis.NONE, residue)
            }
        }

        // 判定 3：轻点三分区——位移在轻点容差内；分界点归中区。
        if (residue.distance < TAP_MAX_TOLERANCE_PX) {
            return tapZone(events.last().x, screenWidth, residue)
        }

        // 兜底：既非长按、又未达滑动阈值、位移超出轻点容差 → 拖拽未过阈。
        return GestureOutcome.DragBelowThreshold(residue.mainAxis, residue)
    }

    /** 拼几何留痕：起终点、净位移、距离、速度、时长、主轴；时长为 0 时速度记 0，不除零。 */
    private fun buildResidue(events: List<TouchEvent>): GestureResidue {
        val start = events.first()
        val end = events.last()
        val dx = end.x - start.x
        val dy = end.y - start.y
        val distance = hypot(dx, dy)
        val duration = end.timestampMillis - start.timestampMillis
        val velocity = if (duration > 0L) distance / duration.toDouble() else 0.0
        val mainAxis = when {
            dx == 0.0 && dy == 0.0 -> Axis.NONE
            abs(dx) >= abs(dy) -> Axis.HORIZONTAL
            else -> Axis.VERTICAL
        }
        return GestureResidue(
            eventCount = events.size,
            startX = start.x,
            startY = start.y,
            endX = end.x,
            endY = end.y,
            displacementX = dx,
            displacementY = dy,
            distance = distance,
            velocityPxPerMs = velocity,
            durationMillis = duration,
            mainAxis = mainAxis,
        )
    }

    /** 长按判据：持续时长 ≥ 长按时长阈值，且每个采样相对起点的位移都在长按容差内。 */
    private fun isLongPress(events: List<TouchEvent>, residue: GestureResidue): Boolean {
        if (residue.durationMillis < LONG_PRESS_DURATION_MILLIS) return false
        val start = events.first()
        return events.all { e ->
            hypot(e.x - start.x, e.y - start.y) < LONG_PRESS_MAX_MOVEMENT_PX
        }
    }

    /** 轻点分区：左 [0, w/3)、中 [w/3, 2w/3]、右 (2w/3, w]；两条中线都归中区。 */
    private fun tapZone(tapX: Double, screenWidth: Double, residue: GestureResidue): GestureOutcome {
        val third = screenWidth / 3.0
        val tapY = residue.endY
        return when {
            tapX < third -> GestureOutcome.TapLeft(tapX, tapY, residue)
            tapX > 2.0 * third -> GestureOutcome.TapRight(tapX, tapY, residue)
            else -> GestureOutcome.TapCenter(tapX, tapY, residue)
        }
    }
}
