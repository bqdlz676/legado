package io.legado.app.core.sourcetpl.tplfill

/**
 * 填充留痕类别：缺键、非法键、循环超限截断。
 *
 * 〔为什么分三类〕缺键是上下文没给值（接线层补数据即可），非法键是模板写法坏了，
 * 循环超限是套娃截断；三类主因互不覆盖，同一节点只记一条主因，便于上层分类提示。
 */
enum class FillTraceKind {

    /** 上下文未提供该键；占位已按空串兜底，模板不炸。 */
    MISSING_KEY,

    /** 键名含非法字符（花括号 / 空格 / 空串等）；不查表，按空串兜底。 */
    INVALID_KEY,

    /** 嵌套 / 循环展开超过上限，剩余占位截断为空串，防止递归套娃死循环。 */
    CYCLE_LIMIT,
}

/**
 * 一条填充留痕；不可变。
 *
 * @param kind 留痕类别，见 [FillTraceKind]
 * @param key 触发留痕的键名；非法键时保留原始键片段
 * @param raw 触发留痕的占位符原文片段
 * @param note 人类可读说明，仅用于摘要展示
 * @param atMs 调用方经 [FillContext] 传入的时间戳；本件不读系统时钟
 */
data class FillTrace(
    val kind: FillTraceKind,
    val key: String,
    val raw: String,
    val note: String,
    val atMs: Long,
)
