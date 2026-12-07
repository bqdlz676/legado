package io.legado.app.core.host.fanleafblank

/**
 * 兜底判定宿主：六类异常输入各返确定结果，全程不抛异常、不返 null。
 * 判定顺序写死在 [detect] 内：先非有限数，再零与负，最后极巨极微，
 * 同一输入只归第一命中的类别，避免一类料被两处重复登记。
 */
class FanleafblankHost {

    /** 入口：包输入对象判定；成立也返回结果对象，只是 matched 为假。 */
    fun evaluate(input: FanleafblankInput): FanleafblankResult {
        return classify(input.boneCount, input.boneLengthMm, input.openingAngleDeg)
    }

    /** 直传三项的重载：台账逐条登记时不必先包输入对象。 */
    fun classify(boneCount: Int, boneLengthMm: Double, openingAngleDeg: Double): FanleafblankResult {
        val sanitized = sanitize(boneCount, boneLengthMm, openingAngleDeg)
        val code = detect(sanitized)
        val blank = BlankCase.of(code)
        return FanleafblankResult(
            reasonCode = blank.code,
            caseKey = blank.key,
            reasonLabel = blank.label,
            suggestion = blank.suggestion,
            priority = blank.priority,
            fallbackArcMm = 0.0,
            fallbackAreaSqMm = 0.0,
            fallbackThicknessMm = 0.0,
            matched = blank != BlankCase.NONE,
        )
    }

    /** 批量兜底：逐条独立判定，返回顺序与入参一致。 */
    fun evaluateAll(inputs: List<FanleafblankInput>): List<FanleafblankResult> {
        val out = ArrayList<FanleafblankResult>(inputs.size)
        for (input in inputs) {
            out.add(evaluate(input))
        }
        return out
    }

    /** 输入清洗：把有限性标记拆到视图上，判定逻辑不再重复调用 isFinite。 */
    fun sanitize(boneCount: Int, length: Double, angle: Double): SanitizedInput {
        return SanitizedInput(
            boneCount = boneCount,
            length = length,
            angle = angle,
            lengthFinite = length.isFinite(),
            angleFinite = angle.isFinite(),
        )
    }

    /**
     * 原因判定：顺序即优先级。
     * 1. 骨长或开度角非有限（NaN/无穷）→ 全 NaN 类；
     * 2. 骨数为 0 → 空扇骨；
     * 3. 骨长恰为 0 → 零骨长；
     * 4. 开度角为负 → 负开度；
     * 5. 任一分量超上限 → 极巨；
     * 6. 任一分量低于下限（且不属于前五类）→ 极微；
     * 7. 其余成立。
     */
    private fun detect(s: SanitizedInput): Int {
        if (s.allNonFinite) return BLANK_ALL_NAN
        if (isEmptyBones(s.boneCount)) return BLANK_EMPTY_BONES
        if (isZeroLength(s.length)) return BLANK_ZERO_LENGTH
        if (isNegAngle(s.angle)) return BLANK_NEG_ANGLE
        if (isOversize(s.boneCount, s.length, s.angle)) return BLANK_OVERSIZE
        if (isUndersize(s.boneCount, s.length)) return BLANK_UNDERSIZE
        return BLANK_OK
    }

    /** 空扇骨判定：骨数恰为 0；负骨数也按缺料归此类。 */
    private fun isEmptyBones(boneCount: Int): Boolean = boneCount <= 0

    /** 零骨长判定：骨长恰为 0；负长度另归极巨极微之前不重复登记。 */
    private fun isZeroLength(length: Double): Boolean = length == 0.0

    /** 负开度判定：角度小于 0，方向录反。 */
    private fun isNegAngle(angle: Double): Boolean = angle < 0.0

    /** 极巨判定：骨数、骨长、开度角任一超上限即成立。 */
    private fun isOversize(boneCount: Int, length: Double, angle: Double): Boolean {
        return boneCount > BLANK_MAX_BONES ||
            length > BLANK_MAX_LENGTH_MM ||
            angle > BLANK_MAX_ANGLE_DEG
    }

    /**
     * 极微判定：骨数低于下限但非零、骨长低于下限但非零；
     * 开度角下限为 0，正角小于 0 不成立，故角不参与极微判定。
     */
    private fun isUndersize(boneCount: Int, length: Double): Boolean {
        val countSmall = boneCount in 1 until BLANK_MIN_BONES
        val lengthSmall = length > 0.0 && length < BLANK_MIN_LENGTH_MM
        return countSmall || lengthSmall
    }

    /** 类别键名直取：落账时用稳定字符串，不存中文。 */
    fun caseKeyOf(code: Int): String = BlankCase.of(code).key

    /** 补录建议直取：按结果原因码分派工序。 */
    fun suggestionOf(result: FanleafblankResult): String = result.suggestion

    /** 成立判定：原因码为 0 即未触发兜底。 */
    fun isHealthy(result: FanleafblankResult): Boolean = result.reasonCode == BLANK_OK

    /** 批量中命中兜底的条数：排补录清单时用。 */
    fun matchedCount(results: List<FanleafblankResult>): Int {
        return results.count { it.matched }
    }

    /** 批量中健康条数：未触发兜底的正常输入。 */
    fun healthyCount(results: List<FanleafblankResult>): Int {
        return results.count { !it.matched }
    }

    /** 按类别键名分桶：补录清单按类归拢，键名查不到归 NONE 桶。 */
    fun groupByKey(results: List<FanleafblankResult>): Map<String, List<FanleafblankResult>> {
        val buckets = HashMap<String, MutableList<FanleafblankResult>>()
        for (r in results) {
            val list = buckets.getOrPut(r.caseKey) { ArrayList() }
            list.add(r)
        }
        return buckets
    }

    /** 补录优先级直取：队列排序时数值越小越靠前。 */
    fun priorityOf(result: FanleafblankResult): Int = result.priority

    /** 单条兜底的下一动作文案：与建议一致，供卡片直读。 */
    fun nextAction(result: FanleafblankResult): String = result.suggestion

    /** 全部兜底类别键名：落账字典初始化时用，不含 NONE。 */
    fun allCaseKeys(): List<String> {
        return BlankCase.values().filter { it != BlankCase.NONE }.map { it.key }
    }

    /** 健康样本计数：批量中可直接进入排料的条目数。 */
    fun healthySample(results: List<FanleafblankResult>): List<FanleafblankResult> {
        return results.filter { isHealthy(it) }
    }
}
