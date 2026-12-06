package io.legado.app.core.cardpost.colophon

/**
 * 落款拼接 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：拼接成功 / 数据不足互斥，禁 `null` 兜底；日期反解失败时整段不落款，
 * 不出半成品串。
 */

/**
 * 落款封闭结果：已拼接 / 数据不足 两态互斥，禁 `null`。
 */
sealed class ColophonResult {

    /**
     * 已拼接：段列表按角色顺序排定，[text] 为分隔符拼好的整串。
     * @param text 落款整串（缺项已跳过，无悬空分隔符）。
     * @param segments 成品段列表；至少含日期段。
     */
    data class Composed(
        val text: String,
        val segments: List<ColophonSegment>,
    ) : ColophonResult()

    /**
     * 数据不足：日期偏移越界等；上层须先补合法时间口径再拼，不猜默认日期兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : ColophonResult()
}
