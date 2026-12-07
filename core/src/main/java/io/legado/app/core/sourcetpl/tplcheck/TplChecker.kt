package io.legado.app.core.sourcetpl.tplcheck

/**
 * 书源模板校验器：检测未闭合 / 未定义 / 非法键 / 嵌套超限占位，按位置出报告（纯 JVM 纯函数）。
 *
 * 〔职责边界〕本件只做检测与修复建议，不取值、不填充；取值归 tplfill，识别归 tplparse。
 * 与既有 `core.source.rulecheck.field.FieldValidator` 等同概念件按 FQN 隔离，互不引用。
 *
 * 〔报告口径〕每条问题带起始坐标 [CheckPos]、结束下标、键名、描述与可修复建议；
 * 报告列表按原文位置升序，便于逐处修复。校验不抛异常：坏结构一律落成问题条目。
 *
 * 〔纯函数承诺〕不修改入参；不读时钟 / 日志 / 随机。
 */
object TplChecker {

    /** 嵌套层数上限；与 tplparse 口径一致，本地自持避免子包间反向依赖。 */
    const val MAX_DEPTH: Int = 3

    /** 单层占位正则：键内不允许花括号；正则只配合配对扫描做二次核对。 */
    private val PLACEHOLDER: Regex = Regex("\\{\\{([^{}]+)}}")

    /** 合法键字符集；空格、花括号、引号等一律判非法。 */
    private val KEY_RE: Regex = Regex("[A-Za-z0-9_.-]+")

    /**
     * 校验模板。
     *
     * @param raw 模板原文
     * @param definedKeys 上下文已提供的键集合；不在集合内的占位判 UNDEFINED
     */
    fun check(raw: String, definedKeys: Set<String>): CheckReport {
        val issues = mutableListOf<CheckIssue>()

        // 第一遍：配对扫描开 / 闭标记，串尾仍有未匹配开标记即 UNCLOSED。
        var balance = 0
        var lastOpenStart = -1
        var i = 0
        while (i < raw.length) {
            when {
                raw.startsWith("{{", i) -> {
                    balance += 1
                    lastOpenStart = i
                    i += 2
                }
                raw.startsWith("}}", i) -> {
                    balance = (balance - 1).coerceAtLeast(0)
                    i += 2
                }
                else -> i += 1
            }
        }
        if (balance > 0 && lastOpenStart >= 0) {
            issues.add(
                CheckIssue(
                    kind = CheckIssueKind.UNCLOSED,
                    pos = CheckPos.at(raw, lastOpenStart),
                    end = raw.length,
                    key = raw.substring(lastOpenStart),
                    message = "存在未闭合的占位符",
                    suggestion = "在占位末尾补全闭标记 `}}`",
                ),
            )
        }

        // 第二遍：已闭合占位逐项判未定义 / 非法键 / 超限。
        for (match in PLACEHOLDER.findAll(raw)) {
            val key = match.groupValues[1].trim()
            val pos = CheckPos.at(raw, match.range.first)
            val end = match.range.last + 1

            if (!KEY_RE.matches(key)) {
                issues.add(
                    CheckIssue(
                        kind = CheckIssueKind.INVALID_KEY,
                        pos = pos,
                        end = end,
                        key = key,
                        message = "键名含非法字符",
                        suggestion = "键名只允许字母 / 数字 / 下划线 / 点 / 连字符",
                    ),
                )
                continue
            }
            if (!definedKeys.contains(key)) {
                issues.add(
                    CheckIssue(
                        kind = CheckIssueKind.UNDEFINED,
                        pos = pos,
                        end = end,
                        key = key,
                        message = "上下文未定义该键",
                        suggestion = "在上下文补入键 `$key`，或删去该占位符",
                    ),
                )
            }
            if (prefixDepth(raw, match.range.first) > MAX_DEPTH) {
                issues.add(
                    CheckIssue(
                        kind = CheckIssueKind.DEPTH_OVER,
                        pos = pos,
                        end = end,
                        key = key,
                        message = "嵌套层数超过上限",
                        suggestion = "减少模板嵌套层数，上限 ${MAX_DEPTH}",
                    ),
                )
            }
        }

        val sorted = issues.sortedBy { it.pos.index }
        return CheckReport(issues = sorted)
    }

    /** 算某下标之前的括号平衡深度：`{{` 加层、`}}` 降层，用于判嵌套超限。 */
    private fun prefixDepth(raw: String, beforeIndex: Int): Int {
        var depth = 0
        var k = 0
        while (k < beforeIndex) {
            when {
                raw.startsWith("{{", k) -> { depth += 1; k += 2 }
                raw.startsWith("}}", k) -> { depth -= 1; k += 2 }
                else -> k += 1
            }
        }
        return depth
    }
}
