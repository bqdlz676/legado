package io.legado.app.core.host.stringblank

/**
 * 兜底批量统计结果：按六种情形分别计数，正常条目单列。
 * 空批量时各计数回落零值，保证调用方拿到确定对象而不是 null。
 */
data class StringblankStats(
    val total: Int,
    val normal: Int,
    val fallback: Int,
    val emptyLimb: Int,
    val zeroString: Int,
    val negativeForce: Int,
    val allNan: Int,
    val oversize: Int,
    val undersize: Int,
    val deterministicCount: Int
)

/**
 * 兜底统计归集器：输入一批兜底模型，输出情形分布与确定性核验结果。
 * 计数一律先判条目存在再累加，空批量自然回落零，不存在除零路径。
 */
class StringblankStatsCollector {

    fun tally(items: List<StringblankModel>): StringblankStats {
        val total = items.size
        var normal = 0
        var fallback = 0
        var emptyLimb = 0
        var zeroString = 0
        var negativeForce = 0
        var allNan = 0
        var oversize = 0
        var undersize = 0
        var deterministic = 0

        for (item in items) {
            if (item.isDeterministic()) {
                deterministic += 1
            }
            when (item.code) {
                BLANK_OK -> normal += 1
                BLANK_EMPTY_LIMB -> emptyLimb += 1
                BLANK_ZERO_STRING -> zeroString += 1
                BLANK_NEGATIVE_FORCE -> negativeForce += 1
                BLANK_ALL_NAN -> allNan += 1
                BLANK_OVERSIZE -> oversize += 1
                BLANK_UNDERSIZE -> undersize += 1
            }
            if (item.isFallback()) {
                fallback += 1
            }
        }

        return StringblankStats(
            total = total,
            normal = normal,
            fallback = fallback,
            emptyLimb = emptyLimb,
            zeroString = zeroString,
            negativeForce = negativeForce,
            allNan = allNan,
            oversize = oversize,
            undersize = undersize,
            deterministicCount = deterministic
        )
    }

    // 兜底率：兜底条目占比；空批量回落零，语义为“没有可判样本”。
    fun fallbackRate(items: List<StringblankModel>): Double {
        if (items.isEmpty()) return 0.0
        return tally(items).fallback.toDouble() / items.size
    }

    // 指定情形件数：按码号取对应计数；未知码回落零。
    fun caseCount(items: List<StringblankModel>, code: Int): Int {
        val stats = tally(items)
        return when (code) {
            BLANK_EMPTY_LIMB -> stats.emptyLimb
            BLANK_ZERO_STRING -> stats.zeroString
            BLANK_NEGATIVE_FORCE -> stats.negativeForce
            BLANK_ALL_NAN -> stats.allNan
            BLANK_OVERSIZE -> stats.oversize
            BLANK_UNDERSIZE -> stats.undersize
            else -> 0
        }
    }

    // 确定性核验：批量条目是否全部为字段齐全的确定对象；空批量视为通过，无样本可判空。
    fun allDeterministic(items: List<StringblankModel>): Boolean {
        if (items.isEmpty()) return true
        val stats = tally(items)
        return stats.deterministicCount == stats.total
    }

    // 正常条目件数：未触发兜底的条目计数，供排产取数。
    fun normalCount(items: List<StringblankModel>): Int {
        return tally(items).normal
    }

    // 全脏条目件数：参数全 NaN 的计数，供数据清洗环节优先回源补录。
    fun allNanCount(items: List<StringblankModel>): Int {
        return tally(items).allNan
    }

    // 极巨条目件数：超上限兜底计数，供尺寸复核环节单独归集。
    fun oversizeCount(items: List<StringblankModel>): Int {
        return tally(items).oversize
    }

    // 极微条目件数：低于下限兜底计数，供补料环节托底重算。
    fun undersizeCount(items: List<StringblankModel>): Int {
        return tally(items).undersize
    }

    // 平均回落射程：全部条目保守射程均值；空批回落零，分母先判零，不带出 NaN。
    fun averageFallbackRange(items: List<StringblankModel>): Double {
        if (items.isEmpty()) return 0.0
        var sum = 0.0
        for (item in items) {
            sum += item.fallbackRange
        }
        return sum / items.size
    }

    // 回落可用件数：保守射程非负有限的条目计数，供估算队列挑可用兜底件。
    fun usableFallbackCount(items: List<StringblankModel>): Int {
        var count = 0
        for (item in items) {
            if (item.fallbackUsable()) {
                count += 1
            }
        }
        return count
    }
}
