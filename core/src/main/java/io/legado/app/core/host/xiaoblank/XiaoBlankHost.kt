package io.legado.app.core.host.xiaoblank

import kotlin.math.sqrt

/**
 * 箫声空态兜底宿主：空采样、单弦、零张力、全 NaN、极紧、极松六种输入各给确定对象。
 * 设计原则：任何分支都不抛异常、不返回 null；非法数值钳到安全范围后再给默认值。
 */
class XiaoBlankHost {

    /**
     * 主入口：先按列表形态判空与单弦，再逐样本查缺陷，命中第一个缺陷即归类。
     * 为什么只取第一个缺陷：空态汇报需要明确主情景，多个缺陷并存时由 messages 补充，
     * 不在一个 outcome 里塞多个情景，避免上层按情景分支时漏判。
     */
    fun analyze(samples: List<BlankSample>): BlankOutcome {
        if (samples.isEmpty()) return forEmpty()
        if (samples.size == 1 && classifyDefect(samples.first()) == null) {
            return forSingle(samples.first())
        }
        val defective = samples.firstOrNull { classifyDefect(it) != null }
        if (defective != null) {
            return when (classifyDefect(defective)) {
                DEFECT_ZERO_TENSION -> forZeroTension(defective)
                DEFECT_ALL_NAN -> forAllNaN(defective)
                DEFECT_TOO_TIGHT -> forTooTight(defective)
                DEFECT_TOO_LOOSE -> forTooLoose(defective)
                else -> forEmpty()
            }
        }
        return forSingle(samples.first())
    }

    /** 空采样：无弦可分析，基频与比给安全默认，messages 说明空态原因。 */
    fun forEmpty(): BlankOutcome {
        return BlankOutcome(
            scenario = SCENARIO_EMPTY,
            ok = false,
            errorCode = ERROR_EMPTY,
            baseFreq = 0.0,
            ratio = 1.0,
            safe = true,
            messages = listOf("空采样：列表为空，无弦可分析")
        )
    }

    /** 单弦：退化但合法，ok=true；没有对照基准，ratio 固定 1.0，不硬算相对比。 */
    fun forSingle(sample: BlankSample): BlankOutcome {
        val freq = safeFreq(sample)
        return BlankOutcome(
            scenario = SCENARIO_SINGLE,
            ok = true,
            errorCode = ERROR_SINGLE,
            baseFreq = freq,
            ratio = 1.0,
            safe = true,
            messages = listOf("单弦：仅一根弦，无对照基准，比值取 1.0")
        )
    }

    /** 零张力：弦不发声，基频钳为 0.0；保留样本信息供上层提示调弦。 */
    fun forZeroTension(sample: BlankSample): BlankOutcome {
        return BlankOutcome(
            scenario = SCENARIO_ZERO_TENSION,
            ok = false,
            errorCode = ERROR_ZERO_TENSION,
            baseFreq = 0.0,
            ratio = 1.0,
            safe = true,
            messages = listOf("零张力：张力为 0，弦不发声", "弦长=${sample.length}")
        )
    }

    /** 全 NaN：参数无法参与运算，全部替换为安全默认，不把 NaN 透传到统计层。 */
    fun forAllNaN(sample: BlankSample): BlankOutcome {
        return BlankOutcome(
            scenario = SCENARIO_ALL_NAN,
            ok = false,
            errorCode = ERROR_ALL_NAN,
            baseFreq = 0.0,
            ratio = 1.0,
            safe = true,
            messages = listOf("参数全 NaN：弦长与张力均非有限数，已置安全默认值")
        )
    }

    /** 极紧：张力超过上界，基频钳到上界对应的安全值，标记越界供上层降采样。 */
    fun forTooTight(sample: BlankSample): BlankOutcome {
        val capped = safeFreq(sample.copy(tension = sample.tension.coerceAtMost(TIGHT_THRESHOLD)))
        return BlankOutcome(
            scenario = SCENARIO_TOO_TIGHT,
            ok = false,
            errorCode = ERROR_TOO_TIGHT,
            baseFreq = capped,
            ratio = 1.0,
            safe = true,
            messages = listOf("极紧：张力超过上界，基频已钳制", "张力=${sample.tension}")
        )
    }

    /** 极松：张力低于下界，近似不发声，基频给 0.0，标记越界供上层检查松弦。 */
    fun forTooLoose(sample: BlankSample): BlankOutcome {
        return BlankOutcome(
            scenario = SCENARIO_TOO_LOOSE,
            ok = false,
            errorCode = ERROR_TOO_LOOSE,
            baseFreq = 0.0,
            ratio = 1.0,
            safe = true,
            messages = listOf("极松：张力低于下界，近似不发声", "张力=${sample.tension}")
        )
    }

    /**
     * 缺陷归类：返回缺陷标记，合法样本返回 null。
     * 判定顺序：先 NaN（NaN 参与大小比较恒为 false，必须先单独判），
     * 再零张力，再极紧/极松；弦长非正并入零张力处理，避免出现第七种未定义情景。
     */
    private fun classifyDefect(sample: BlankSample): Int? {
        if (sample.length.isNaN() && sample.tension.isNaN()) return DEFECT_ALL_NAN
        if (!sample.length.isFinite() || !sample.tension.isFinite()) return DEFECT_ALL_NAN
        if (sample.tension <= 0.0 || sample.length <= 0.0) return DEFECT_ZERO_TENSION
        if (sample.tension >= TIGHT_THRESHOLD) return DEFECT_TOO_TIGHT
        if (sample.tension < LOOSE_THRESHOLD) return DEFECT_TOO_LOOSE
        return null
    }

    /**
     * 批量兜底：逐样本归类，返回与输入等长的结果列表。
     * 为什么逐样本出结果：主入口只报主情景，批量场景需要看到每根弦各自落在哪种空态。
     */
    fun classifyEach(samples: List<BlankSample>): List<BlankOutcome> {
        if (samples.isEmpty()) return listOf(forEmpty())
        return samples.map { sample ->
            when (classifyDefect(sample)) {
                DEFECT_ZERO_TENSION -> forZeroTension(sample)
                DEFECT_ALL_NAN -> forAllNaN(sample)
                DEFECT_TOO_TIGHT -> forTooTight(sample)
                DEFECT_TOO_LOOSE -> forTooLoose(sample)
                else -> forSingle(sample)
            }
        }
    }

    /** 对外暴露单样本缺陷码；合法样本返回 null，供上层做预检分流。 */
    fun defectCode(sample: BlankSample): Int? = classifyDefect(sample)

    /** 极紧判定：张力达到上界即越界；阈值固定，测试可逐点覆盖边界。 */
    fun isTooTight(tension: Double): Boolean = tension.isFinite() && tension >= TIGHT_THRESHOLD

    /** 极松判定：张力为正但低于下界；零张力单独归零张力情景，不在此重复。 */
    fun isTooLoose(tension: Double): Boolean = tension.isFinite() && tension > 0.0 && tension < LOOSE_THRESHOLD

    /** 通用兜底对象：未知异常路径也返回确定结果，保证调用方拿到的不是 null。 */
    fun safeDefault(): BlankOutcome {
        return BlankOutcome(
            scenario = SCENARIO_EMPTY,
            ok = false,
            errorCode = ERROR_EMPTY,
            baseFreq = 0.0,
            ratio = 1.0,
            safe = true,
            messages = listOf("通用兜底：未归类输入已置安全默认值")
        )
    }

    /** 错误码转情景名；未知码映射到空采样情景，保持返回值非空。 */
    fun scenarioOf(code: Int): String = when (code) {
        ERROR_SINGLE -> SCENARIO_SINGLE
        ERROR_ZERO_TENSION -> SCENARIO_ZERO_TENSION
        ERROR_ALL_NAN -> SCENARIO_ALL_NAN
        ERROR_TOO_TIGHT -> SCENARIO_TOO_TIGHT
        ERROR_TOO_LOOSE -> SCENARIO_TOO_LOOSE
        else -> SCENARIO_EMPTY
    }

    /** 整批是否全部安全：只要链路不崩 safe 恒 true；这里汇总确认无一条崩路径。 */
    fun batchSafe(samples: List<BlankSample>): Boolean {
        return classifyEach(samples).all { it.safe }
    }

    /** 挑出零张力样本：供调弦提示只列需要紧弦的弦，不混入其他缺陷。 */
    fun zeroTensionSamples(samples: List<BlankSample>): List<BlankSample> {
        return samples.filter { classifyDefect(it) == DEFECT_ZERO_TENSION }
    }

    /** 挑出极紧样本：张力达到上界的弦，供降采样或松弦提示使用。 */
    fun tightSamples(samples: List<BlankSample>): List<BlankSample> {
        return samples.filter { classifyDefect(it) == DEFECT_TOO_TIGHT }
    }

    /** 挑出极松样本：张力低于下界的弦，供紧弦提示使用。 */
    fun looseSamples(samples: List<BlankSample>): List<BlankSample> {
        return samples.filter { classifyDefect(it) == DEFECT_TOO_LOOSE }
    }

    /** 全 NaN 样本列表：参数无法运算的弦，需要上层重新采集。 */
    fun nanSamples(samples: List<BlankSample>): List<BlankSample> {
        return samples.filter { classifyDefect(it) == DEFECT_ALL_NAN }
    }

    /** 批量情景计数：逐样本归类后按情景名聚合，供空态概览直接展示。 */
    fun scenarioCount(samples: List<BlankSample>): Map<String, Int> {
        return classifyEach(samples).groupingBy { it.scenario }.eachCount()
    }

    /** 安全基频：弦长与张力先钳到正数再套公式，保证任何输入都算出有限值。 */
    private fun safeFreq(sample: BlankSample): Double {
        val length = sample.length.coerceAtLeast(MIN_POSITIVE)
        val tension = sample.tension.coerceAtLeast(0.0).coerceAtMost(TIGHT_THRESHOLD)
        return sqrt(tension) / (2.0 * length)
    }

    companion object {
        /** 六种情景名，固定字符串，供统计与上报对齐。 */
        const val SCENARIO_EMPTY = "empty"
        const val SCENARIO_SINGLE = "single"
        const val SCENARIO_ZERO_TENSION = "zero_tension"
        const val SCENARIO_ALL_NAN = "all_nan"
        const val SCENARIO_TOO_TIGHT = "too_tight"
        const val SCENARIO_TOO_LOOSE = "too_loose"

        /** 错误码与情景一一对应：1 空；2 单弦；3 零张力；4 全 NaN；5 极紧；6 极松。 */
        const val ERROR_EMPTY = 1
        const val ERROR_SINGLE = 2
        const val ERROR_ZERO_TENSION = 3
        const val ERROR_ALL_NAN = 4
        const val ERROR_TOO_TIGHT = 5
        const val ERROR_TOO_LOOSE = 6

        /** 内部缺陷标记，不对外暴露。 */
        private const val DEFECT_ZERO_TENSION = 1
        private const val DEFECT_ALL_NAN = 2
        private const val DEFECT_TOO_TIGHT = 3
        private const val DEFECT_TOO_LOOSE = 4

        /** 极紧上界与极松下界；超过/低于即判越界，阈值固定便于测试逐点覆盖。 */
        const val TIGHT_THRESHOLD = 1.0e10
        const val LOOSE_THRESHOLD = 1.0e-6
        private const val MIN_POSITIVE = 1.0e-9
    }
}
