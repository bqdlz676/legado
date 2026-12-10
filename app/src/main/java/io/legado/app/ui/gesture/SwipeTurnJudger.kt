package io.legado.app.ui.gesture

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 阅读页滑动翻页方向纯函数裁决器（ui 层功能内核，零 android / androidx import）。
 *
 * 〔定位〕消费 [SwipeTurnState] 类型面：一次单指按下到抬起的两端点 + 时长毫秒 + 注入阈值，
 * 收口为封闭 [SwipeTurnOutcome]。不读时钟、不起定时器、不取随机数、不调平台 API；动画、
 * 震动、翻页曲线全部归接线层 / 渲染层，本件只给方向结论与几何留痕。
 *
 * 〔判定顺序·冻结〕阈值闸 → 坐标有限闸 → 时长闸 → 起终点重合闸 → 主轴 / 速度
 * 折算 → 过阈闸 → 方向分发。闸别顺序即互斥口径：前一闸命中即终结，后一类不得翻前一类的案。
 *
 * 〔方向口径〕滑动以主轴（|dx| ≥ |dy|）为准：横向左滑（dx < 0）= 前向，右滑（dx > 0）=
 * 后向；纵向滑动归 [SwipeTurnOutcome.VerticalDrag]，本件不判卷轴滚动。横排 / 竖排镜像归
 * 接线层解释，本件只带中性方向。
 *
 * 〔纯度承诺〕纯函数、确定性：同输入两次调用结论与留痕逐字段一致；不就地改动入参；非法 /
 * 残缺输入落封闭 sealed 分支，禁 `null` 兜底、禁静默降级、禁裸抛运行时异常。
 */
object SwipeTurnJudger {

    /**
     * 默认距离阈值（像素）：起终点直线距离达到此值才构成可翻页滑动。
     *
     * 兜底锚点：core 序列分类器 `core/src/main/java/io/legado/app/core/gesture/
     * PageTurnGestureClassifier.kt:37` `SWIPE_MIN_DISTANCE_PX = 64.0`；规格切片未单列
     * 滑动距离线，本件与之取同一兜底值，阈值本身仍可由 [SwipeThreshold] 注入覆盖。
     */
    const val DEFAULT_DISTANCE_PX: Double = 64.0

    /**
     * 默认速度阈值（px/ms）：距离不足距离阈值但平均速度达到此值仍构成滑动。
     *
     * 兜底锚点：`PageTurnGestureClassifier.kt:40` `SWIPE_MIN_VELOCITY_PX_PER_MS = 0.35`；
     * 规格未给速度线，沿用同一兜底值，B 段可按真实触摸样本复核。
     */
    const val DEFAULT_VELOCITY_PER_MS: Double = 0.35

    /** 默认阈值组合：距离 / 速度两条线同上兜底锚点；接线层可按版面另传 [SwipeThreshold]。 */
    val DEFAULT_THRESHOLD: SwipeThreshold = SwipeThreshold(
        distancePx = DEFAULT_DISTANCE_PX,
        velocityPerMs = DEFAULT_VELOCITY_PER_MS,
    )

    /**
     * 裁决一次单指两端点滑动。
     *
     * @param start 起点（按下端点）
     * @param end 终点（抬起端点）
     * @param durationMillis 持续时长（毫秒，显式传入；本件不读系统时钟）；负 / 零按边界态拒入
     * @param threshold 距离 / 速度阈值；非法取值落 [SwipeTurnOutcome.InvalidThreshold]
     */
    fun judge(
        start: SwipePoint,
        end: SwipePoint,
        durationMillis: Long,
        threshold: SwipeThreshold,
    ): SwipeTurnOutcome {
        // 闸 1：阈值非法——距离阈值须有限且 > 0，速度阈值须有限且 ≥ 0；先于一切几何检查拒入。
        val thresholdIssue = validateThreshold(threshold)
        if (thresholdIssue != null) {
            return SwipeTurnOutcome.InvalidThreshold(threshold = threshold, reason = thresholdIssue)
        }

        // 闸 2：坐标非有限——NaN / 无穷不进几何计算，速度与方向均不可算。
        if (!isFinitePoint(start) || !isFinitePoint(end)) {
            val residue = buildResidue(start, end, durationMillis, velocityComputable = false)
            return SwipeTurnOutcome.VelocityUnavailable(
                reason = "端点坐标非有限（NaN / 无穷），位移与速度不可算",
                residue = residue,
            )
        }

        // 闸 3：时长为负——时序倒流，速度符号 / 大小都不成立；时长为 0 另立零时长态。
        if (durationMillis < 0L) {
            val residue = buildResidue(start, end, durationMillis, velocityComputable = false)
            return SwipeTurnOutcome.VelocityUnavailable(
                reason = "持续时长为负：$durationMillis ms（时序倒流，速度不可算）",
                residue = residue,
            )
        }
        if (durationMillis == 0L) {
            return SwipeTurnOutcome.ZeroDuration(
                durationMillis = durationMillis,
                reason = "持续时长为 0 ms，速度折算无分母，不定向",
            )
        }

        val residue = buildResidue(start, end, durationMillis, velocityComputable = true)

        // 闸 4：起终点逐分量重合（位移为零）——静止落点，不定向，按未过阈停留。
        if (start.x == end.x && start.y == end.y) {
            return SwipeTurnOutcome.CoincidentEndpoints(residue)
        }

        // 闸 5：过阈判定——距离达标，或速度达标，二者任一即构成滑动。
        val reachedByDistance = residue.distance >= threshold.distancePx
        val reachedByVelocity = residue.velocityPerMs >= threshold.velocityPerMs
        if (!reachedByDistance && !reachedByVelocity) {
            return SwipeTurnOutcome.BelowThreshold(residue)
        }

        return when (residue.axis) {
            SwipeAxis.VERTICAL -> SwipeTurnOutcome.VerticalDrag(residue)
            SwipeAxis.NONE -> SwipeTurnOutcome.BelowThreshold(residue)
            SwipeAxis.HORIZONTAL -> when {
                residue.displacementX < 0.0 -> SwipeTurnOutcome.ForwardTurn(residue)
                residue.displacementX > 0.0 -> SwipeTurnOutcome.BackwardTurn(residue)
                // 横向主轴但 dx 为 0 不可能成立（主轴由 |dx| ≥ |dy| 推出），兜底归未过阈。
                else -> SwipeTurnOutcome.BelowThreshold(residue)
            }
        }
    }

    /** 阈值校验：合法返回 `null`；非法返回原因短句。纯函数，不改阈值入参。 */
    private fun validateThreshold(threshold: SwipeThreshold): String? {
        if (!threshold.distancePx.isFinite() || threshold.distancePx <= 0.0) {
            return "距离阈值非法：${threshold.distancePx}（须为有限正数）"
        }
        if (!threshold.velocityPerMs.isFinite() || threshold.velocityPerMs < 0.0) {
            return "速度阈值非法：${threshold.velocityPerMs}（须为有限非负数）"
        }
        return null
    }

    /** 端点坐标是否全部有限。 */
    private fun isFinitePoint(point: SwipePoint): Boolean =
        point.x.isFinite() && point.y.isFinite()

    /**
     * 拼几何留痕：起终点、净位移、距离、速度、时长、主轴、中性方向。
     * 速度不可算时速度记占位 0.0，[SwipeResidue.velocityComputable] 置 false，不除零。
     */
    private fun buildResidue(
        start: SwipePoint,
        end: SwipePoint,
        durationMillis: Long,
        velocityComputable: Boolean,
    ): SwipeResidue {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val distance = hypot(dx, dy)
        val velocity = if (velocityComputable && durationMillis > 0L) {
            distance / durationMillis.toDouble()
        } else {
            0.0
        }
        val axis = when {
            dx == 0.0 && dy == 0.0 -> SwipeAxis.NONE
            abs(dx) >= abs(dy) -> SwipeAxis.HORIZONTAL
            else -> SwipeAxis.VERTICAL
        }
        val direction = when {
            axis == SwipeAxis.HORIZONTAL && dx < 0.0 -> SwipeTurnDirection.FORWARD
            axis == SwipeAxis.HORIZONTAL && dx > 0.0 -> SwipeTurnDirection.BACKWARD
            else -> SwipeTurnDirection.NEUTRAL
        }
        return SwipeResidue(
            start = start,
            end = end,
            displacementX = dx,
            displacementY = dy,
            distance = distance,
            durationMillis = durationMillis,
            velocityPerMs = velocity,
            velocityComputable = velocityComputable,
            axis = axis,
            direction = direction,
        )
    }
}
