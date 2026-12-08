package io.legado.app.core.host.guqinform

import kotlin.math.sqrt

/**
 * 古琴音位宿主：把弦长/张力采样换算成基频比、泛音列、徽位分布。
 * 越界一律返回带错误码的结果对象，不抛异常；纯函数实现，同输入必得同输出（幂等）。
 */
class GuqinFormHost(
    /** 泛音列取到第几阶，默认 8 阶；阶数越大越靠近可闻上限，调用方按需要收窄。 */
    private val overtoneOrder: Int = DEFAULT_OVERTONES,
    /** 基准弦：显式传入时以它为 1.0 比；不传则用采样列表第一根。 */
    private val baseSample: StringSample? = null
) {

    /**
     * 校验单条采样，返回错误码；ERROR_OK 表示可参与运算。
     * 顺序为什么这样排：先判非有限数（NaN/Inf 会污染后面所有比较），
     * 再判长度、张力、线密度的符号，避免在非法值上开平方得到误导性结果。
     */
    private fun validate(s: StringSample): Int {
        if (!s.length.isFinite() || !s.tension.isFinite() || !s.linearMass.isFinite()) {
            return ERROR_NOT_FINITE
        }
        if (s.length <= 0.0) return ERROR_LENGTH_NONPOSITIVE
        if (s.tension <= 0.0) return ERROR_TENSION_NONPOSITIVE
        if (s.linearMass <= 0.0) return ERROR_MASS_NONPOSITIVE
        if (s.tension / s.linearMass > MAX_SAFE_RATIO) return ERROR_OUT_OF_RANGE
        return ERROR_OK
    }

    /**
     * 基频 f = 1/(2L)·sqrt(T/μ)。
     * 适用条件：采样已通过 validate；非法采样在这里返回 0.0，由上层按错误码丢弃，
     * 不在公式内部兜底改数值，保证计算过程可回溯。
     */
    fun baseFreq(s: StringSample): Double {
        if (validate(s) != ERROR_OK) return 0.0
        return sqrt(s.tension / s.linearMass) / (2.0 * s.length)
    }

    /**
     * 整组采样分析：先定基准弦，再算每根相对基准的基频比，
     * 最后展开泛音列与徽位分布。返回对象在任何分支下都非 null。
     */
    fun analyze(samples: List<StringSample>): FormResult {
        if (samples.isEmpty()) {
            return safeResult(ERROR_EMPTY, null, emptyList(), emptyList())
        }
        val reference = baseSample ?: samples.first()
        val refCode = validate(reference)
        if (refCode != ERROR_OK) {
            return safeResult(refCode, null, emptyList(), emptyList())
        }
        val refFreq = baseFreq(reference)
        val valid = samples.filter { validate(it) == ERROR_OK }
        if (valid.isEmpty()) {
            return safeResult(ERROR_NOT_FINITE, refFreq, emptyList(), emptyList())
        }
        val first = valid.first()
        val firstFreq = baseFreq(first)
        val ratio = if (refFreq > 0.0) firstFreq / refFreq else null
        val overtones = buildOvertones(firstFreq)
        val hui = buildHui(firstFreq)
        return FormResult(
            ok = true,
            errorCode = ERROR_OK,
            baseFreq = firstFreq,
            freqRatio = ratio,
            overtones = overtones,
            hui = hui,
            overtoneCount = overtones.size
        )
    }

    /** 单条采样分析：复用整组逻辑，包成只含一根弦的列表，保证两条路径口径一致。 */
    fun analyzeOne(sample: StringSample): FormResult = analyze(listOf(sample))

    /**
     * 对外暴露单条校验结果：上层可在不展开整组结果的前提下先筛掉非法采样。
     * 返回错误码表中的一项，ERROR_OK 表示可参与运算。
     */
    fun validateSample(sample: StringSample): Int = validate(sample)

    /**
     * 整组采样相对基准弦的频率比列表。
     * 为什么单独出列表：analyze 只给首根弦的比值，上层做序列对照时需要每根的比值；
     * 非法采样在列表中以 null 占位，不混入 0.0 冒充有效比。
     * 预留，尚未接线：当前主源与测试均未调用本方法。
     */
    fun analyzeRatios(samples: List<StringSample>): List<Double?> {
        if (samples.isEmpty()) return emptyList()
        val reference = baseSample ?: samples.first()
        if (validate(reference) != ERROR_OK) return samples.map { null }
        val refFreq = baseFreq(reference)
        return samples.map { s ->
            if (validate(s) != ERROR_OK || refFreq <= 0.0) null else baseFreq(s) / refFreq
        }
    }

    /**
     * 两根弦之间的音程比：f_b / f_a。
     * 适用条件：两根都合法；任一非法返回 null，不拿 0.0 比出无穷大。
     * 比值大于 1 表示 b 偏高，小于 1 表示 b 偏低，供定弦对照使用。
     */
    fun intervalBetween(a: StringSample, b: StringSample): Double? {
        if (validate(a) != ERROR_OK || validate(b) != ERROR_OK) return null
        val fa = baseFreq(a)
        val fb = baseFreq(b)
        if (fa <= 0.0) return null
        return fb / fa
    }

    /**
     * 按目标节点比例找最近的徽位。
     * 为什么用节点比而不是音高比：徽位定位看的是弦上位置，音高比是派生结果；
     * 找不到（表为空）返回 null，由上层提示无可用徽位。
     */
    fun nearestHui(targetRatio: Double): HuiPosition? {
        val table = HUI_RATIOS
        if (table.isEmpty() || !targetRatio.isFinite()) return null
        val index = table.indices.minByOrNull { kotlin.math.abs(table[it] - targetRatio) } ?: return null
        return HuiPosition(markIndex = index + 1, nodeRatio = table[index], noteRatio = 1.0 / table[index])
    }

    /**
     * 第 n 阶泛音的相对能量份额（弦振动理想模型：振幅约 1/n，能量约 1/n²）。
     * 适用条件：n>=1；份额只用于泛音列内部排序对照，不代表实测录音能量。
     */
    fun overtoneEnergyShare(order: Int): Double {
        val n = order.coerceAtLeast(1)
        return 1.0 / (n.toDouble() * n)
    }

    /**
     * 判断基频是否落在可闻频段。
     * 阈值取常用人声与琴音范围上下限；超出标记为不可闻，不参与主音呈现。
     */
    fun inAudibleBand(freq: Double): Boolean {
        return freq.isFinite() && freq >= AUDIBLE_LOW && freq <= AUDIBLE_HIGH
    }

    /**
     * 计算两弦定弦偏差：以音分表示 b 相对 a 的偏移。
     * 音分 = 1200·log2(比值)；非法输入返回 null，避免对数里出现非正数。
     * 预留，尚未接线：当前主源与测试均未调用本方法。
     */
    fun centsBetween(a: StringSample, b: StringSample): Double? {
        val ratio = intervalBetween(a, b) ?: return null
        if (ratio <= 0.0) return null
        return 1200.0 * kotlin.math.log2(ratio)
    }

    /** 徽位节点比例表的只读副本：上层画徽位刻度时取用，不直接改内部常量表。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun huiNodeRatios(): List<Double> = HUI_RATIOS.toList()

    /** 徽位总数：固定十三徽，供界面刻度与覆盖率分母对齐。 */
    fun huiCount(): Int = HUI_RATIOS.size

    /** 整组采样的基频列表：非法样本以 null 占位，序列长度与输入一致，便于按位对齐。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun sampleFreqList(samples: List<StringSample>): List<Double?> {
        return samples.map { s -> if (validate(s) == ERROR_OK) baseFreq(s) else null }
    }

    /** 泛音列是否全部可闻：逐阶检查赫兹是否落在可闻频段；基频非法返回 false。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun overtonesAudible(result: FormResult): Boolean {
        if (!result.ok) return false
        return result.overtones.all { it.hertz?.let { h -> inAudibleBand(h) } ?: false }
    }

    /**
     * 泛音列：第 n 阶泛音频率为基频的 n 倍（理想弦振动）。
     * 为什么从 1 开始：1 阶即基频本身，列入泛音列便于上层对照音程；
     * 阶数受 overtoneOrder 上限约束，避免采样极紧时泛音数量失控。
     */
    private fun buildOvertones(freq: Double): List<Overtone> {
        val count = overtoneOrder.coerceIn(1, MAX_OVERTONES)
        return (1..count).map { n ->
            Overtone(order = n, ratio = n.toDouble(), hertz = freq * n)
        }
    }

    /**
     * 徽位分布：十三徽的长度比写死为标准泛音节点位置。
     * 节点在弦上的比例 r 处按弦，所得音高为空弦的 1/r 倍；
     * 比例越靠近两端节点越偏，noteRatio 只在 r 落在 (0,1) 内时给出。
     */
    private fun buildHui(freq: Double): List<HuiPosition> {
        return HUI_RATIOS.mapIndexed { index, ratio ->
            val mark = index + 1
            val noteRatio = if (ratio > 0.0 && ratio < 1.0) 1.0 / ratio else null
            HuiPosition(markIndex = mark, nodeRatio = ratio, noteRatio = noteRatio)
        }
    }

    /** 构造错误分支的安全结果：列表给空表、赫兹类可空字段给 null，绝不留 null 容器。 */
    private fun safeResult(code: Int, refFreq: Double?, overtones: List<Overtone>, hui: List<HuiPosition>): FormResult {
        return FormResult(
            ok = false,
            errorCode = code,
            baseFreq = refFreq ?: 0.0,
            freqRatio = null,
            overtones = overtones,
            hui = hui,
            overtoneCount = overtones.size
        )
    }

    companion object {
        /** 错误码表：0 正常；1 空采样；2 弦长非正；3 张力非正；4 线密度非正；5 非有限数；6 越界过大。 */
        const val ERROR_OK = 0
        const val ERROR_EMPTY = 1
        const val ERROR_LENGTH_NONPOSITIVE = 2
        const val ERROR_TENSION_NONPOSITIVE = 3
        const val ERROR_MASS_NONPOSITIVE = 4
        const val ERROR_NOT_FINITE = 5
        const val ERROR_OUT_OF_RANGE = 6

        /** 默认展开泛音阶数；上限防止极紧采样产生过长列表。 */
        const val DEFAULT_OVERTONES = 8
        const val MAX_OVERTONES = 16

        /** 张力/线密度超过该比值判越界：对应基频高到失真，不进入正式排序。 */
        const val MAX_SAFE_RATIO = 1.0e12

        /** 可闻频段上下限（赫兹）：低于下限近似沉底，高于下限近似尖锐，均不进主音呈现。 */
        const val AUDIBLE_LOW = 20.0
        const val AUDIBLE_HIGH = 20000.0

        /** 十三徽长度比（自岳山向龙龈方向），取自常用泛音节点分数位，固定不随采样变化。 */
        val HUI_RATIOS: List<Double> = listOf(
            7.0 / 8, 6.0 / 7, 5.0 / 6, 4.0 / 5, 3.0 / 4,
            2.0 / 3, 3.0 / 5, 1.0 / 2, 2.0 / 5, 1.0 / 3,
            3.0 / 8, 1.0 / 4, 1.0 / 8
        )
    }
}
