package io.legado.app.core.host.sieveform

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** 筛框形制计算宿主：校验→派生量→结果，全程无状态、不抛异常。 */
class SieveFrameHost {

    private val spec = SieveFrameSpec

    /** 校验入参：按筛径→筛深→目数顺序落码，首个非法项即返回，便于定位。 */
    fun validate(input: SieveFrameInput): SieveFrameErr {
        if (!input.isFinite()) return SieveFrameErr.NAN_OR_INFINITE
        if (input.diameterMm < spec.DIAMETER_MIN_MM) return SieveFrameErr.DIAMETER_TOO_SMALL
        if (input.diameterMm > spec.DIAMETER_MAX_MM) return SieveFrameErr.DIAMETER_TOO_LARGE
        if (input.depthMm < spec.DEPTH_MIN_MM) return SieveFrameErr.DEPTH_TOO_SMALL
        if (input.depthMm > spec.DEPTH_MAX_MM) return SieveFrameErr.DEPTH_TOO_LARGE
        if (input.meshPerInch < spec.MESH_MIN) return SieveFrameErr.MESH_TOO_SMALL
        if (input.meshPerInch > spec.MESH_MAX) return SieveFrameErr.MESH_TOO_LARGE
        return SieveFrameErr.OK
    }

    /** 筛面面积：圆形筛取 π·(d/2)²；直径非正或面积为零走禁除零分支。 */
    fun areaMm2(diameterMm: Double): Double {
        if (!diameterMm.isFinite() || diameterMm <= 0.0) return 0.0
        val radius = diameterMm / 2.0
        return PI * radius * radius
    }

    /** 筛面周长：上框与包边用料按周长估，直径非正时回落零值。 */
    fun circumferenceMm(diameterMm: Double): Double {
        if (!diameterMm.isFinite() || diameterMm <= 0.0) return 0.0
        return PI * diameterMm
    }

    /** 篾条宽度：目数越高篾丝越细；宽度压在下限 0.8mm 与上限 3.2mm 之间。 */
    fun stripWidthMm(meshPerInch: Double): Double {
        if (!meshPerInch.isFinite() || meshPerInch <= 0.0) return spec.BASE_STRIP_WIDTH_MM
        val raw = spec.BASE_STRIP_WIDTH_MM - meshPerInch / 55.0
        return max(spec.STRIP_MIN_WIDTH_MM, min(spec.STRIP_MAX_WIDTH_MM, raw))
    }

    /** 经向篾数：沿直径平行铺排，条数向上取整，至少保留一根以免空筛。 */
    fun warpStripCount(diameterMm: Double, meshPerInch: Double): Double {
        if (!diameterMm.isFinite() || diameterMm <= 0.0) return 0.0
        val width = stripWidthMm(meshPerInch)
        return max(1.0, ceil(diameterMm / width))
    }

    /** 纬向篾数：与经向同口径铺排，保证双向密度一致。 */
    fun weftStripCount(diameterMm: Double, meshPerInch: Double): Double =
        warpStripCount(diameterMm, meshPerInch)

    /** 篾条总长：经纬两向条数各乘直径；直径非法时回落零值。 */
    fun stripLengthMm(diameterMm: Double, meshPerInch: Double): Double {
        val warp = warpStripCount(diameterMm, meshPerInch)
        val weft = weftStripCount(diameterMm, meshPerInch)
        return (warp + weft) * diameterMm
    }

    /** 篾料重量：篾长×截面（宽×厚）×竹篾密度；截面常数随篾宽联动。 */
    fun stripWeightG(lengthMm: Double, widthMm: Double): Double {
        if (!lengthMm.isFinite() || lengthMm <= 0.0) return 0.0
        if (!widthMm.isFinite() || widthMm <= 0.0) return 0.0
        val section = widthMm * spec.STRIP_THICKNESS_MM
        return lengthMm * section * spec.STRIP_DENSITY_G_PER_MM3
    }

    /** 单位时间过筛量：面积为基准，目数增透、筛深减透；面积为零禁除零。 */
    fun throughputPerHour(areaMm2: Double, mesh: Double, depthMm: Double): Double {
        if (!areaMm2.isFinite() || areaMm2 <= 0.0) return 0.0
        if (!mesh.isFinite() || mesh <= 0.0) return 0.0
        val meshFactor = mesh / 40.0
        val depthFactor = 60.0 / max(1.0, depthMm)
        return spec.THROUGHPUT_BASE_G_PER_HOUR * (areaMm2 / 10000.0) * meshFactor * depthFactor
    }

    /** 筛径分档：越界直径不归入任何档，由调用方按错误码分支处理。 */
    fun sizeGrade(diameterMm: Double): SieveSizeGrade? {
        if (!diameterMm.isFinite()) return null
        return SieveSizeGrade.values().firstOrNull { it.matches(diameterMm) }
    }

    /** 编作用工：面积越大、目数越高工时越长；非法入参回落零工时。 */
    fun laborMinutes(areaMm2: Double, mesh: Double): Double {
        if (!areaMm2.isFinite() || areaMm2 <= 0.0) return 0.0
        val areaFactor = areaMm2 / 10000.0
        val meshFactor = 1.0 + mesh / 80.0
        return 24.0 * areaFactor * meshFactor
    }

    /** 主入口：先校验再派生；非法入参返回错误码结果，派生量回落零值。 */
    fun compute(input: SieveFrameInput): SieveFrameResult {
        val err = validate(input)
        if (err != SieveFrameErr.OK) {
            return SieveFrameResult(input, err, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val area = areaMm2(input.diameterMm)
        if (area <= 0.0) {
            return SieveFrameResult(input, SieveFrameErr.ZERO_AREA, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val length = stripLengthMm(input.diameterMm, input.meshPerInch)
        val width = stripWidthMm(input.meshPerInch)
        val weight = stripWeightG(length, width)
        val strips = warpStripCount(input.diameterMm, input.meshPerInch) +
            weftStripCount(input.diameterMm, input.meshPerInch)
        val throughput = throughputPerHour(area, input.meshPerInch, input.depthMm)
        return SieveFrameResult(
            input,
            SieveFrameErr.OK,
            area,
            length,
            strips,
            weight,
            throughput
        )
    }

    /** 批量口径：逐条 compute，宿主无状态，重复调用结果一致（幂等）。 */
    fun computeAll(inputs: List<SieveFrameInput>): List<SieveFrameResult> =
        inputs.map { compute(it) }

    /** 两框对比：返回面积差、篾重差与过筛量差，差值方向以 a 减 b 为准。 */
    fun compare(a: SieveFrameResult, b: SieveFrameResult): FrameDiff {
        return FrameDiff(
            areaDelta = a.areaMm2 - b.areaMm2,
            weightDelta = a.stripWeightG - b.stripWeightG,
            throughputDelta = a.throughputPerHour - b.throughputPerHour
        )
    }

    /** 形制对比差值载体：差值可为负，不做截断，保留原始方向供排序使用。 */
    data class FrameDiff(
        val areaDelta: Double,
        val weightDelta: Double,
        val throughputDelta: Double
    )
}
