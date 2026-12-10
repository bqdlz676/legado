package io.legado.app.core.host.windlassblank

import kotlin.math.PI
import kotlin.math.min

/**
 * 六种兜底宿主：空矿硐、零硐径、负硐深、全 NaN、极巨、极微各归一个确定对象。
 * 为什么集中兜底：残误入参散落在各注记条目里，统一在此清洗，上层不必再判空、判 NaN。
 */
class WindlassblankHost {

    /** 硐径注记上限：米；超过即按极巨截断 */
    private val upperDiameter: Double = 100.0

    /** 硐深注记上限：米；超过即按极巨截断 */
    private val upperDepth: Double = 10000.0

    /** 可注记下限：米；低于即按极微兜底 */
    private val lowerBound: Double = 0.01

    /** 中性默认硐径：米；全 NaN 与负深分支取用 */
    private val defaultDiameter: Double = 1.0

    /** 中性默认硐深：米；全 NaN 分支取用 */
    private val defaultDepth: Double = 1.0

    /** 中性默认支护密度：架每米 */
    private val defaultDensity: Double = 1.0

    /** 设计风速：米每秒，与形制模块同口径的低速通风假设 */
    private val designWindSpeed: Double = 0.5

    /** 支护占用份额上限：截断可采系数，避免体积算成负 */
    private val occupancyCap: Double = 0.25

    /**
     * 情形一：空矿硐。没有任何硐段，六项体量全零，未回收。
     */
    fun emptyShaft(): BlankOutcome {
        return BlankOutcome(
            caseCode = BlankCases.EMPTY_SHAFT,
            caseLabel = BlankCases.labelOf(BlankCases.EMPTY_SHAFT),
            diameter = 0.0,
            depth = 0.0,
            supportDensity = 0.0,
            area = 0.0,
            ventilation = 0.0,
            oreVolume = 0.0,
            recovered = false,
            reason = "空矿硐：清单内无硐段可注记，体量按零记"
        )
    }

    /**
     * 情形二：零硐径。断面不成立，面积与体量兜底为零，深度与密度取默认值。
     */
    fun zeroDiameter(): BlankOutcome {
        return BlankOutcome(
            caseCode = BlankCases.ZERO_DIAMETER,
            caseLabel = BlankCases.labelOf(BlankCases.ZERO_DIAMETER),
            diameter = 0.0,
            depth = defaultDepth,
            supportDensity = defaultDensity,
            area = 0.0,
            ventilation = 0.0,
            oreVolume = 0.0,
            recovered = true,
            reason = "硐径为零：圆形断面无面积，通风量与体积按零兜底"
        )
    }

    /**
     * 情形三：负硐深。深度截断为零，断面按默认直径估算，体积因零深而为零。
     */
    fun negativeDepth(rawDepth: Double): BlankOutcome {
        val area = circleArea(defaultDiameter)
        return BlankOutcome(
            caseCode = BlankCases.NEGATIVE_DEPTH,
            caseLabel = BlankCases.labelOf(BlankCases.NEGATIVE_DEPTH),
            diameter = defaultDiameter,
            depth = 0.0,
            supportDensity = defaultDensity,
            area = area,
            ventilation = area * designWindSpeed,
            oreVolume = 0.0,
            recovered = true,
            reason = "硐深 $rawDepth 为负：按零深兜底，体积不计"
        )
    }

    /**
     * 情形四：参数全 NaN。三条入参都非有限，取中性默认值后按常规定义估算。
     */
    fun allNaN(): BlankOutcome {
        val area = circleArea(defaultDiameter)
        val occupancy = min(occupancyCap, defaultDensity * 0.02)
        val volume = area * defaultDepth * (1.0 - occupancy)
        return BlankOutcome(
            caseCode = BlankCases.ALL_NAN,
            caseLabel = BlankCases.labelOf(BlankCases.ALL_NAN),
            diameter = defaultDiameter,
            depth = defaultDepth,
            supportDensity = defaultDensity,
            area = area,
            ventilation = area * designWindSpeed,
            oreVolume = volume,
            recovered = true,
            reason = "入参全为 NaN：取中性默认值 1 米径、1 米深、1 架每米估算"
        )
    }

    /**
     * 情形五：极巨。硐径或硐深超上限，各自截断到上限后再估算，不保留超限值。
     */
    fun overLimit(rawDiameter: Double, rawDepth: Double, rawDensity: Double): BlankOutcome {
        val diameter = min(upperDiameter, if (rawDiameter.isFinite()) rawDiameter else upperDiameter)
        val depth = min(upperDepth, if (rawDepth.isFinite()) rawDepth else upperDepth)
        val density = if (rawDensity.isFinite() && rawDensity > 0.0) rawDensity else defaultDensity
        val area = circleArea(diameter)
        val occupancy = min(occupancyCap, density * 0.02)
        val volume = area * depth * (1.0 - occupancy)
        return BlankOutcome(
            caseCode = BlankCases.OVER_LIMIT,
            caseLabel = BlankCases.labelOf(BlankCases.OVER_LIMIT),
            diameter = diameter,
            depth = depth,
            supportDensity = density,
            area = area,
            ventilation = area * designWindSpeed,
            oreVolume = volume,
            recovered = true,
            reason = "超出注记上限：径截断到 $upperDiameter 米、深截断到 $upperDepth 米"
        )
    }

    /**
     * 情形六：极微。硐径或硐深低于下限，抬到下限后估算，避免极小值把体量压成零噪声。
     */
    fun underLimit(rawDiameter: Double, rawDepth: Double, rawDensity: Double): BlankOutcome {
        val diameter = if (rawDiameter.isFinite() && rawDiameter > 0.0) {
            rawDiameter.coerceAtLeast(lowerBound)
        } else {
            lowerBound
        }
        val depth = if (rawDepth.isFinite() && rawDepth > 0.0) {
            rawDepth.coerceAtLeast(lowerBound)
        } else {
            lowerBound
        }
        val density = if (rawDensity.isFinite() && rawDensity > 0.0) rawDensity else defaultDensity
        val area = circleArea(diameter)
        val occupancy = min(occupancyCap, density * 0.02)
        val volume = area * depth * (1.0 - occupancy)
        return BlankOutcome(
            caseCode = BlankCases.UNDER_LIMIT,
            caseLabel = BlankCases.labelOf(BlankCases.UNDER_LIMIT),
            diameter = diameter,
            depth = depth,
            supportDensity = density,
            area = area,
            ventilation = area * designWindSpeed,
            oreVolume = volume,
            recovered = true,
            reason = "低于注记下限：径与深抬到 $lowerBound 米兜底"
        )
    }

    /**
     * 路由入口：按入参形态归入六种兜底之一；落在正常区间则按常规定义返回，情形码为 0。
     * 判定顺序：全 NaN → 零径 → 负深 → 极巨 → 极微 → 正常，先拦截最极端的残误。
     */
    fun classify(diameter: Double, depth: Double, density: Double): BlankOutcome {
        if (!diameter.isFinite() && !depth.isFinite() && !density.isFinite()) {
            return allNaN()
        }
        if (diameter <= 0.0) {
            // 零径与负径同属断面不成立，统一归零硐径兜底
            return zeroDiameter()
        }
        if (depth < 0.0) {
            return negativeDepth(depth)
        }
        if (diameter > upperDiameter || depth > upperDepth) {
            return overLimit(diameter, depth, density)
        }
        if ((diameter in 0.0..lowerBound) || (depth in 0.0..lowerBound)) {
            return underLimit(diameter, depth, density)
        }
        val safeDensity = if (density.isFinite() && density > 0.0) density else defaultDensity
        val area = circleArea(diameter)
        val occupancy = min(occupancyCap, safeDensity * 0.02)
        val volume = area * depth * (1.0 - occupancy)
        return BlankOutcome(
            caseCode = 0,
            caseLabel = "正常区间",
            diameter = diameter,
            depth = depth,
            supportDensity = safeDensity,
            area = area,
            ventilation = area * designWindSpeed,
            oreVolume = volume,
            recovered = true,
            reason = "入参在注记区间内，按常规定义估算"
        )
    }

    /**
     * 情形是否可回收：仅空矿硐不可回收，其余清洗分支都回收到可注记口径。
     * 适用条件：情形码未知时按不可回收处理，避免残误码被当成有效条目。
     */
    fun isRecoverableCase(code: Int): Boolean {
        // 仅空矿硐不可回收；正常条目与其余清洗分支均可回收，未知码按不可回收保守处理
        return code == BlankCases.ZERO_DIAMETER ||
            code == BlankCases.NEGATIVE_DEPTH ||
            code == BlankCases.ALL_NAN ||
            code == BlankCases.OVER_LIMIT ||
            code == BlankCases.UNDER_LIMIT ||
            code == 0
    }

    /**
     * 情形名反查：直接复用常量对象的对照口径，Host 不另造一套码表。
     */
    fun caseLabel(code: Int): String = BlankCases.labelOf(code)

    /** 圆形断面面积：径非正时返回零，内部调用均已过校验，此处再兜一层零 */
    private fun circleArea(diameter: Double): Double {
        if (diameter <= 0.0) return 0.0
        val radius = diameter / 2.0
        return PI * radius * radius
    }
}
