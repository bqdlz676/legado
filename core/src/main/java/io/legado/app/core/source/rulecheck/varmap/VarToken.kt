package io.legado.app.core.source.rulecheck.varmap

/**
 * 模板分词结果：字面片段或占位符。
 * 〔纯数据〕不携带行为方法，便于测试逐节点比对。
 */
sealed class VarToken {

    /** 不参与替换的原文片段。 */
    data class Literal(val text: String) : VarToken()

    /**
     * 占位符节点。
     * @param key 花括号内键名
     * @param depth 嵌套层号，外层占位为 1，每向内一层加一
     */
    data class Placeholder(val key: String, val depth: Int) : VarToken()
}
