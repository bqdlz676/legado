package io.legado.app.core.source.rulecheck.varmap

/**
 * 占位解析留痕类别：缺失、超限、非法键、发生转义。
 * 四类留痕互不覆盖：同一节点只记一条主因，转义另记在代入值上。
 */
enum class VarTraceKind {
    /** 键存在于原文但变量表未提供，占位符保原样。 */
    MISSING,

    /** 嵌套展开超过 [VarPattern.MAX_DEPTH]，内层占位符保原样。 */
    NESTING_LIMIT,

    /** 键名含非法字符，不查表，占位符保原样。 */
    INVALID_KEY,

    /** 代入值含注入风险字符，已做 Unicode 转义。 */
    ESCAPED,
}

/**
 * 一条解析留痕；不可变。
 *
 * @param kind 留痕类别
 * @param key 触发留痕的键名；非法键时保留原始键片段
 * @param raw 触发留痕的占位符原文片段（转义类为代入值原文）
 * @param note 人类可读说明，仅用于摘要展示
 * @param atMs 调用方以 nowMs 入参传入的时间戳；本件不读系统时钟
 */
data class VarTrace(
    val kind: VarTraceKind,
    val key: String,
    val raw: String,
    val note: String,
    val atMs: Long,
)

/**
 * 解析结果。
 * @param text 终值字符串
 * @param traces 按首次出现顺序记录的全部留痕；无留痕为空表
 */
data class VarResult(
    val text: String,
    val traces: List<VarTrace>,
)
