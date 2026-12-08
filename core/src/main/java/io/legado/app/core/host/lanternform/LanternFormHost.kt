package io.legado.app.core.host.lanternform

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 灯筐形制推算 Host：负责合法性校验与闭式几何推算。
 * 设计约束：越界一律返回错误码与回落对象，禁止抛异常；
 * 所有除法先判分母，禁止除零；非有限值在第一步就拦下。
 */
class LanternFormHost {

    /**
     * 校验入参，返回 FORM_CODE_* 错误码。
     *
     * 校验顺序写死为：非有限值 → 骨架径 → 灯高 → 灯面数。
     * 理由：NaN/Infinity 参与区间比较会全部失真，必须先剔除；
     * 几何量（径、高）先于结构量（面数），因为面数只影响分配不影响成筐与否。
     */
    fun validate(input: LanternFormInput): Int {
        if (!input.diameter.isFinite() || !input.height.isFinite()) {
            return FORM_CODE_NON_FINITE
        }
        if (input.diameter < FORM_MIN_DIAMETER || input.diameter > FORM_MAX_DIAMETER) {
            return FORM_CODE_DIAMETER
        }
        if (input.height < FORM_MIN_HEIGHT || input.height > FORM_MAX_HEIGHT) {
            return FORM_CODE_HEIGHT
        }
        if (input.faces < FORM_MIN_FACES || input.faces > FORM_MAX_FACES) {
            return FORM_CODE_FACES
        }
        return FORM_CODE_OK
    }

    /**
     * 推算一组形制参数。
     * 校验不通过时直接回落 invalid 对象，派生量不做半成品计算。
     * 为什么校验与派生收口在本入口：弦长、竹篾总长、糊纸面积与通量只随本入口闭式推算，外部不就地改几何口径，
     * 保证同一入参重复推算用料一致，非法件落成派生量全零的确定对象。
     */
    fun compute(input: LanternFormInput): LanternFormResult {
        val code = validate(input)
        if (code != FORM_CODE_OK) {
            return LanternFormResult.invalid(input, code)
        }

        val d = input.diameter
        val h = input.height
        val n = input.faces
        val chord = chordOf(d, n)

        val bamboo = bambooLength(d, h, n, chord)
        val paper = paperArea(d, h, n, chord)
        val flux = paper * FORM_PAPER_TRANSMITTANCE

        return LanternFormResult(
            ok = true,
            errorCode = FORM_CODE_OK,
            bambooLength = bamboo,
            paperArea = paper,
            fluxEstimate = flux,
            chord = chord,
            input = input
        )
    }

    /**
     * 竹篾总长 = 竖肋 + 腰箍 + 上下口收口弦。
     *
     * 竖肋：每面一根通高肋，n 根 × 灯高；
     * 腰箍：三道箍沿中径围合，每道周长 π·d；
     * 收口：上下两个 n 边形口沿，各 n 根弦长。
     * 这里把筐体按正棱柱估算，锥形收分的误差留给工艺层修整，本包不叠复杂模型。
     */
    private fun bambooLength(d: Double, h: Double, n: Int, chord: Double): Double {
        val ribs = n * h
        val hoops = FORM_HOOP_COUNT * PI * d
        val rims = 2.0 * n * chord
        return ribs + hoops + rims
    }

    /**
     * 糊纸面积 = 侧面灯面 + 上下收口多边形。
     *
     * 侧面积：n 块灯面展开为圆柱侧面积 π·d·h；
     * 收口面积：单个正 n 边形面积 = n/4 · 弦² · cot(π/n)，上下口各一片。
     * cot 拆成 cos/sin：n≥3 时 sin(π/n) 恒正，分母不会为零，无需额外判零。
     */
    private fun paperArea(d: Double, h: Double, n: Int, chord: Double): Double {
        val side = PI * d * h
        val angle = PI / n
        val sinA = sin(angle)
        val capSingle = if (sinA > 0.0) {
            (n / 4.0) * chord * chord * (cos(angle) / sinA)
        } else {
            0.0
        }
        return side + 2.0 * capSingle
    }

    /**
     * 批量推算：保持入参顺序，合法与非法结果混排，由 Stats 层分类汇总。
     * 纯函数：同一列表重复调用结果一致，便于幂等校验。
     */
    fun computeAll(inputs: List<LanternFormInput>): List<LanternFormResult> {
        return inputs.map { compute(it) }
    }

    /**
     * 单瓣几何拆解：只对合法结果计算，非法结果回落零值几何。
     * 面宽取中径周长均分；单瓣面积取侧面积均分；收口周长按弦长累加。
     */
    fun geometryOf(result: LanternFormResult): FormGeometry {
        if (!result.ok) {
            return FormGeometry(0.0, 0.0, 0.0, 0.0, FormGrade.SMALL)
        }
        val d = result.input.diameter
        val h = result.input.height
        val n = result.input.faces
        val faceWidth = PI * d / n
        val sideArea = PI * d * h
        val faceArea = sideArea / n
        val rimPerimeter = n * result.chord
        val slenderness = if (d > 0.0) h / d else 0.0
        return FormGeometry(
            faceWidth = faceWidth,
            faceArea = faceArea,
            rimPerimeter = rimPerimeter,
            slenderness = slenderness,
            grade = FormGrade.ofSlenderness(slenderness)
        )
    }

    /**
     * 竹篾下料清单：肋按面数通高，箍按三道围合，收口按上下口弦长。
     * 根数与长度分列，备料时点根数，裁切时取长度。
     */
    fun recipeOf(result: LanternFormResult): FormRecipe {
        if (!result.ok) {
            return FormRecipe(0, 0, 0, 0.0, 0.0, 0.0)
        }
        val d = result.input.diameter
        val h = result.input.height
        val n = result.input.faces
        return FormRecipe(
            ribCount = n,
            hoopCount = FORM_HOOP_COUNT,
            rimCount = 2 * n,
            ribLength = h,
            hoopLength = PI * d,
            rimLength = result.chord
        )
    }

    /** 错误码对应说明文案，查不到时回落通用提示，保证不返回 null。 */
    fun messageOf(code: Int): String {
        return FORM_ERROR_MESSAGES[code] ?: "形制参数未通过校验"
    }

    /**
     * 综合评估：结果 + 几何拆解 + 下料清单一次产出。
     * 供上层版式选型直接取用，避免在调用方重复拆解几何量。
     */
    fun assess(input: LanternFormInput): Triple<LanternFormResult, FormGeometry, FormRecipe> {
        val result = compute(input)
        return Triple(result, geometryOf(result), recipeOf(result))
    }
}
