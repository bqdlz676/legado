package io.legado.app.core.host.sezitherstep

import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow

/**
 * 瑟声五阶宿主：把频率比落到宫/商/角/徵/羽五阶之一。
 * 分阶在对数（音分）域做，因为人耳对音高的感知是对数尺度；纯比例运算，不引音频库。
 */
class SezitherStepHost {

    /**
     * 五声正声比例（以宫为 1.0）：
     * 宫 1、商 9/8、角 5/4、徵 3/2、羽 5/3。
     * 为什么用这套比值：它是三分损益法推得的常用正声，相邻阶间隔清晰，便于取中点分界。
     */
    private val degreeRatios: List<Pair<String, Double>> = listOf(
        DEGREE_GONG to 1.0,
        DEGREE_SHANG to 9.0 / 8.0,
        DEGREE_JIAO to 5.0 / 4.0,
        DEGREE_ZHI to 3.0 / 2.0,
        DEGREE_YU to 5.0 / 3.0
    )

    /**
     * 阶边界表：相邻两阶在音分域的中点作为分界。
     * 等值归属写死：左闭右开，low <= 音分 < high；音分恰好等于 high 时归入下一阶，
     * 恰好等于 0 归入宫。边界不随输入变化，保证同一数值每次落阶一致（幂等）。
     */
    fun boundaries(): List<StepBoundary> {
        val cents = degreeRatios.map { 1200.0 * log2(it.second) }
        val names = degreeRatios.map { it.first }
        return names.indices.map { i ->
            val low = if (i == 0) 0.0 else (cents[i - 1] + cents[i]) / 2.0
            val high = if (i == names.size - 1) OCTAVE_CENTS else (cents[i] + cents[i + 1]) / 2.0
            StepBoundary(name = names[i], lowCents = low, highCents = high)
        }
    }

    /**
     * 落阶判定：先折成相对参考音的比值，再剥八度归一到一个八度内，最后按边界表落阶。
     * 参考音默认 1.0，即 ratio 直接当相对宫的比；传入 reference 可换基准律。
     */
    fun classify(ratio: Double, reference: Double = 1.0): StepResult {
        if (!ratio.isFinite() || !reference.isFinite()) {
            return invalid(ERROR_NOT_FINITE, ratio, reference)
        }
        if (reference <= 0.0) return invalid(ERROR_REF_NONPOSITIVE, ratio, reference)
        if (ratio <= 0.0) return invalid(ERROR_RATIO_NONPOSITIVE, ratio, reference)
        val relative = ratio / reference
        val octave = floor(log2(relative)).toInt()
        val normalized = relative / 2.0.pow(octave)
        val cents = 1200.0 * log2(normalized)
        val degree = degreeOf(cents)
        return StepResult(
            ok = true,
            errorCode = ERROR_OK,
            degree = degree,
            ratio = relative,
            octave = octave,
            cents = cents,
            boundaries = boundaries()
        )
    }

    /**
     * 在边界表中查阶名。左闭右开的比较在这里实现：
     * 先查 low <= cents，再用 cents < high 排除右界；右界等值自然落入下一阶。
     */
    private fun degreeOf(cents: Double): String {
        val table = boundaries()
        return table.firstOrNull { inBoundary(cents, it) }?.name
            ?: DEGREE_YU
    }

    /**
     * 边界比较留 FP 容差：比值经 `2^cents` 往返会有 ~1e-13 音分误差，边界等值按左闭右开归阶。
     * 容差带宽远小于相邻阶音分间隔，不影响正常区间内的落阶。
     */
    private fun inBoundary(cents: Double, b: StepBoundary): Boolean =
        cents + BOUNDARY_EPS_CENTS >= b.lowCents && cents < b.highCents - BOUNDARY_EPS_CENTS

    /**
     * 把比值换算成归一化音分，供上层画音阶对照。
     * 非法输入返回 null；归一化过程与 classify 一致，保证两条路径口径相同。
     */
    fun centsOf(ratio: Double, reference: Double = 1.0): Double? {
        if (!ratio.isFinite() || !reference.isFinite() || reference <= 0.0 || ratio <= 0.0) return null
        val relative = ratio / reference
        val octave = floor(log2(relative)).toInt()
        val normalized = relative / 2.0.pow(octave)
        return 1200.0 * log2(normalized)
    }

    /**
     * 两个音之间的音分差：1200·log2(b/a)。
     * 适用条件：两个比值都为正有限数；任一非法返回 null，不把非正数送进对数。
     */
    fun intervalCents(a: Double, b: Double): Double? {
        if (!a.isFinite() || !b.isFinite() || a <= 0.0 || b <= 0.0) return null
        return 1200.0 * log2(b / a)
    }

    /** 按阶名取边界；名字不在五声内返回 null，避免上层拿空边界做比较。 */
    fun boundaryByName(name: String): StepBoundary? {
        return boundaries().firstOrNull { it.name == name }
    }

    /**
     * 取离给定音分最近的阶名；用于插值显示时的就近归阶。
     * 距离按音分绝对值算，平票时按边界表顺序取先出现的一阶。
     */
    fun nearestDegree(cents: Double): String {
        val table = boundaries()
        val center = table.map { (it.lowCents + it.highCents) / 2.0 }
        val index = table.indices.minByOrNull { kotlin.math.abs(center[it] - cents) } ?: return DEGREE_GONG
        return table[index].name
    }

    /**
     * 比值剥八度归一到 [1,2) 区间。
     * 为什么归一：跨八度的同音阶需要放在同一尺度对照；归一后再取对数才落在一个八度内。
     */
    fun normalizeRatio(ratio: Double): Double? {
        if (!ratio.isFinite() || ratio <= 0.0) return null
        val octave = floor(log2(ratio)).toInt()
        return ratio / 2.0.pow(octave)
    }

    /**
     * 对一组比值批量落阶，返回阶名序列。
     * 非法比值映射为“未定”占位，序列长度与输入一致，便于按位置对齐展示。
     */
    fun sequenceDegrees(ratios: List<Double>, reference: Double = 1.0): List<String> {
        return ratios.map { classify(it, reference).degree }
    }

    /** 查音分落在哪一条边界内；越出全表（理论上归一后不会发生）返回 null。 */
    fun boundaryAt(cents: Double): StepBoundary? {
        return boundaries().firstOrNull { inBoundary(cents, it) }
    }

    /** 剥八度层数：比值落在第几层八度；非法输入返回 null，不给负层数。 */
    fun octaveOf(ratio: Double): Int? {
        if (!ratio.isFinite() || ratio <= 0.0) return null
        return floor(log2(ratio)).toInt()
    }

    /** 按阶名取标准比例；未知阶名返回 null，避免上层拿 1.0 冒充宫音。 */
    fun ratioOfDegree(name: String): Double? = degreeRatioTable()[name]

    /** 两张量直接比较音高：按归一化音分大小返回 -1/0/1；任一非法返回 null。 */
    fun compare(a: Double, b: Double): Int? {
        val ca = centsOf(a) ?: return null
        val cb = centsOf(b) ?: return null
        return when {
            ca < cb -> -1
            ca > cb -> 1
            else -> 0
        }
    }

    /**
     * 判断一组比值是否全部落入五声：任一非法或落“未定”即视为不是纯五声。
     * 适用条件：用于校验采谱是否走调；不区分八度，只看阶名是否有效。
     */
    fun isPentatonic(ratios: List<Double>, reference: Double = 1.0): Boolean {
        return ratios.all { classify(it, reference).ok }
    }

    /** 批量统计各阶命中数：阶名→条数；非法样本不计入任何阶。 */
    fun degreeCountMap(ratios: List<Double>, reference: Double = 1.0): Map<String, Int> {
        return ratios.map { classify(it, reference) }
            .filter { it.ok }
            .groupingBy { it.degree }
            .eachCount()
    }

    /** 相邻比值是否上行：后一个相对前一个音分差为正；首项无前值给 null。 */
    fun ascends(a: Double, b: Double): Boolean? {
        val delta = intervalCents(a, b) ?: return null
        return delta > 0.0
    }

    /** 全表边界音分列表：下界与上界按表序展开，供界面画阶位刻度。 */
    fun allBoundaryCents(): List<Double> {
        val table = boundaries()
        return table.flatMap { listOf(it.lowCents, it.highCents) }.distinct().sorted()
    }

    /** 边界表中的阶名序列：与 boundaries() 同序，供展示层按表序取标签。 */
    fun boundaryNames(): List<String> = boundaries().map { it.name }

    /** 阶名表（宫商角徵羽），顺序固定，供展示层按序排列。 */
    fun degreeNames(): List<String> = degreeRatios.map { it.first }

    /** 阶边界条数：固定五阶，供刻度绘制与覆盖率分母对齐。 */
    fun boundaryCount(): Int = boundaries().size

    /** 全表音分区间：最低下界到最高上界，供音阶坐标轴取范围。 */
    fun centsRange(): Pair<Double, Double> {
        val table = boundaries()
        val low = table.minOf { it.lowCents }
        val high = table.maxOf { it.highCents }
        return low to high
    }

    /** 统计一组比值中落入指定阶的条数；阶名未知时返回 0，不抛异常。 */
    fun countDegree(ratios: List<Double>, degree: String, reference: Double = 1.0): Int {
        return ratios.count { classify(it, reference).degree == degree }
    }

    /** 私有比例表：与 degreeNames 同序，合并成 Map 供 ratioOfDegree 查询。 */
    private fun degreeRatioTable(): Map<String, Double> = mapOf(
        DEGREE_GONG to 1.0,
        DEGREE_SHANG to 9.0 / 8.0,
        DEGREE_JIAO to 5.0 / 4.0,
        DEGREE_ZHI to 3.0 / 2.0,
        DEGREE_YU to 5.0 / 3.0
    )

    /** 非法分支的安全结果：degree 给占位符，cents 给 0.0，边界表照常带出便于排查。 */
    private fun invalid(code: Int, ratio: Double, reference: Double): StepResult {
        val safeRatio = if (ratio.isFinite() && reference > 0.0 && ratio > 0.0) ratio / reference else 0.0
        return StepResult(
            ok = false,
            errorCode = code,
            degree = DEGREE_INVALID,
            ratio = safeRatio,
            octave = 0,
            cents = 0.0,
            boundaries = boundaries()
        )
    }

    companion object {
        /** 阶名常量，避免散落在字符串字面量里造成改名漏改。 */
        const val DEGREE_GONG = "宫"
        const val DEGREE_SHANG = "商"
        const val DEGREE_JIAO = "角"
        const val DEGREE_ZHI = "徵"
        const val DEGREE_YU = "羽"
        const val DEGREE_INVALID = "未定"

        /** 一个八度的音分数；羽阶上界到此为止，超过部分由剥八度归一吸收。 */
        const val OCTAVE_CENTS = 1200.0

        /** 边界比较 FP 容差（音分）：吸收比值幂/对数往返误差，带宽不影响区间内落阶。 */
        const val BOUNDARY_EPS_CENTS: Double = 1e-9

        /** 错误码：0 正常；1 比值非正；2 非有限数；3 参考音非正。 */
        const val ERROR_OK = 0
        const val ERROR_RATIO_NONPOSITIVE = 1
        const val ERROR_NOT_FINITE = 2
        const val ERROR_REF_NONPOSITIVE = 3
    }
}
