package io.legado.app.core.host.stemcrackblank

import kotlin.math.isFinite

/**
 * 兜底 Host：识别六种情形 → 夹紧归一 → 返回确定对象。
 * 识别顺序写死：先判全 NaN，再判空身，再按单项异常分派；顺序影响分支归属注释。
 */
class StemCrackBlankHost {

    /**
     * 通用归一入口：无论输入多残缺都返回非空对象。
     * 为什么不抛异常：上层统计与排序可能喂入历史脏数据，必须有确定回退。
     */
    fun resolve(input: BlankInput): BlankCanonical {
        val nonFinite = !input.bowlInnerDiameterMm.isFinite() ||
            !input.bowlDepthMm.isFinite() ||
            !input.stemLengthMm.isFinite()
        if (nonFinite) {
            return buildCanonical(BlankCase.ALL_NAN)
        }
        val emptyBody = input.bowlInnerDiameterMm <= 0.0 &&
            input.bowlDepthMm <= 0.0 &&
            input.stemLengthMm <= 0.0
        if (emptyBody) {
            return buildCanonical(BlankCase.EMPTY_BODY)
        }
        if (input.bowlDepthMm <= 0.0) {
            return buildCanonical(BlankCase.ZERO_DEPTH, input)
        }
        if (input.stemLengthMm < 0.0) {
            return buildCanonical(BlankCase.NEGATIVE_STEM, input)
        }
        val overLarge = input.bowlInnerDiameterMm > BLANK_DIAMETER_MAX ||
            input.bowlDepthMm > BLANK_DEPTH_MAX ||
            input.stemLengthMm > BLANK_STEM_MAX
        if (overLarge) {
            return buildCanonical(BlankCase.OVER_LARGE, input)
        }
        val underMicro = input.bowlInnerDiameterMm < BLANK_DIAMETER_MIN ||
            input.bowlDepthMm < BLANK_DEPTH_MIN ||
            input.stemLengthMm < BLANK_STEM_MIN
        if (underMicro) {
            return buildCanonical(BlankCase.UNDER_MICRO, input)
        }
        // 合法输入原样归一：夹紧仅作防御，clamped 标记为 false。
        return buildCanonical(BlankCase.EMPTY_BODY, input).copy(
            caseCode = 0,
            caseLabel = "合法",
            note = "参数在区间内",
            clamped = false,
        )
    }

    /** 六种具名工厂：测试与调用方可直接取确定兜底对象。 */
    fun emptyBody(): BlankCanonical = buildCanonical(BlankCase.EMPTY_BODY)

    fun zeroDepth(): BlankCanonical =
        buildCanonical(BlankCase.ZERO_DEPTH, BlankInput(12.0, 0.0, 90.0))

    fun negativeStem(): BlankCanonical =
        buildCanonical(BlankCase.NEGATIVE_STEM, BlankInput(12.0, 18.0, -15.0))

    fun allNaN(): BlankCanonical = buildCanonical(BlankCase.ALL_NAN)

    fun overLarge(): BlankCanonical =
        buildCanonical(BlankCase.OVER_LARGE, BlankInput(60.0, 90.0, 220.0))

    fun underMicro(): BlankCanonical =
        buildCanonical(BlankCase.UNDER_MICRO, BlankInput(3.0, 5.0, 8.0))

    /** 六分支一次取齐：供批次统计与对照展示直接使用，顺序与枚举一致。 */
    fun allFallbacks(): List<BlankCanonical> {
        return listOf(emptyBody(), zeroDepth(), negativeStem(), allNaN(), overLarge(), underMicro())
    }

    /** 组装归一对象：缺省分支三尺寸回标称值；残缺分支逐项夹紧并留动作记录。 */
    private fun buildCanonical(
        case: BlankCase,
        input: BlankInput = BlankInput(BLANK_DEFAULT_DIAMETER, BLANK_DEFAULT_DEPTH, BLANK_DEFAULT_STEM),
    ): BlankCanonical {
        val diameter = clampOrDefault(
            input.bowlInnerDiameterMm, BLANK_DIAMETER_MIN, BLANK_DIAMETER_MAX, BLANK_DEFAULT_DIAMETER
        )
        val depth = clampOrDefault(
            input.bowlDepthMm, BLANK_DEPTH_MIN, BLANK_DEPTH_MAX, BLANK_DEFAULT_DEPTH
        )
        val stem = clampOrDefault(
            input.stemLengthMm, BLANK_STEM_MIN, BLANK_STEM_MAX, BLANK_DEFAULT_STEM
        )
        val actions = listOf(
            BlankFieldAction(
                "内径", input.bowlInnerDiameterMm, diameter,
                actionOf(input.bowlInnerDiameterMm, BLANK_DIAMETER_MIN, BLANK_DIAMETER_MAX, BLANK_DEFAULT_DIAMETER),
            ),
            BlankFieldAction(
                "钵深", input.bowlDepthMm, depth,
                actionOf(input.bowlDepthMm, BLANK_DEPTH_MIN, BLANK_DEPTH_MAX, BLANK_DEFAULT_DEPTH),
            ),
            BlankFieldAction(
                "柄长", input.stemLengthMm, stem,
                actionOf(input.stemLengthMm, BLANK_STEM_MIN, BLANK_STEM_MAX, BLANK_DEFAULT_STEM),
            ),
        )
        // clamped 标记：任一动作非无修正即记为被修正，供统计脏数据比例。
        val clamped = actions.any { it.action != BlankAction.NONE }
        return BlankCanonical(
            caseCode = case.code,
            caseLabel = case.label,
            diameterMm = diameter,
            depthMm = depth,
            stemLengthMm = stem,
            clamped = clamped,
            actions = actions,
            note = "兜底归一：${case.label}",
        )
    }

    /** 单字段归一：对外暴露夹紧口径，便于局部字段修补场景复用同一区间常数。 */
    fun normalizeDiameter(value: Double): Double =
        clampOrDefault(value, BLANK_DIAMETER_MIN, BLANK_DIAMETER_MAX, BLANK_DEFAULT_DIAMETER)

    fun normalizeDepth(value: Double): Double =
        clampOrDefault(value, BLANK_DEPTH_MIN, BLANK_DEPTH_MAX, BLANK_DEFAULT_DEPTH)

    fun normalizeStem(value: Double): Double =
        clampOrDefault(value, BLANK_STEM_MIN, BLANK_STEM_MAX, BLANK_DEFAULT_STEM)

    /** 批量归一：逐条独立，空批返回空表。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankCanonical> = inputs.map { resolve(it) }

    /** 幂等校验：同一残缺输入两次归一结果全等。 */
    fun resolveTwiceEqual(input: BlankInput): Boolean = resolve(input) == resolve(input)
}
