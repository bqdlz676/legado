package io.legado.app.core.host.toysound

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 兜底主机：六种异常输入各落确定结果，正常输入走轻量估计。
 * 设计约束：任何分支不抛异常、不返回 null；非法数值落零，
 * 归一化值夹紧到工艺区间，上层可直接取用。
 */
class ToySoundHost {

    /**
     * 主入口：按 NaN → 空体 → 零壁 → 负容积 → 极巨 → 极微 → 正常 的顺序判定。
     * 顺序理由：先排除无法取值的非有限量，再排结构不成立的零壁负值，
     * 最后才按区间上下限分流；前序命中即返回，不再向下混判。
     */
    fun resolve(input: SoundInput): SoundResult {
        if (!input.volumeCm3.isFinite() || !input.wallMm.isFinite() || !input.mouthMm2.isFinite()) {
            return allNaN()
        }
        val empty = input.label.isBlank() && input.volumeCm3 == 0.0 &&
            input.wallMm == 0.0 && input.mouthMm2 == 0.0
        if (empty) {
            return emptyBody()
        }
        if (input.wallMm == 0.0) {
            return zeroWall()
        }
        if (input.volumeCm3 < 0.0) {
            return negativeVolume(input.volumeCm3)
        }
        val huge = input.volumeCm3 > SoundBounds.VOLUME_MAX_CM3 ||
            input.wallMm > SoundBounds.WALL_MAX_MM ||
            input.mouthMm2 > SoundBounds.MOUTH_MAX_MM2
        if (huge) {
            return huge()
        }
        val tiny = input.volumeCm3 < SoundBounds.VOLUME_MIN_CM3 ||
            input.wallMm < SoundBounds.WALL_MIN_MM ||
            input.mouthMm2 < SoundBounds.MOUTH_MIN_MM2
        if (tiny) {
            return tiny()
        }
        return normalEstimate(input)
    }

    /** 空哨体：三量全零且无标识，归一化值一并落零。 */
    fun emptyBody(): SoundResult {
        return SoundResult(
            kind = FallbackKind.EMPTY_BODY,
            code = FallbackCode.EMPTY,
            valid = false,
            message = "空哨体：无腔无壁，返回安全缺省值",
            baseFreqHz = 0.0,
            holeCount = 0,
            clayMassGrams = 0.0,
            normalizedVolumeCm3 = 0.0,
            normalizedWallMm = 0.0,
            normalizedMouthMm2 = 0.0
        )
    }

    /** 零壁厚：结构不成立，归一化壁厚取下限占位。 */
    fun zeroWall(): SoundResult {
        return SoundResult(
            kind = FallbackKind.ZERO_WALL,
            code = FallbackCode.ZERO_WALL,
            valid = false,
            message = "零壁厚：腔体无壁，不能成型",
            baseFreqHz = 0.0,
            holeCount = 0,
            clayMassGrams = 0.0,
            normalizedVolumeCm3 = SoundBounds.VOLUME_MIN_CM3,
            normalizedWallMm = SoundBounds.WALL_MIN_MM,
            normalizedMouthMm2 = SoundBounds.MOUTH_MIN_MM2
        )
    }

    /** 负容积：保留原负值入注记，归一化容积落零。 */
    fun negativeVolume(raw: Double): SoundResult {
        return SoundResult(
            kind = FallbackKind.NEGATIVE_VOLUME,
            code = FallbackCode.NEGATIVE_VOLUME,
            valid = false,
            message = "哨腔容积为负（$raw），量尺读数有误",
            baseFreqHz = 0.0,
            holeCount = 0,
            clayMassGrams = 0.0,
            normalizedVolumeCm3 = 0.0,
            normalizedWallMm = SoundBounds.WALL_MIN_MM,
            normalizedMouthMm2 = SoundBounds.MOUTH_MIN_MM2
        )
    }

    /** 全 NaN：三量任一非有限即归入此档，归一化值取区间下限。 */
    fun allNaN(): SoundResult {
        return SoundResult(
            kind = FallbackKind.ALL_NAN,
            code = FallbackCode.ALL_NAN,
            valid = false,
            message = "参数全为非有限数，按缺省兜底",
            baseFreqHz = 0.0,
            holeCount = 0,
            clayMassGrams = 0.0,
            normalizedVolumeCm3 = SoundBounds.VOLUME_MIN_CM3,
            normalizedWallMm = SoundBounds.WALL_MIN_MM,
            normalizedMouthMm2 = SoundBounds.MOUTH_MIN_MM2
        )
    }

    /** 极巨：超上限，归一化值夹紧到上限，避免下游渲染爆量。 */
    fun huge(): SoundResult {
        return SoundResult(
            kind = FallbackKind.HUGE,
            code = FallbackCode.HUGE,
            valid = false,
            message = "参数超出工艺上限，按极大件兜底",
            baseFreqHz = 0.0,
            holeCount = 0,
            clayMassGrams = 0.0,
            normalizedVolumeCm3 = SoundBounds.VOLUME_MAX_CM3,
            normalizedWallMm = SoundBounds.WALL_MAX_MM,
            normalizedMouthMm2 = SoundBounds.MOUTH_MAX_MM2
        )
    }

    /** 极微：低于下限，归一化值夹紧到下限，避免下游除零。 */
    fun tiny(): SoundResult {
        return SoundResult(
            kind = FallbackKind.TINY,
            code = FallbackCode.TINY,
            valid = false,
            message = "参数低于工艺下限，按极小件兜底",
            baseFreqHz = 0.0,
            holeCount = 0,
            clayMassGrams = 0.0,
            normalizedVolumeCm3 = SoundBounds.VOLUME_MIN_CM3,
            normalizedWallMm = SoundBounds.WALL_MIN_MM,
            normalizedMouthMm2 = SoundBounds.MOUTH_MIN_MM2
        )
    }

    /**
     * 正常件轻量估计：基频随哨口与容积比开方，需泥量按内腔体积乘密度；
     * 孔数截断在 0..8。所有比值先挡非正，不出现除零与负根号。
     */
    private fun normalEstimate(input: SoundInput): SoundResult {
        val ratio = input.mouthMm2 / input.volumeCm3
        val guardedRatio = if (ratio > 0.0) ratio else 0.0
        val freq = 180.0 * sqrt(guardedRatio)
        val holes = input.holes.coerceIn(0, 8)
        val radiusCm = (3.0 * input.volumeCm3 / (4.0 * PI)).pow(1.0 / 3.0)
        val innerVolumeCm3 = 4.0 / 3.0 * PI * radiusCm.pow(3.0)
        val mass = innerVolumeCm3 * 1.8
        return SoundResult(
            kind = FallbackKind.NORMAL,
            code = FallbackCode.OK,
            valid = true,
            message = "参数落在工艺区间，已完成轻量估计",
            baseFreqHz = freq,
            holeCount = holes,
            clayMassGrams = if (mass > 0.0) mass else 0.0,
            normalizedVolumeCm3 = input.volumeCm3,
            normalizedWallMm = input.wallMm,
            normalizedMouthMm2 = input.mouthMm2
        )
    }

    /** 批量解析：逐条独立兜底，保留全部结果。 */
    fun resolveAll(inputs: List<SoundInput>): List<SoundResult> {
        return inputs.map { resolve(it) }
    }

    /** 孔数取整兜底：外部回填时先截断到非负。 */
    fun clampHoles(holes: Int): Int {
        return holes.coerceIn(0, 8)
    }

    /** 浮点值夹紧：非有限值回退到下限，再按区间截断。 */
    fun clampValue(value: Double, min: Double, max: Double): Double {
        if (!value.isFinite()) {
            return min
        }
        return value.coerceIn(min, max)
    }

    /** 批量孔数取整，供统计前清洗。 */
    fun floorHoles(holes: Int): Int {
        return floor(clampHoles(holes).toDouble()).toInt()
    }
}
