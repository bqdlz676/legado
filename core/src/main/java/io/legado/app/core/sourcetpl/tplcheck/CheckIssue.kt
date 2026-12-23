package io.legado.app.core.sourcetpl.tplcheck

/**
 * 模板校验问题类别：未闭合、未定义、非法键、嵌套超限。
 *
 * 〔为什么分四类〕未闭合是结构坏了，未定义是上下文缺值，非法键是写法坏了，
 * 超限是套娃过深；修复路径不同，上层按类别分组提示。
 */
enum class CheckIssueKind {

    /** 开标记 `{{` 扫到串尾无匹配闭标记 `}}`。 */
    UNCLOSED,

    /** 占位键不在给定的已定义键集合内。 */
    UNDEFINED,

    /** 键名含非法字符（花括号 / 空格 / 空串等）。 */
    INVALID_KEY,

    /** 嵌套层数超过 [TplChecker.MAX_DEPTH]。 */
    DEPTH_OVER,
}

/**
 * 一条校验问题；不可变。
 *
 * @param kind 问题类别，见 [CheckIssueKind]
 * @param pos 问题起始位置（下标 / 行 / 列）
 * @param end 问题结束下标（不含）；未闭合件等于串尾
 * @param key 触发问题的键名；未闭合件保留原始片段
 * @param message 问题描述，人类可读
 * @param suggestion 可修复建议；上层可直接展示给模板编写者
 */
data class CheckIssue(
    val kind: CheckIssueKind,
    val pos: CheckPos,
    val end: Int,
    val key: String,
    val message: String,
    val suggestion: String,
)
