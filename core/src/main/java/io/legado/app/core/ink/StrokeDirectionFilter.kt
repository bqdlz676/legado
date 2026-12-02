package io.legado.app.core.ink

import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 起笔方向校验与折返抑制纯函数裁决器（core 侧纯 JVM：只做相邻点方向夹角、步长与抖动半径
 * 判定，不引 Android / ui 类型，不抛检查异常，所有边界进 [DirectionResult] sealed 分支）。
 *
 * 〔口径〕入口 [evaluate]：配置闸 → 点数闸 → 非有限值闸 → 时间倒序闸 → 逐点方向 / 步长判定。
 * 同一入参逐次复现同一结论，不持有可变成员、不读系统时钟；结果点列严格保输入序，剔除计数
 * 按原因分类，不依赖 hash 序。折返判定走相邻两段向量夹角（闭区间，≥ 阈值判折返）；抖动合并
 * 要求步长小于最小步长且落在抖动半径内；首点与末点永不被剔除。
 *
 * 〔校验顺序〕配置非法 → 点数不足 → 坐标非有限 → 时间戳倒序 → 抖动合并闸 → 折返夹角闸 →
 * 保留并入里程。任一闸未过即落对应 sealed 分支，非法输入原值随拒绝态回显，不静默夹取、
 * 不裸抛、不留空白态。
 */
object StrokeDirectionFilter {

    /**
     * 对一笔触点列做方向校验与折返抑制，返回封闭结论。
     *
     * @param points 待校验采样点列；顺序即触点上报顺序，本件保序输出。
     * @param config 方向阈值配置；非法配置落 [DirectionRejectionReason.CONFIG_INVALID]。
     * @return 三分支之一：[DirectionResult.Accepted] 无剔除、[DirectionResult.Filtered]
     *         有剔除且带原因计数、[DirectionResult.Rejected] 准入非法。
     */
    fun evaluate(
        points: List<DirectionSample>,
        config: DirectionConfig = DirectionConfig.Default,
    ): DirectionResult {
        if (!isConfigValid(config)) {
            return DirectionResult.Rejected(
                reason = DirectionRejectionReason.CONFIG_INVALID,
                detail = "方向配置非法：夹角须 ∈ [0,180]，步长 / 半径须为非负有限值，原值未被采纳",
                index = -1,
                retained = emptyList(),
            )
        }
        if (points.size < 2) {
            return DirectionResult.Rejected(
                reason = DirectionRejectionReason.TOO_FEW_POINTS,
                detail = "点数不足：${points.size} 点 < 2，无法构成线段做方向判定",
                index = points.size,
                retained = emptyList(),
            )
        }
        points.forEachIndexed { index, point ->
            if (!point.x.isFinite() || !point.y.isFinite()) {
                return DirectionResult.Rejected(
                    reason = DirectionRejectionReason.NON_FINITE_COORD,
                    detail = "坐标非有限：下标 $index，x=${point.x}, y=${point.y}",
                    index = index,
                    retained = points.take(index),
                )
            }
        }
        val timeRegression = findTimeRegression(points)
        if (timeRegression != null) {
            val (index, previousMs, currentMs) = timeRegression
            return DirectionResult.Rejected(
                reason = DirectionRejectionReason.TIME_REGRESSED,
                detail = "时间倒退：下标 $index 时间戳 ${currentMs}ms 早于上一非空时间戳 ${previousMs}ms",
                index = index,
                retained = points.take(index),
            )
        }

        val retained = ArrayList<DirectionSample>(points.size)
        val reasons = LinkedHashMap<RemovalReason, Int>()
        var totalTravel = 0.0
        var prevSegX = 0.0
        var prevSegY = 0.0
        var hasPrevSeg = false

        points.forEachIndexed { index, point ->
            // 首点保护：无条件保留，不参与夹角 / 步长剔除。
            if (index == 0) {
                retained.add(point)
                return@forEachIndexed
            }
            val last = retained.last()
            val step = hypot(point.x - last.x, point.y - last.y)
            // 末点保护：末点永不剔除，直接并入里程收口。
            if (index == points.size - 1) {
                totalTravel += step.toDouble()
                retained.add(point)
                return@forEachIndexed
            }
            // 抖动合并闸：步长小于最小步长且落在抖动半径内，按原地抖动合并剔除。
            if (step < config.minStep && step <= config.jitterRadius) {
                bump(reasons, RemovalReason.JITTER_MERGED)
                return@forEachIndexed
            }
            // 折返夹角闸：已有上一保留段时比较两段方向；零向量段方向不可定，跳过夹角判定。
            if (hasPrevSeg) {
                val newSegX = (point.x - last.x).toDouble()
                val newSegY = (point.y - last.y).toDouble()
                val angle = angleBetween(prevSegX, prevSegY, newSegX, newSegY)
                if (angle != null && angle >= config.turnaroundAngleDeg) {
                    bump(reasons, RemovalReason.TURNAROUND)
                    return@forEachIndexed
                }
            }
            totalTravel += step.toDouble()
            retained.add(point)
            prevSegX = (point.x - last.x).toDouble()
            prevSegY = (point.y - last.y).toDouble()
            hasPrevSeg = true
        }

        val removedCount = points.size - retained.size
        return if (removedCount == 0) {
            DirectionResult.Accepted(
                points = retained,
                retainedCount = retained.size,
                totalTravel = totalTravel,
            )
        } else {
            DirectionResult.Filtered(
                points = retained,
                retainedCount = retained.size,
                totalTravel = totalTravel,
                removedCount = removedCount,
                reasons = reasons,
            )
        }
    }

    /**
     * 两向量夹角（度）；任一向量为零向量时返回 `null`，方向不可定，不参与折返判定。
     *
     * 〔为什么存在〕折返抑制必须区分「原地抖动」与「真折返」，零向量段没有方向可言，
     * 强行取角会把重合落点误判成 180° 折返，故显式返回空交由调用方跳过。
     */
    private fun angleBetween(ax: Double, ay: Double, bx: Double, by: Double): Float? {
        val aLen = sqrt(ax * ax + ay * ay)
        val bLen = sqrt(bx * bx + by * by)
        if (aLen == 0.0 || bLen == 0.0) {
            return null
        }
        val cos = ((ax * bx + ay * by) / (aLen * bLen)).coerceIn(-1.0, 1.0)
        return (acos(cos) * 180.0 / PI).toFloat()
    }

    /**
     * 定位首处时间倒退下标；时间戳可缺省，仅在两个非空时间戳之间比较，相等不算倒退。
     *
     * @return 三元组（下标, 上一非空时间戳, 当前时间戳）；无倒退返回 `null`。
     */
    private fun findTimeRegression(points: List<DirectionSample>): Triple<Int, Long, Long>? {
        var lastTs: Long? = null
        points.forEachIndexed { index, point ->
            val current = point.timestampMs ?: return@forEachIndexed
            val previous = lastTs
            if (previous != null && current < previous) {
                return Triple(index, previous, current)
            }
            lastTs = current
        }
        return null
    }

    /** 原因计数自增；计数表按首次出现顺序写入，保序不依赖 hash 序。 */
    private fun bump(reasons: LinkedHashMap<RemovalReason, Int>, reason: RemovalReason) {
        reasons[reason] = (reasons[reason] ?: 0) + 1
    }

    /** 配置合法性：角度 ∈ [0,180] 有限，步长 / 半径非负有限；任一不满足落配置非法拒绝态。 */
    private fun isConfigValid(config: DirectionConfig): Boolean {
        if (!config.turnaroundAngleDeg.isFinite() ||
            config.turnaroundAngleDeg < 0f ||
            config.turnaroundAngleDeg > 180f
        ) {
            return false
        }
        if (!config.minStep.isFinite() || config.minStep < 0f) return false
        if (!config.jitterRadius.isFinite() || config.jitterRadius < 0f) return false
        return true
    }
}
