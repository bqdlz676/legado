package io.legado.app.core.host.potplanterform

import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 盆身形制测算主机（potplanterform）。
 * 花盆按圆台建模：上口半径 R = mouthDia / 2，下口半径 r = baseDia / 2，高 H = height。
 * 全部计算为纯函数：同样的输入必得同样的输出，不依赖外部状态，便于幂等复测。
 */
object PotplanterFormHost {

    /** 口径与底径工艺下限（cm）：小于此值视为微样，不进入正式放样。 */
    const val MIN_DIA = 1.0

    /** 口径与底径工艺上限（cm）：大于此值视为超巨样。 */
    const val MAX_DIA = 1000.0

    /** 盆高工艺下限（cm）。 */
    const val MIN_HEIGHT = 1.0

    /** 盆高工艺上限（cm）。 */
    const val MAX_HEIGHT = 200.0

    /**
     * 尺寸校验，返回首个命中的错误码；全部通过返回 OK。
     * 判定顺序从“数本身不合法”到“形制不成立”再到“越界”，
     * 先拦非有限值，避免 NaN 参与比较把后续分支搅乱。
     */
    fun validate(mouthDia: Double, baseDia: Double, height: Double): PotplanterFormErr {
        if (!mouthDia.isFinite() || !baseDia.isFinite() || !height.isFinite()) {
            return PotplanterFormErr.INFINITE_INPUT
        }
        if (mouthDia < 0.0 || baseDia < 0.0 || height < 0.0) {
            return PotplanterFormErr.NEGATIVE_INPUT
        }
        if (mouthDia == 0.0) {
            return PotplanterFormErr.ZERO_MOUTH
        }
        if (baseDia == 0.0) {
            return PotplanterFormErr.ZERO_BASE
        }
        if (height == 0.0) {
            return PotplanterFormErr.ZERO_HEIGHT
        }
        if (mouthDia < baseDia) {
            return PotplanterFormErr.MOUTH_LT_BASE
        }
        if (mouthDia > MAX_DIA || baseDia > MAX_DIA || height > MAX_HEIGHT) {
            return PotplanterFormErr.OVER_MAX
        }
        if (mouthDia < MIN_DIA || baseDia < MIN_DIA || height < MIN_HEIGHT) {
            return PotplanterFormErr.UNDER_MIN
        }
        return PotplanterFormErr.OK
    }

    /** 圆台盆腔容积：V = π·H/12·(D² + D·d + d²)。 */
    internal fun volume(mouthDia: Double, baseDia: Double, height: Double): Double {
        val mouthSq = mouthDia * mouthDia
        val baseSq = baseDia * baseDia
        val cross = mouthDia * baseDia
        return PI * height / 12.0 * (mouthSq + cross + baseSq)
    }

    /** 口沿周长：C = π·D。口径是外沿直径，沿口一圈即圆周。 */
    internal fun rimCircumference(mouthDia: Double): Double = PI * mouthDia

    /** 盆壁母线（斜高）：l = sqrt(H² + ((D - d)/2)²)。 */
    internal fun slantHeight(mouthDia: Double, baseDia: Double, height: Double): Double {
        val radialDiff = (mouthDia - baseDia) / 2.0
        return sqrt(height * height + radialDiff * radialDiff)
    }

    /**
     * 盆壁用泥面积（侧面积）：S = π·(R + r)·l = π·(D + d)/2·l。
     * 只计侧壁，不计盆底；盆底另按圆形片料单独下料。
     */
    internal fun wallArea(mouthDia: Double, baseDia: Double, height: Double): Double {
        val slant = slantHeight(mouthDia, baseDia, height)
        return PI * (mouthDia + baseDia) / 2.0 * slant
    }

    /**
     * 主入口：先校验再测算。
     * 校验不通过直接返回 fail 出参，不进入几何公式；
     * 因此零尺寸、负尺寸都不会触发除零或开方异常。
     */
    fun compute(input: PotplanterFormInput): PotplanterFormOutcome {
        val err = validate(input.mouthDia, input.baseDia, input.height)
        if (err != PotplanterFormErr.OK) {
            return PotplanterFormOutcome.fail(err)
        }
        val vol = volume(input.mouthDia, input.baseDia, input.height)
        val rim = rimCircumference(input.mouthDia)
        val slant = slantHeight(input.mouthDia, input.baseDia, input.height)
        val area = wallArea(input.mouthDia, input.baseDia, input.height)
        return PotplanterFormOutcome.ok(
            PotplanterFormMeasure(vol, rim, area, slant)
        )
    }

    /** 便捷重载：直接给三个数值，内部组装输入对象。 */
    fun compute(mouthDia: Double, baseDia: Double, height: Double): PotplanterFormOutcome =
        compute(PotplanterFormInput(mouthDia, baseDia, height))

    /** 批量测算：逐条独立出参，坏样不影响其余样。 */
    fun computeAll(inputs: List<PotplanterFormInput>): List<PotplanterFormOutcome> =
        inputs.map { compute(it) }

    /** 盆底面积：π·(d/2)²，供片料下料与排水开孔复核。 */
    fun baseArea(baseDia: Double): Double = PI * baseDia * baseDia / 4.0

    /** 盆口面积：π·(D/2)²，与盆底面积对照看敞口程度。 */
    fun mouthArea(mouthDia: Double): Double = PI * mouthDia * mouthDia / 4.0

    /** 平均直径：(D + d) / 2，作为侧壁放样的中径参照。 */
    fun meanDiameter(mouthDia: Double, baseDia: Double): Double =
        (mouthDia + baseDia) / 2.0

    /** 深径比：H / D，值越大盆型越深，越小越扁。 */
    fun deepRatio(height: Double, mouthDia: Double): Double =
        if (mouthDia > 0.0) height / mouthDia else 0.0

    /** 壁面斜度：(R - r) / H，侧壁相对竖直方向的外撇程度。 */
    fun wallSlope(mouthDia: Double, baseDia: Double, height: Double): Double {
        if (height <= 0.0) return 0.0
        return ((mouthDia - baseDia) / 2.0) / height
    }

    /** 单位高度容泥量：V / H，横向摊开每厘米高对应的容积。 */
    fun volumePerHeight(volume: Double, height: Double): Double =
        if (height > 0.0) volume / height else 0.0

    /**
     * 由三向尺寸生成比例画像。
     * 仅在尺寸有效时计算；任何比例项都先判分母，避免除零。
     */
    fun profile(input: PotplanterFormInput): PotplanterFormProfile {
        val deep = deepRatio(input.height, input.mouthDia)
        val diff = input.mouthDia - input.baseDia
        val mean = meanDiameter(input.mouthDia, input.baseDia)
        val slope = wallSlope(input.mouthDia, input.baseDia, input.height)
        val perHeight = volumePerHeight(volume(input.mouthDia, input.baseDia, input.height), input.height)
        return PotplanterFormProfile(deep, diff, mean, slope, perHeight)
    }

    /** 按口径归尺寸档；口径非正直接归小盆，不抛异常。 */
    fun sizeClass(mouthDia: Double): PotplanterFormSizeClass = when {
        mouthDia < 8.0 -> PotplanterFormSizeClass.SMALL
        mouthDia < 16.0 -> PotplanterFormSizeClass.MEDIUM
        mouthDia < 30.0 -> PotplanterFormSizeClass.LARGE
        else -> PotplanterFormSizeClass.XLARGE
    }

    /** 口沿与底径之差：正值为敞口收底，负值（理论上）已在校验拦截。 */
    fun mouthBaseDiff(mouthDia: Double, baseDia: Double): Double = mouthDia - baseDia

    /** 口径底径比：D / d，敞口越大比值越高；底径为 0 时记 0 防除零。 */
    fun mouthBaseRatio(mouthDia: Double, baseDia: Double): Double =
        if (baseDia > 0.0) mouthDia / baseDia else 0.0

    /** 高底径比：H / d，看盆底承托高度；底径为 0 时记 0。 */
    fun heightBaseRatio(height: Double, baseDia: Double): Double =
        if (baseDia > 0.0) height / baseDia else 0.0

    /** 稳当度：底径达到口径一半以上视为着地稳，否则偏易倾侧。 */
    fun isStable(mouthDia: Double, baseDia: Double): Boolean =
        baseDia >= mouthDia * 0.5

    /**
     * 汇总评审：尺寸档、深径比、稳当度打包，评语按稳当与否给结论。
     * 输入不合法时仍返回评审对象，比例项归零，不让评审链路空转。
     */
    fun review(input: PotplanterFormInput): PotplanterFormReview {
        val pc = profile(input)
        val stable = isStable(input.mouthDia, input.baseDia)
        val note = when {
            !stable -> "底径偏窄，落地易倾侧"
            pc.deepRatio > 1.2 -> "盆型偏深，注意重心下压"
            pc.deepRatio < 0.5 -> "盆型偏扁，适合浅植"
            else -> "形制匀称，可入样"
        }
        return PotplanterFormReview(
            sizeClass = sizeClass(input.mouthDia),
            deepRatio = pc.deepRatio,
            stable = stable,
            note = note
        )
    }

    /** 侧壁投影宽度：(D - d) / 2，单侧外撇的水平展开量。 */
    fun sideOffset(mouthDia: Double, baseDia: Double): Double =
        (mouthDia - baseDia) / 2.0
}
