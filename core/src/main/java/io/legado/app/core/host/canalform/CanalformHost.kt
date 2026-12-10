package io.legado.app.core.host.canalform

import kotlin.math.pow
import kotlin.math.sqrt

/** 宿主四态占位：Empty 初始；Ready 算出；Failed 越界；本域无降级档，Degraded 留作同族对齐。 */
enum class CanalFormStage { Empty, Ready, Failed }

/**
 * 梯形渠断面过流状态机（纯 JVM，不读钟、不 IO、无平台依赖）。
 *
 * 计算口径：
 * 面积 A = h·(b + m·h)；湿周 P = b + 2h·√(1+m²)；水力半径 R = A/P；
 * 流速 v = (1/n)·R^(2/3)·√i（曼宁公式，糙率 n>0）；流量 Q = A·v。
 *
 * 为什么越界返回错误码而非抛异常：壳层要按码分流提示，抛异常会打断事件流、
 * 还会让台账断记；失败一律走 Resolution 哨兵值，由 [stats] 继续累计。
 */
class CanalformHost {

    /** 当前断面结论（不可变，外部只读）。 */
    var state: CanalFormResolution = emptyResolution()
        private set

    /** 宿主状态。 */
    var stage: CanalFormStage = CanalFormStage.Empty
        private set

    /** 最近一次失败归因码序数；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 只读累计台账，不参与判定。 */
    var stats: CanalformStats = CanalformStats.Empty
        private set

    private var seeded: Boolean = false

    /** 事件入口：Inspect 算断面，Reset 回空态；统一收口分派，外部不直接改断面结论，曼宁公式与校验顺位只此一处。 */
    fun dispatch(event: CanalFormEvent) {
        when (event) {
            is CanalFormEvent.Inspect -> inspect(event)
            is CanalFormEvent.Reset -> reset()
        }
    }

    private fun inspect(e: CanalFormEvent.Inspect) {
        val reason = validate(e.bottomWidth, e.sideSlope, e.slope, e.depth, e.roughness)
        if (reason != CanalFormReason.READY) {
            settleFailure(reason)
            return
        }
        val area = e.depth * (e.bottomWidth + e.sideSlope * e.depth)
        val sideFactor = sqrt(1.0 + e.sideSlope * e.sideSlope)
        val perimeter = e.bottomWidth + 2.0 * e.depth * sideFactor
        // 水深为零或断面退化时面积/湿周归零，继续除会得 NaN，单独兜底为 DEGENERATE。
        if (perimeter <= 0.0 || area <= 0.0) {
            settleFailure(CanalFormReason.DEGENERATE)
            return
        }
        val radius = area / perimeter
        val velocity = (1.0 / e.roughness) * radius.pow(2.0 / 3.0) * sqrt(e.slope)
        val discharge = area * velocity
        state = CanalFormResolution(
            reason = CanalFormReason.READY,
            resolved = true,
            bottomWidth = e.bottomWidth,
            sideSlope = e.sideSlope,
            slope = e.slope,
            depth = e.depth,
            roughness = e.roughness,
            area = area,
            wetPerimeter = perimeter,
            hydraulicRadius = radius,
            velocity = velocity,
            discharge = discharge,
            messageKey = "canalform.ready",
        )
        stage = CanalFormStage.Ready
        reasonCode = 0
        seeded = true
        stats = stats.recordReady(area, discharge, velocity)
    }

    /** 当前断面是否达到目标流量；未算出或目标非正时回否，不拿哨兵值参与比较。 */
    fun meetsTarget(targetDischarge: Double): Boolean =
        state.resolved && targetDischarge >= 0.0 && state.discharge >= targetDischarge

    /** 当前流量相对目标的达成率；目标非正或未算出回 0.0，避免除零与假达成。 */
    fun ratioToTarget(targetDischarge: Double): Double {
        if (!state.resolved || targetDischarge <= 0.0) return 0.0
        return state.discharge / targetDischarge
    }

    /** 水力指数倒数 P/A：湿周相对面积的占比，越大说明糙阻接触面越宽，供壳层选衬砌。 */
    fun perimeterAreaRatio(): Double {
        if (!state.resolved || state.area <= 0.0) return 0.0
        return state.wetPerimeter / state.area
    }

    /** 单维合法性预检：底宽有限且非负，供壳层表单实时拦截。 */
    fun isWidthValid(v: Double): Boolean = !v.isNaN() && !v.isInfinite() && v >= 0.0

    /** 单维合法性预检：边坡有限且非负。 */
    fun isSideValid(v: Double): Boolean = !v.isNaN() && !v.isInfinite() && v >= 0.0

    /** 单维合法性预检：纵坡有限且为正。 */
    fun isSlopeValid(v: Double): Boolean = !v.isNaN() && !v.isInfinite() && v > 0.0

    /** 单维合法性预检：糙率有限且为正。 */
    fun isRoughValid(v: Double): Boolean = !v.isNaN() && !v.isInfinite() && v > 0.0

    /** 当前断面要素紧凑表；未算出回空表，键名与结论字段对齐。 */
    fun sectionCompact(): Map<String, Double> {
        if (!state.resolved) return emptyMap()
        return mapOf(
            "area" to state.area,
            "perimeter" to state.wetPerimeter,
            "radius" to state.hydraulicRadius,
            "velocity" to state.velocity,
            "discharge" to state.discharge,
        )
    }

    /** 给定水力半径按曼宁公式推算流速；半径非正或未算出回 0.0。 */
    fun velocityAtRadius(radius: Double): Double {
        if (!state.resolved || radius <= 0.0) return 0.0
        return (1.0 / state.roughness) * radius.pow(2.0 / 3.0) * sqrt(state.slope)
    }

    /** 给定面积与流速推算流量；任一非正回 0.0，供壳层做方案比选。 */
    fun dischargeAt(area: Double, velocity: Double): Double {
        if (area <= 0.0 || velocity <= 0.0) return 0.0
        return area * velocity
    }

    /**
     * 入参有限性与符号校验；返回首个不通过的归因码。
     * 顺位写死：宽 → 边坡 → 纵坡 → 水深 → 糙率，每一维先有限性（NaN/±∞）后符号，测试按顺位断言。
     */
    private fun validate(
        b: Double,
        m: Double,
        i: Double,
        h: Double,
        n: Double,
    ): CanalFormReason {
        if (!b.isFinite()) return CanalFormReason.WIDTH_NAN
        if (b < 0.0) return CanalFormReason.WIDTH_NEG
        if (!m.isFinite()) return CanalFormReason.SIDE_NAN
        if (m < 0.0) return CanalFormReason.SIDE_NEG
        if (!i.isFinite()) return CanalFormReason.SLOPE_NAN
        if (i <= 0.0) return CanalFormReason.SLOPE_NON_POSITIVE
        if (!h.isFinite()) return CanalFormReason.DEPTH_NAN
        if (h < 0.0) return CanalFormReason.DEPTH_NEG
        if (!n.isFinite()) return CanalFormReason.ROUGH_NAN
        if (n <= 0.0) return CanalFormReason.ROUGH_NON_POSITIVE
        return CanalFormReason.READY
    }

    /** 用已存几何参数估算另一水深下的流量；未成功算过断面时回空结论，不臆造参数。 */
    fun capacityAtDepth(depth: Double): CanalFormResolution {
        if (!seeded || !state.resolved) return emptyResolution()
        if (!depth.isFinite() || depth <= 0.0) return emptyResolution(CanalFormReason.DEPTH_NEG)
        val b = state.bottomWidth
        val m = state.sideSlope
        val n = state.roughness
        val i = state.slope
        val area = depth * (b + m * depth)
        val perimeter = b + 2.0 * depth * sqrt(1.0 + m * m)
        val radius = area / perimeter
        val velocity = (1.0 / n) * radius.pow(2.0 / 3.0) * sqrt(i)
        return state.copy(
            depth = depth,
            area = area,
            wetPerimeter = perimeter,
            hydraulicRadius = radius,
            velocity = velocity,
            discharge = area * velocity,
        )
    }

    private fun settleFailure(reason: CanalFormReason) {
        state = emptyResolution(reason)
        stage = CanalFormStage.Failed
        reasonCode = reason.ordinal
        stats = stats.recordFailed(reason)
    }

    private fun reset() {
        state = emptyResolution()
        stage = CanalFormStage.Empty
        reasonCode = 0
        seeded = false
    }

    private fun emptyResolution(reason: CanalFormReason = CanalFormReason.READY): CanalFormResolution =
        CanalFormResolution(
            reason = reason,
            resolved = false,
            bottomWidth = 0.0,
            sideSlope = 0.0,
            slope = 0.0,
            depth = 0.0,
            roughness = 0.0,
            area = 0.0,
            wetPerimeter = 0.0,
            hydraulicRadius = 0.0,
            velocity = 0.0,
            discharge = 0.0,
            messageKey = if (reason == CanalFormReason.READY) "canalform.empty" else "canalform.fail",
        )
}
