package io.legado.app.core.sourcetpl.tplparse

/**
 * 模板分词结果：字面片段或占位符节点（纯数据，不携带行为方法，便于测试逐节点比对）。
 *
 * 〔位置口径〕start / end 为原文下标区间 [start, end)；字面片段与占位节点首尾相接，
 * 拼接回原文时不丢字符，校验侧按这些下标报位置。
 */
sealed class TplToken {

    /** 不参与替换的原文片段；未闭合、非法结构也回落为字面，保证原文不丢。 */
    data class Literal(
        val text: String,
        val start: Int,
        val end: Int,
    ) : TplToken()

    /**
     * 占位符节点。
     *
     * @param key 开闭标记之间的键片段（未 trim 前的原文在 [raw]，trim 后键在 [key]）
     * @param kind 单层 / 点路径嵌套形态，见 [TplKind]
     * @param depth 嵌套层号；顶层占位为 1，模板文本内再套一层加一
     * @param valid 键名是否通过 [TplPattern.isValidKey]；非法键不查表，仅原样记录
     * @param start 开标记起始下标
     * @param end 闭标记结束下标（不含）
     */
    data class Placeholder(
        val key: String,
        val raw: String,
        val kind: TplKind,
        val depth: Int,
        val valid: Boolean,
        val start: Int,
        val end: Int,
    ) : TplToken()
}
