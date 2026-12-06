package io.legado.app.core.settingsdeepen.reset

/**
 * 重置留痕封闭族：每条被处理的键都落一条明确结论，不出现「静默跳过」的黑盒键。
 *
 * 为什么三类分开留痕：重置回默认是用户可见改动，白名单保留是保护生效，未知键跳过是
 * 清单与项表对不上；三类回查路径不同，混记一条会让接线层分不清该不该修清单。
 */
sealed interface ResetTrace {

    /** 键已重置回出厂默认；[category] 为其所属分类，供分计数归集。 */
    data class ResetToDefault(val key: String, val category: String) : ResetTrace

    /** 键命中白名单，现值保留未动。 */
    data class KeptWhitelist(val key: String) : ResetTrace

    /** 键不在项表内：清单提及但未知，跳过且不捏造默认项。 */
    data class UnknownKeySkipped(val key: String) : ResetTrace
}

/**
 * 重置计数画像：按分类累计重置条数与总数（纯 JVM 不可变快照）。
 *
 * 为什么计数与留痕分开：留痕是逐条明细，计数是汇总画像；界面展示只取汇总，回查才翻明细，
 * 两者解耦后计数重构不会动到明细口径。时间戳由调用方入参带入，本件不读系统时钟。
 *
 * @param byCategory 分类 → 重置条数；未归类归入 [UNCLASSIFIED] 键。
 * @param total 本轮重置总条数；等于 [byCategory] 各分量之和。
 * @param recordedAtMs 画像生成时间戳（毫秒）；不允许为负。
 */
data class ResetCounters(
    val byCategory: Map<String, Int>,
    val total: Int,
    val recordedAtMs: Long,
) {
    init {
        require(recordedAtMs >= 0) { "时间戳不得为负: $recordedAtMs" }
        require(total >= 0) { "计数不得为负: $total" }
    }

    companion object {
        /** 未归类项的归集键；分类表缺项时统一落这里，不让计数丢条目。 */
        const val UNCLASSIFIED: String = "uncategorized"

        /** 空基线：未发生任何重置；时间戳由入参带入。 */
        fun empty(nowMs: Long): ResetCounters = ResetCounters(
            byCategory = emptyMap(),
            total = 0,
            recordedAtMs = nowMs,
        )
    }

    /** 归集一条分类计数，返回新画像；原画像不被修改。 */
    fun increment(category: String): ResetCounters {
        val bucket = category.ifBlank { UNCLASSIFIED }
        val next = byCategory + (bucket to ((byCategory[bucket] ?: 0) + 1))
        return copy(byCategory = next, total = total + 1)
    }

    /** 取某分类计数；未命中返 0，不抛异常。 */
    fun countOf(category: String): Int = byCategory[category.ifBlank { UNCLASSIFIED }] ?: 0
}
