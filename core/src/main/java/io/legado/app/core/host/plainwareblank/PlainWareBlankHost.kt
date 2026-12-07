package io.legado.app.core.host.plainwareblank

import kotlin.math.PI
import kotlin.math.isFinite

/**
 * 空器形兜底主机（blank 包执行层）。
 *
 * 设计目标：六种边界输入各返回确定对象——字段不缺、引用不为 null、过程不抛异常。
 * 坏分支统一回退到标准小件几何，不做半截推算；分支标签供统计层归类。
 */
class PlainWareBlankHost {

    /** 无参入口：空器形，直接给兜底对象并补一套确定几何。 */
    fun resolve(): PlainWareBlankModel {
        return withFallback(CASE_EMPTY, "未录入任何参数，按空器形兜底")
    }

    /**
     * 带参兜底解析。
     *
     * 分支判定顺序（写死，便于验收逐条对照）：
     *  1. 高度或口径非有限 → 全 NaN 分支；
     *  2. 口径非正 → 零口径分支；
     *  3. 耳数为负 → 负耳数分支；
     *  4. 器高超上限 → 极巨分支；
     *  5. 器高低于下限 → 极微分支；
     *  6. 其余视为有效，走简易形制推算。
     */
    fun resolve(heightMm: Double, mouthMm: Double, earCount: Int): PlainWareBlankModel {
        if (!heightMm.isFinite() || !mouthMm.isFinite()) {
            return withFallback(CASE_ALL_NAN, "高度或口径含 NaN/无穷，按全 NaN 兜底")
        }
        if (mouthMm <= 0.0) {
            return withFallback(CASE_ZERO_MOUTH, "口径为零或负，腹身无法展开")
        }
        if (earCount < 0) {
            return withFallback(CASE_NEG_EARS, "耳数为负，器物不存在该形态")
        }
        if (heightMm > BLANK_MAX_HEIGHT_MM) {
            return withFallback(CASE_HUGE, "器高超极巨上限，按残件兜底")
        }
        if (heightMm < BLANK_MIN_HEIGHT_MM) {
            return withFallback(CASE_TINY, "器高低于极微下限，按量测不可靠兜底")
        }
        return buildValid(heightMm, mouthMm, earCount)
    }

    /** 坏分支统一出口：几何字段用兜底常量算一遍，保证每条结果都有确定数值。 */
    private fun withFallback(tag: String, note: String): PlainWareBlankModel {
        val (volume, center, margin) = geometry(FALLBACK_HEIGHT_MM, FALLBACK_MOUTH_MM, FALLBACK_EARS)
        return PlainWareBlankModel(
            heightMm = FALLBACK_HEIGHT_MM,
            mouthMm = FALLBACK_MOUTH_MM,
            earCount = FALLBACK_EARS,
            volumeMm3 = volume,
            centerGravityMm = center,
            loadMarginKg = margin,
            caseTag = tag,
            note = note,
        )
    }

    /** 有效样本的简易推算：圆柱腹身，重心取腹高中点，余量为耳承重减自重。 */
    private fun buildValid(heightMm: Double, mouthMm: Double, earCount: Int): PlainWareBlankModel {
        val (volume, center, margin) = geometry(heightMm, mouthMm, earCount)
        return PlainWareBlankModel(
            heightMm = heightMm,
            mouthMm = mouthMm,
            earCount = earCount,
            volumeMm3 = volume,
            centerGravityMm = center,
            loadMarginKg = margin,
            caseTag = CASE_VALID,
            note = "有效器物，简易圆柱腹身推算",
        )
    }

    /**
     * 几何三元组：容积、重心高度、承重余量。
     * 与 form 包口径独立，避免跨包耦合；这里只兜底出有限确定值，不追求形制精度。
     */
    private fun geometry(heightMm: Double, mouthMm: Double, earCount: Int): Triple<Double, Double, Double> {
        val bodyDepth = heightMm * 0.62
        val volume = PI / 4.0 * mouthMm * mouthMm * bodyDepth
        val center = heightMm * 0.5
        val selfWeightKg = volume / 1000.0 * 8.5 / 1000.0
        val ratedLoadKg = earCount * mouthMm * mouthMm * 6.0e-4
        return Triple(volume, center, ratedLoadKg - selfWeightKg)
    }

    /** 批量兜底解析：逐条独立归类，单条坏值不波及其余条目。 */
    fun resolveAll(inputs: List<Triple<Double, Double, Int>>): List<PlainWareBlankModel> {
        return inputs.map { resolve(it.first, it.second, it.third) }
    }

    /**
     * 纯分支判定：只返回标签，不造几何结果。
     * 与 resolve 同一套顺序，供外层先分流再决定是否落库；判定逻辑单点维护。
     */
    fun classifyTag(heightMm: Double, mouthMm: Double, earCount: Int): String = when {
        !heightMm.isFinite() || !mouthMm.isFinite() -> CASE_ALL_NAN
        mouthMm <= 0.0 -> CASE_ZERO_MOUTH
        earCount < 0 -> CASE_NEG_EARS
        heightMm > BLANK_MAX_HEIGHT_MM -> CASE_HUGE
        heightMm < BLANK_MIN_HEIGHT_MM -> CASE_TINY
        else -> CASE_VALID
    }

    /** 器高规整：非有限值回退兜底高度；展示层与兜底分支共用同一口径。 */
    fun normalizeHeight(raw: Double): Double = if (raw.isFinite()) raw else FALLBACK_HEIGHT_MM

    /** 口径规整：非有限值回退兜底口径；负值不在此纠正，分支判定另行拦截。 */
    fun normalizeMouth(raw: Double): Double = if (raw.isFinite()) raw else FALLBACK_MOUTH_MM

    /** 耳数规整：负值回退 0；非法耳数仍由分支判定打标，这里只管展示值。 */
    fun normalizeEars(earCount: Int): Int = if (earCount < 0) 0 else earCount

    /** 兜底几何三元组对外暴露：坏分支字段来源可追溯，不藏在私有实现里。 */
    fun fallbackGeometry(): Triple<Double, Double, Double> {
        return geometry(FALLBACK_HEIGHT_MM, FALLBACK_MOUTH_MM, FALLBACK_EARS)
    }

    /** 是否落入任一坏分支：有效样本之外的标签都算兜底，统计层据此计数。 */
    fun isFallback(model: PlainWareBlankModel): Boolean = !model.isValid

    /** 取分支标签对应的人话说明；委托模型层对照表，避免两处文案漂移。 */
    fun describe(model: PlainWareBlankModel): String = describeCase(model.caseTag)

    /**
     * 六种边界输入的样例三元组。
     * 用途：自检与演示时逐条喂给 resolve，核对每种输入都有确定落点；
     * 顺序与分支判定顺序一致，便于逐条对照报告。
     */
    fun sixCaseInputs(): List<Triple<Double, Double, Int>> = listOf(
        Triple(0.0, 0.0, 0),
        Triple(100.0, 0.0, 2),
        Triple(100.0, 80.0, -1),
        Triple(Double.NaN, Double.NaN, 2),
        Triple(BLANK_MAX_HEIGHT_MM + 1.0, 80.0, 2),
        Triple(BLANK_MIN_HEIGHT_MM / 2.0, 80.0, 2),
    )

    /** 安全解析别名：与 resolve 同口径，强调“不抛异常、不返 null”的调用承诺。 */
    fun resolveSafely(heightMm: Double, mouthMm: Double, earCount: Int): PlainWareBlankModel {
        return resolve(heightMm, mouthMm, earCount)
    }

    /** 兜底常量一览：表单与文档展示用，避免硬编码散落各处。 */
    fun fallbackConstants(): Map<String, Double> = mapOf(
        "heightMm" to FALLBACK_HEIGHT_MM,
        "mouthMm" to FALLBACK_MOUTH_MM,
        "earCount" to FALLBACK_EARS.toDouble(),
    )

    /** 空器形标签常量回读；测试与外层断言统一引用，不写字面量。 */
    fun emptyCaseTag(): String = CASE_EMPTY

    /** 兜底耳数回读；与兜底高、口径同属一套默认形制。 */
    fun fallbackEarCount(): Int = FALLBACK_EARS
}
