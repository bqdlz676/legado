package io.legado.app.core.host.swallowstep

import kotlin.math.hypot
import kotlin.math.maxOf

/**
 * 活动强度判定宿主：把轨迹切成若干时间相邻的线段，按平均速率落五阶。
 * 为什么用总距离除以总时间：逐段平均会被大量短段放大，总时长口径更稳，适合跨轨迹比较。
 * 适用条件：时间戳单调不减；非法与越界输入全部以错误码返回，不抛异常。
 */
class SwallowStepHost {

    /** 主入口：校验轨迹 → 算平均速率 → 落阶；任何坏输入都回确定对象。 */
    fun classify(points: List<TrackPoint>): StepReport {
        // 空轨迹走错误码 1；适用条件：尚未采集到点位，展示层按空态渲染。
        if (points.isEmpty()) {
            return StepReport(StepLevel.REST, 0.0, 0, StepCode.EMPTY, "轨迹为空")
        }
        // 任一坐标或时间非有限即判整批无效；坏值进速度计算会得到 NaN 速率。
        val hasBad = points.any { !it.t.isFinite() || !it.x.isFinite() || !it.y.isFinite() }
        if (hasBad) {
            return StepReport(StepLevel.REST, 0.0, 0, StepCode.NON_FINITE, "含非有限值")
        }
        // 单只单点：没有线段可算，速率记 0，落栖档；不要求至少两个点。
        if (points.size == 1) {
            return StepReport(StepLevel.REST, 0.0, 0, StepCode.OK, "单点静止")
        }
        // 逐段累计位移与时长；时间差非正说明时间戳回退或重复，单独打错误码 3。
        var distanceSum = 0.0
        var timeSum = 0.0
        for (index in 1 until points.size) {
            val prev = points[index - 1]
            val curr = points[index]
            val dt = curr.t - prev.t
            if (dt <= 0.0) {
                return StepReport(StepLevel.REST, 0.0, index - 1, StepCode.BAD_TIME, "时间差非正")
            }
            distanceSum += hypot(curr.x - prev.x, curr.y - prev.y)
            timeSum += dt
        }
        val speed = if (timeSum > 0.0) distanceSum / timeSum else 0.0
        val level = levelOf(speed)
        return StepReport(level, speed, points.size - 1, StepCode.OK, "落阶完成")
    }

    /**
     * 速率落阶：区间左闭右开，等值归入上一档（写死口径，不再随场景浮动）。
     * 边界对照：speed == B1 落 STAND，speed == B4 落 RUSH；其余按所在区间归入。
     */
    fun levelOf(speed: Double): StepLevel = when {
        speed < StepBound.B1 -> StepLevel.REST
        speed < StepBound.B2 -> StepLevel.STAND
        speed < StepBound.B3 -> StepLevel.WALK
        speed < StepBound.B4 -> StepLevel.GLIDE
        else -> StepLevel.RUSH
    }

    /** 单段速率：位移除以时间差；dt 非正时返回 0，由上层错误码通道统一判坏。 */
    fun segmentSpeed(prev: TrackPoint, curr: TrackPoint): Double {
        val dt = curr.t - prev.t
        if (dt <= 0.0) {
            return 0.0
        }
        return hypot(curr.x - prev.x, curr.y - prev.y) / dt
    }

    /** 轨迹总位移长度：只累加线段长度，不除时间，供密度分析等旁支使用。 */
    fun trackLength(points: List<TrackPoint>): Double {
        var sum = 0.0
        for (index in 1 until points.size) {
            val prev = points[index - 1]
            val curr = points[index]
            sum += hypot(curr.x - prev.x, curr.y - prev.y)
        }
        return sum
    }

    /** 平均速率只读封装：与 classify 同口径，避免调用方自行分段平均造成偏差。 */
    fun averageSpeed(points: List<TrackPoint>): Double = classify(points).speed

    /** 预检轨迹是否有限：供清洗管道先剔坏点，再进入正式判定。 */
    fun isFiniteTrack(points: List<TrackPoint>): Boolean =
        points.all { it.t.isFinite() && it.x.isFinite() && it.y.isFinite() }

    /** 档位是否属于快速移动（翔/疾）：供上层做告警阈值，口径集中在本层。 */
    fun isFast(level: StepLevel): Boolean = level == StepLevel.GLIDE || level == StepLevel.RUSH

    /** 逐段速率序列：保留每一线段的速率，供观察冲刺段出现在轨迹哪个位置。 */
    fun segmentSpeeds(points: List<TrackPoint>): List<Double> {
        if (points.size < 2) {
            return emptyList()
        }
        val speeds = mutableListOf<Double>()
        for (index in 1 until points.size) {
            speeds.add(segmentSpeed(points[index - 1], points[index]))
        }
        return speeds
    }

    /** 最快段速率：整段轨迹里的峰值速率；无线段时回 0。 */
    fun peakSpeed(points: List<TrackPoint>): Double =
        segmentSpeeds(points).maxOrNull() ?: 0.0

    /** 段数只读封装：线段数等于点数减一，单点与空轨迹回 0。 */
    fun segmentCount(points: List<TrackPoint>): Int = maxOf(0, points.size - 1)

    /** 轨迹总时长：末点减首点时间；时间戳非正时回 0，不输出负时长。 */
    fun totalDuration(points: List<TrackPoint>): Double {
        if (points.size < 2) {
            return 0.0
        }
        val dt = points.last().t - points.first().t
        return if (dt > 0.0) dt else 0.0
    }

    /** 边界预检：返回当前档与下一档，供展示层标注速率落在哪个区间。 */
    fun adjacentLevels(speed: Double): Pair<StepLevel, StepLevel> {
        val level = levelOf(speed)
        val next = StepLevel.values().getOrNull(level.code + 1) ?: level
        return level to next
    }

    /** 轨迹是否含回退时间戳：任一相邻段时间差非正即判坏，供清洗管道先剔。 */
    fun hasTimeRegression(points: List<TrackPoint>): Boolean {
        if (points.size < 2) {
            return false
        }
        for (index in 1 until points.size) {
            if (points[index].t - points[index - 1].t <= 0.0) {
                return true
            }
        }
        return false
    }

    /** 报告一句话描述：档位标签加平均速率与段数，供日志与状态栏使用。 */
    fun describe(report: StepReport): String =
        "${report.level.label} 速率${String.format("%.3f", report.speed)}（${report.segmentCount}段）"

    /** 慢档集合：栖与立归为少动状态，供行为分组统计，与快档口径对称。 */
    fun isSlow(level: StepLevel): Boolean =
        level == StepLevel.REST || level == StepLevel.STAND

    /** 是否静止：平均速率为 0 即静止，与单点情形在口径上分开标注。 */
    fun isStationary(points: List<TrackPoint>): Boolean = classify(points).speed == 0.0

    /** 移动段占比：有位移的线段数占总段数；无线段时回 0。 */
    fun movingRatio(points: List<TrackPoint>): Double {
        val speeds = segmentSpeeds(points)
        if (speeds.isEmpty()) {
            return 0.0
        }
        val moving = speeds.count { it > 0.0 }
        return moving.toDouble() / speeds.size
    }

    /** 档位上界只读封装：展示层取阈值表统一从这里走，不直接读边界常量。 */
    fun upperBound(level: StepLevel): Double? = StepThreshold.upperOf(level)

    /** 轨迹是否有效：有限且无时间回退；供清洗管道做一道预检。 */
    fun isValid(points: List<TrackPoint>): Boolean =
        isFiniteTrack(points) && !hasTimeRegression(points)

    /** 峰值与均值之差：冲刺段相对常态的抬升幅度，刻画一段轨迹的爆发强度。 */
    fun burstGap(points: List<TrackPoint>): Double =
        peakSpeed(points) - classify(points).speed
}
