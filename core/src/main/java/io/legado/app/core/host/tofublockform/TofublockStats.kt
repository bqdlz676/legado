package io.legado.app.core.host.tofublockform

/**
 * TofublockStats —— 批次形制统计。
 * 汇总整批豆料的推算量、可用率与错误码分布；非法记录不计入重量，只计入无效条数。
 */
class TofublockStats {

    /** 批次汇总结果：重量合计 + 有效/无效条数 + 平均折干出浆率。 */
    data class TofublockBatchSummary(
        val totalDryKg: Double,
        val totalWetKg: Double,
        val totalMilkKg: Double,
        val totalOkaraKg: Double,
        val validCount: Int,
        val invalidCount: Int,
        val avgMilkPerDry: Double,
    ) {
        /** 批次总条数：有效加无效，空批为 0。 */
        val totalCount: Int get() = validCount + invalidCount

        /** 可用率：有效条数占总条数；空批记 0，避免除零。 */
        val validRate: Double
            get() = if (totalCount == 0) 0.0 else validCount.toDouble() / totalCount
    }

    /**
     * 汇总整批结果。
     * 为什么坏数据不进重量合计：一条负干豆若计入合计，会把整批湿豆量拉偏，
     * 统计层只累加 isValid 的记录，坏单另走错误码分组排障。
     */
    fun summarize(results: List<TofublockResult>): TofublockBatchSummary {
        var valid = 0
        var invalid = 0
        var dry = 0.0
        var wet = 0.0
        var milk = 0.0
        var okara = 0.0
        var milkPerDrySum = 0.0

        for (r in results) {
            if (r.isValid) {
                valid += 1
                dry += r.dryBeanKg
                wet += r.wetBeanKg
                milk += r.soyMilkKg
                okara += r.okaraKg
                milkPerDrySum += r.milkPerDry
            } else {
                invalid += 1
            }
        }

        val avgMilkPerDry = if (valid == 0) 0.0 else milkPerDrySum / valid
        return TofublockBatchSummary(
            totalDryKg = dry,
            totalWetKg = wet,
            totalMilkKg = milk,
            totalOkaraKg = okara,
            validCount = valid,
            invalidCount = invalid,
            avgMilkPerDry = avgMilkPerDry,
        )
    }

    /**
     * 按错误码分组计数：便于定位是哪一类入参在拖批次后腿。
     * 合法记录归到 OK 桶；返回的 Map 永不返回 null，空批为空 Map。
     */
    fun groupByCode(results: List<TofublockResult>): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (r in results) {
            val key = r.errorCode
            bucket[key] = (bucket[key] ?: 0) + 1
        }
        return bucket
    }

    /**
     * 整批是否全部可用。
     * 为什么空批不算全可用：空数据不能被当成合格批次上报，避免“没录就是合格”。
     */
    fun allValid(results: List<TofublockResult>): Boolean {
        if (results.isEmpty()) return false
        return results.all { it.isValid }
    }

    /** 挑出本批可用记录：供排序、出浆估算等下游环节只吃干净数据。 */
    fun validOnly(results: List<TofublockResult>): List<TofublockResult> =
        results.filter { it.isValid }

    /** 挑出本批非法记录：附错误码说明，供排障清单逐条核对。 */
    fun invalidOnly(results: List<TofublockResult>): List<TofublockResult> =
        results.filter { !it.isValid }

    /** 按错误码取条数：某一类入参坏了多少条；没有该码时记 0。 */
    fun countByCode(results: List<TofublockResult>, code: Int): Int =
        groupByCode(results)[code] ?: 0

    /** 批均湿豆重：只在可用记录上平均；空批记 0，防除零。 */
    fun avgWetPerValid(results: List<TofublockResult>): Double {
        val valid = validOnly(results)
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.wetBeanKg } / valid.size
    }

    /** 批均豆渣量：与湿豆口径一致，只统计可用记录。 */
    fun avgOkaraPerValid(results: List<TofublockResult>): Double {
        val valid = validOnly(results)
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.okaraKg } / valid.size
    }

    /** 整批豆渣占出浆副产物的比例：豆渣 /（豆渣 + 豆浆），只在可用记录上算。 */
    fun okaraShare(results: List<TofublockResult>): Double {
        val valid = validOnly(results)
        if (valid.isEmpty()) return 0.0
        val okara = valid.sumOf { it.okaraKg }
        val milk = valid.sumOf { it.soyMilkKg }
        val total = okara + milk
        return if (total <= 0.0) 0.0 else okara / total
    }

    /** 等级分桶：按含水率把输入分三档；调用方传入宿主复用同一套判定口径。 */
    fun gradeBuckets(inputs: List<TofublockInput>, host: TofublockHost): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (input in inputs) {
            val code = host.classifyGrade(input).gradeCode
            bucket[code] = (bucket[code] ?: 0) + 1
        }
        return bucket
    }

    /** 湿豆最重的一条；空批返回 null，由调用侧判空。 */
    fun maxWet(results: List<TofublockResult>): TofublockResult? =
        validOnly(results).maxByOrNull { it.wetBeanKg }

    /** 湿豆最轻的一条；空批返回 null。 */
    fun minWet(results: List<TofublockResult>): TofublockResult? =
        validOnly(results).minByOrNull { it.wetBeanKg }

    /** 批均湿干比：复核录入倍数与增重是否吻合；空批记 0，防除零。 */
    fun avgWetDryRatio(inputs: List<TofublockInput>, host: TofublockHost): Double {
        if (inputs.isEmpty()) return 0.0
        var sum = 0.0
        var count = 0
        for (input in inputs) {
            val ratio = host.wetDryRatio(input)
            if (ratio > 0.0) {
                sum += ratio
                count += 1
            }
        }
        return if (count == 0) 0.0 else sum / count
    }

    /** 浆渣比：豆浆量 / 豆渣量，衡量滤渣松紧；分母为零记 0。 */
    fun milkToOkaraRatio(results: List<TofublockResult>): Double {
        val valid = validOnly(results)
        if (valid.isEmpty()) return 0.0
        val milk = valid.sumOf { it.soyMilkKg }
        val okara = valid.sumOf { it.okaraKg }
        return if (okara <= 0.0) 0.0 else milk / okara
    }

    /** 一致性提示条数：高倍数低含水率的可疑批次，供排产前复核。 */
    fun consistencyWarningCount(inputs: List<TofublockInput>, host: TofublockHost): Int =
        inputs.count { host.consistencyNote(it).isNotEmpty() }
}
