package io.legado.app.core.source.rulecheck.varmap

/**
 * 占位符词法口径：双花括号 `{{key}}`，键内不允许再出现花括号。
 * 与 rule 包 `{key}` 单层花括号语法刻意区分，避免两套占位互相误替换。
 */
object VarPattern {

    /** 双花括号占位符；键捕获为 groupValues[1]。 */
    val PLACEHOLDER: Regex = Regex("\\{\\{([^{}]+)}}")

    /**
     * 嵌套展开上限：替换值中再次出现的占位符最多再展开这么多层。
     * 取 3 层足以覆盖「外层 URL → 中间路径 → 末段 ID」常规链路，又能拦住递归套娃。
     */
    const val MAX_DEPTH: Int = 3

    /** 键名字符集：字母/数字/下划线/点/连字符；空格、花括号、引号等一律判为非法键。 */
    private val KEY_RE = Regex("[A-Za-z0-9_.-]+")

    /** 键名是否合法；空串也判负，空键不查表、保原样。 */
    fun isValidKey(key: String): Boolean = KEY_RE.matches(key)
}
