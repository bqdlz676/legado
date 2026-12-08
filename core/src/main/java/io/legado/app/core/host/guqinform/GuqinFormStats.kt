package io.legado.app.core.host.guqinform

/**
 * 古琴音位汇总统计：把一组 FormResult 归并成可上报的计数与均值。
 * 适用条件：结果对象已由 Host 产出；这里只做归并，不重新做物理推算。
 */
class GuqinFormStats {

    /**
     * 汇总整组结果。
     * 为什么均值只取 ok 样本：错误码样本的基频比为 null，纳入会把均值拖成 NaN；
     * 无效样本改由 errorByCode 单独计数，两条口径互不污染。
     */
    fun summarize(results: List<FormResult>, sampleCount: Int): FormStats {
        val valid = results.filter { it.ok }
        val ratios = valid.mapNotNull { it.freqRatio }
        val meanRatio = if (ratios.isEmpty()) 0.0 else ratios.average()
        val errorByCode = results
            .filter { !it.ok }
            .groupingBy { it.errorCode }
            .eachCount()
        return FormStats(
            sampleCount = sampleCount,
            validCount = valid.size,
            errorByCode = errorByCode,
            meanFreqRatio = meanRatio,
            overtoneTotal = valid.sumOf { it.overtones.size },
            huiTotal = valid.sumOf { it.hui.size }
        )
    }

    /**
     * 便捷重载：直接从采样列表出发，先逐根分析再汇总。
     * 为什么保留这个入口：调用方常常手里只有采样，避免外层再拼一次结果列表。
     */
    fun summarizeSamples(host: GuqinFormHost, samples: List<StringSample>): FormStats {
        val perSample = samples.map { host.analyzeOne(it) }
        return summarize(perSample, samples.size)
    }

    /** 可闻样本条数：基频落在可闻频段的 ok 结果计数；越界样本不进可闻统计。 */
    fun audibleCount(results: List<FormResult>, host: GuqinFormHost): Int {
        return results.count { it.ok && host.inAudibleBand(it.baseFreq) }
    }

    /** 非法样本条数：ok=false 的结果计数，与有效数互补。 */
    fun invalidSampleCount(results: List<FormResult>): Int = results.count { !it.ok }

    /** 有效样本条数：ok=true 的结果计数，供上层直接取用，不必再 filter 一遍。 */
    fun validSampleCount(results: List<FormResult>): Int = results.count { it.ok }

    /** 平均每根弦展开的泛音条数；空结果返回 0.0。 */
    fun meanOvertonePerSample(results: List<FormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.overtones.size }.average()
    }

    /** 平均每根弦给出的徽位条数；空结果返回 0.0。 */
    fun meanHuiPerSample(results: List<FormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.hui.size }.average()
    }

    /**
     * 单独提取错误码分布：供上层按码型分组排查，不必展开完整统计对象。
     * 只统计 ok=false 的结果；正常样本不进错误分布表。
     */
    fun aggregateErrorCodes(results: List<FormResult>): Map<Int, Int> {
        return results.filter { !it.ok }.groupingBy { it.errorCode }.eachCount()
    }

    /**
     * 取整组中最高的有效基频比；全非法返回 null。
     * 为什么返回可空：没有有效样本时“最高比”没有定义，给 1.0 会冒充正常基准。
     */
    fun dominantRatio(results: List<FormResult>): Double? {
        val ratios = results.mapNotNull { it.freqRatio }
        return if (ratios.isEmpty()) null else ratios.maxOrNull()
    }

    /**
     * 徽位覆盖率：带音高比的徽位占全部徽位的比例。
     * 覆盖率低说明弦长参数异常，多数节点落不到有效位置，上层应提示重新采样。
     * 预留，尚未接线：当前主源与测试均未调用本方法。
     */
    fun huiCoverage(hui: List<HuiPosition>): Double {
        if (hui.isEmpty()) return 0.0
        val usable = hui.count { it.noteRatio != null }
        return usable.toDouble() / hui.size
    }

    /**
     * 平均展开泛音阶数：衡量泛音列覆盖宽度。
     * 只统计 ok 结果；错误分支 overtoneCount 为 0，纳入会拉低均值。
     */
    fun meanOvertoneOrder(results: List<FormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.overtoneCount }.average()
    }

    /**
     * 合并两份统计：计数相加、错误码分布归并、均值按样本数重算。
     * 适用条件：两份统计来自同一 Host 口径；跨口径合并前需先对齐错误码表。
     * 预留，尚未接线：当前主源与测试均未调用本方法。
     */
    fun merge(first: FormStats, second: FormStats): FormStats {
        val totalSamples = first.sampleCount + second.sampleCount
        val valid = first.validCount + second.validCount
        val mergedErrors = (first.errorByCode.keys + second.errorByCode.keys).associateWith { code ->
            first.errorByCode.getOrDefault(code, 0) + second.errorByCode.getOrDefault(code, 0)
        }
        val meanRatio = if (totalSamples == 0) 0.0 else {
            (first.meanFreqRatio * first.validCount + second.meanFreqRatio * second.validCount) / valid.coerceAtLeast(1)
        }
        return FormStats(
            sampleCount = totalSamples,
            validCount = valid,
            errorByCode = mergedErrors,
            meanFreqRatio = meanRatio,
            overtoneTotal = first.overtoneTotal + second.overtoneTotal,
            huiTotal = first.huiTotal + second.huiTotal
        )
    }

    /**
     * 错误码转中文短名，供上报与空态展示使用。
     * 未知码返回“其他”，不抛异常；新增错误码时先补这里的映射。
     * 预留，尚未接线：当前主源与测试均未调用本方法。
     */
    fun labelOf(code: Int): String = when (code) {
        GuqinFormHost.ERROR_OK -> "正常"
        GuqinFormHost.ERROR_EMPTY -> "空采样"
        GuqinFormHost.ERROR_LENGTH_NONPOSITIVE -> "弦长非正"
        GuqinFormHost.ERROR_TENSION_NONPOSITIVE -> "张力非正"
        GuqinFormHost.ERROR_MASS_NONPOSITIVE -> "线密度非正"
        GuqinFormHost.ERROR_NOT_FINITE -> "非有限数"
        GuqinFormHost.ERROR_OUT_OF_RANGE -> "越界过大"
        else -> "其他"
    }
}
