package io.legado.app.core.person.disambiguate

/**
 * 单条打分依据：判据键 + 分值（负为减分）+ 一句理由。
 *
 * 为什么不许只给总分：同名误判会顺着关系图污染连线与出场统计，排查时必须能回读
 * 「这一分从哪来、为什么」；理由随分项落盘，上层可原文展示给用户复核。
 */
data class ScoreItem(
    val key: String,
    val delta: Int,
    val reason: String,
)

/**
 * 逐项分明细与总分。[total] 恒等于各项 [ScoreItem.delta] 的代数和（单测锁死该不变量）。
 */
data class ScoreBreakdown(
    val items: List<ScoreItem>,
) {
    /** 总分：逐项代数和。 */
    val total: Int get() = items.sumOf { it.delta }

    /**
     * 序列化成一行文本供排查：`key=+delta(reason); key=-delta(reason)`；空明细记 `(无分项)`。
     */
    fun toLine(): String {
        if (items.isEmpty()) return "(无分项)"
        return items.joinToString("; ") { item ->
            val sign = if (item.delta >= 0) "+" else ""
            "${item.key}=${sign}${item.delta}(${item.reason})"
        }
    }
}
