package io.legado.app.core.host.fanribform

import kotlin.math.PI

/**
 * 形制计算宿主：入参越界只回错误码，不抛异常；
 * 所有折算都先做有限性校验，除法与开方一律先判零，避免除零溢出。
 */
class FanribformHost {

    /** 入口：先校验后折算；任何非法入参都返回三件零值并带对应错误码。 */
    fun evaluate(input: FanribformInput): FanribformResult {
        val code = validate(input)
        if (code != FANRIB_OK) {
            return FanribformResult(0.0, 0.0, 0.0, code)
        }
        val rad = degreesToRadians(input.openingAngleDeg)
        val arc = deriveArcLength(input.boneLengthMm, rad)
        val area = derivePaperArea(input.boneLengthMm, rad)
        val closed = deriveClosedThickness(input.boneCount, input.boneLengthMm)
        return FanribformResult(arc, area, closed, FANRIB_OK)
    }

    /** 批量估算：逐条独立判定，单条非法不拖累其余条目，返回顺序与入参一致。 */
    fun evaluateAll(inputs: List<FanribformInput>): List<FanribformResult> {
        val out = ArrayList<FanribformResult>(inputs.size)
        for (input in inputs) {
            out.add(evaluate(input))
        }
        return out
    }

    /**
     * 校验：有限性优先于区间判定，避免 NaN 参与区间比较时误判成立。
     * 返回第一个命中的错误码；全部通过返回 FANRIB_OK。
     */
    private fun validate(input: FanribformInput): Int {
        if (!input.boneLengthMm.isFinite() || !input.openingAngleDeg.isFinite()) {
            return FANRIB_ERR_NON_FINITE
        }
        if (input.boneCount !in FANRIB_MIN_BONES..FANRIB_MAX_BONES) {
            return FANRIB_ERR_BONE_COUNT
        }
        if (input.boneLengthMm < FANRIB_MIN_LENGTH_MM ||
            input.boneLengthMm > FANRIB_MAX_LENGTH_MM
        ) {
            return FANRIB_ERR_BONE_LENGTH
        }
        if (input.openingAngleDeg <= FANRIB_MIN_ANGLE_DEG ||
            input.openingAngleDeg > FANRIB_MAX_ANGLE_DEG
        ) {
            return FANRIB_ERR_ANGLE
        }
        return FANRIB_OK
    }

    /** 角度度转弧度：只做乘法不做除法，角度边界已由校验兜住。 */
    internal fun degreesToRadians(deg: Double): Double = deg * PI / 180.0

    /**
     * 扇面弧长：扇形外弧长 = 骨长 r × 圆心角弧度。
     * 适用条件：骨长为正、弧度有限；非法入参由上层拦截，这里给零值兜底。
     */
    internal fun deriveArcLength(boneLengthMm: Double, rad: Double): Double {
        if (boneLengthMm <= 0.0 || !rad.isFinite()) return 0.0
        return boneLengthMm * rad
    }

    /**
     * 需纸面积：扇形面积 = ½ r² θ（θ 弧度）。
     * 为什么用半圆公式而不是梯形近似：折扇展开即正扇形，半径统一为骨长。
     */
    internal fun derivePaperArea(boneLengthMm: Double, rad: Double): Double {
        if (boneLengthMm <= 0.0 || !rad.isFinite()) return 0.0
        val r2 = boneLengthMm * boneLengthMm
        return 0.5 * r2 * rad
    }

    /**
     * 收合厚度：先按骨长比例估单骨料厚，再乘骨数与叠压系数。
     * 为什么不除骨数：厚度是叠束方向的累加，骨数越多束越厚，故用乘法。
     */
    internal fun deriveClosedThickness(boneCount: Int, boneLengthMm: Double): Double {
        if (boneCount <= 0 || boneLengthMm <= 0.0) return 0.0
        val single = boneLengthMm * FANRIB_BONE_THICK_RATIO
        return boneCount * single * FANRIB_CLOSED_PACK_FACTOR
    }

    /** 骨数占比：单把扇骨数相对上限的松紧度，供排料参考；非法骨数回 0。 */
    fun boneCountRatio(boneCount: Int): Double {
        if (boneCount <= 0) return 0.0
        return boneCount.toDouble() / FANRIB_MAX_BONES.toDouble()
    }

    /**
     * 加裁用纸面积：扇面面积乘 1 加裁比例，留下修边余量。
     * 为什么不把余量摊进骨长：修边是纸面工序，与骨身尺寸无关，单列比例更准。
     */
    fun paperAreaWithAllowance(paperAreaSqMm: Double): Double {
        if (paperAreaSqMm <= 0.0) return 0.0
        return paperAreaSqMm * (1.0 + FANRIB_PAPER_ALLOWANCE)
    }

    /** 每股分摊弧长：外弧长除以骨数；骨数非正回零，禁止除零。 */
    fun arcPerBone(arcLengthMm: Double, boneCount: Int): Double {
        if (boneCount <= 0 || arcLengthMm <= 0.0) return 0.0
        return arcLengthMm / boneCount.toDouble()
    }

    /** 相邻骨在弧线上的间距：弧均分后的股距，排钉位时用。 */
    fun arcSpacing(arcLengthMm: Double, boneCount: Int): Double {
        return arcPerBone(arcLengthMm, boneCount)
    }

    /**
     * 扇形外轮廓周长：两段骨长加外弧；下料裁边时沿此轮廓走刀。
     * 骨长非法时回零，不拼出半条轮廓误导排料。
     */
    fun outlineLength(boneLengthMm: Double, arcLengthMm: Double): Double {
        if (boneLengthMm <= 0.0 || arcLengthMm <= 0.0) return 0.0
        return 2.0 * boneLengthMm + arcLengthMm
    }

    /** 外缘包边余量（毫米）：下料沿弧外扩的预留量，供排料取边距口径。 */
    fun edgeMarginMm(): Double = FANRIB_EDGE_MARGIN_MM

    /** 骨数校验单列：便于上层只问骨数是否成立，不必跑完整折算。 */
    internal fun checkBoneCount(boneCount: Int): Boolean {
        return boneCount in FANRIB_MIN_BONES..FANRIB_MAX_BONES
    }

    /** 骨长校验单列：有限且落在闭区间内。 */
    internal fun checkBoneLength(boneLengthMm: Double): Boolean {
        return boneLengthMm.isFinite() &&
            boneLengthMm >= FANRIB_MIN_LENGTH_MM &&
            boneLengthMm <= FANRIB_MAX_LENGTH_MM
    }

    /** 角度校验单列：大于 0 且不超半圆，有限。 */
    internal fun checkAngle(openingAngleDeg: Double): Boolean {
        return openingAngleDeg.isFinite() &&
            openingAngleDeg > FANRIB_MIN_ANGLE_DEG &&
            openingAngleDeg <= FANRIB_MAX_ANGLE_DEG
    }

    /** 规格视图转换：把输入包成 BoneSpec，供台账落账。 */
    fun toSpec(input: FanribformInput): BoneSpec {
        return BoneSpec(input.boneCount, input.boneLengthMm, input.openingAngleDeg)
    }
}
