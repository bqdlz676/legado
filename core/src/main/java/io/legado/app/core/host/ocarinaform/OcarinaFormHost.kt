package io.legado.app.core.host.ocarinaform

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.pow

/**
 * 陶哨形制主机：完成校验分流与三项工艺估计。
 * 设计约束：所有计算走纯函数，同一入参两次调用结果一致（幂等）；
 * 非法入参不落异常，数值落零并带错误码。
 */
class OcarinaFormHost {

    /**
     * 主入口：先校验，合法才进入计算链。
     * 为什么先校验后算：公式链里任何非有限值都会污染下游，
     * 提前分流保证合法结果与非法结果各自口径干净。
     */
    fun estimate(input: FormInput): FormResult {
        val code = FormValidator.validate(input)
        if (code != FormErrorCode.OK) {
            return FormResult(
                code = code,
                baseFreqHz = 0.0,
                feasibleHoleCount = 0,
                clayMassGrams = 0.0,
                innerSurfaceAreaMm2 = 0.0,
                notes = listOf(describeCode(code))
            )
        }
        val surface = FormValidator.innerSurfaceMm2(input.cavityVolumeCm3)
        val freq = resonanceFreqHz(
            volumeCm3 = input.cavityVolumeCm3,
            wallMm = input.wallThicknessMm,
            mouthMm2 = input.mouthAreaMm2
        )
        val holes = feasibleHoles(surface)
        val mass = clayMassGrams(input.cavityVolumeCm3, input.wallThicknessMm)
        val notes = buildNotes(input.cavityVolumeCm3, input.wallThicknessMm, holes)
        return FormResult(
            code = FormErrorCode.OK,
            baseFreqHz = freq,
            feasibleHoleCount = holes,
            clayMassGrams = mass,
            innerSurfaceAreaMm2 = surface,
            notes = notes
        )
    }

    /**
     * 基频估计：赫尔姆霍兹共振 f = c/(2π)·sqrt(A/(V·L))。
     * 适用条件：哨体可视为带短颈共鸣腔；颈长 L 取壁厚加管口端修正
     * （端修正量约 0.6 倍哨口当量半径），量纲统一到毫米。
     * 除零保护：分母 V·L 与分子 A 任一非正即返回零，不抛异常。
     */
    private fun resonanceFreqHz(volumeCm3: Double, wallMm: Double, mouthMm2: Double): Double {
        val volumeMm3 = FormValidator.toCubicMm(volumeCm3)
        val mouthRadiusMm = FormValidator.safeSqrt(mouthMm2 / PI)
        val neckLengthMm = wallMm + 0.6 * mouthRadiusMm
        val denominator = volumeMm3 * neckLengthMm
        if (denominator <= 0.0 || mouthMm2 <= 0.0) {
            return 0.0
        }
        val ratio = mouthMm2 / denominator
        val inside = FormValidator.safeSqrt(ratio)
        val angular = FormBounds.SOUND_SPEED_MM_S / (2.0 * PI)
        return angular * inside
    }

    /**
     * 可数音孔：内壁面积除以单孔占地，向下取整并卡在 [0, MAX_HOLES]。
     * 为什么向下取整：孔位必须完整落在壁面上，边缘孔不排指即不可用。
     */
    private fun feasibleHoles(surfaceMm2: Double): Int {
        val footprint = FormValidator.holeFootprintMm2()
        if (footprint <= 0.0 || surfaceMm2 <= 0.0) {
            return 0
        }
        val raw = floor(surfaceMm2 / footprint).toInt()
        if (raw < 0) {
            return 0
        }
        return if (raw > FormBounds.MAX_HOLES) FormBounds.MAX_HOLES else raw
    }

    /**
     * 需泥量：壳体体积 = 外球体积 - 内腔体积，再乘湿泥密度。
     * 为什么用球近似：陶哨外形近卵圆，球近似给出保守用料区间，
     * 实作再加接缝与吹嘴余量；壁厚 mm 先换算 cm 再叠加到内半径。
     * 壳体体积为负（口径异常）时兜底为零，不输出负泥量。
     */
    private fun clayMassGrams(volumeCm3: Double, wallMm: Double): Double {
        val innerRadius = FormValidator.innerRadiusCm(volumeCm3)
        if (innerRadius <= 0.0) {
            return 0.0
        }
        val wallCm = wallMm / 10.0
        val outerRadius = innerRadius + wallCm
        val innerVolume = 4.0 / 3.0 * PI * innerRadius.pow(3.0)
        val outerVolume = 4.0 / 3.0 * PI * outerRadius.pow(3.0)
        val shellVolume = outerVolume - innerVolume
        if (shellVolume <= 0.0) {
            return 0.0
        }
        return shellVolume * FormBounds.CLAY_DENSITY_G_CM3
    }

    /** 工艺注记：把体积档位、壁厚档位与孔数结论写成可读条目。 */
    private fun buildNotes(volumeCm3: Double, wallMm: Double, holes: Int): List<String> {
        val lines = mutableListOf<String>()
        when {
            volumeCm3 < 20.0 -> lines.add("腔体偏小，发音偏高，孔位排布需留余量")
            volumeCm3 > 1000.0 -> lines.add("腔体偏大，发音偏低，注意壁厚均匀防烧裂")
            else -> lines.add("腔体处于中小型哨体常见区间")
        }
        when {
            wallMm < 1.5 -> lines.add("壁偏薄，修坯与搬运需防塌陷")
            wallMm > 6.0 -> lines.add("壁偏厚，开孔前需再修薄以保证气振")
            else -> lines.add("壁厚处于手作常用区间")
        }
        lines.add("按内壁面积可排 $holes 个音孔")
        return lines
    }

    /** 错误码中文释义：供结果注记与测试断言复用，口径唯一。 */
    fun describeCode(code: FormErrorCode): String {
        return when (code) {
            FormErrorCode.OK -> "入参合法"
            FormErrorCode.VOLUME_NAN -> "哨腔容积非有限数"
            FormErrorCode.VOLUME_LOW -> "哨腔容积低于下限"
            FormErrorCode.VOLUME_HIGH -> "哨腔容积超过上限"
            FormErrorCode.WALL_NAN -> "壁厚非有限数"
            FormErrorCode.WALL_LOW -> "壁厚未达最低成型厚度"
            FormErrorCode.WALL_HIGH -> "壁厚超过上限"
            FormErrorCode.MOUTH_NAN -> "哨口面积非有限数"
            FormErrorCode.MOUTH_LOW -> "哨口面积未达最低导气面积"
            FormErrorCode.MOUTH_HIGH -> "哨口面积超过上限"
        }
    }

    /**
     * 批量估计：逐条走主入口，不短路。
     * 适用条件：上层需要保留每条原始结论（含错误码），不做提前过滤。
     */
    fun estimateAll(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { estimate(it) }
    }
}
