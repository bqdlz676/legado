package io.legado.app.core.sourcetpl.tplparse

/**
 * 书源模板占位符词法口径（纯 JVM 纯数据）。
 *
 * 〔为什么单独成件〕语法字符集、嵌套上限等口径被解析 / 填充 / 校验三包共用，
 * 抽成一处避免三包各写一份正则导致口径漂移；本件不持有可变状态。
 *
 * 〔与既有件隔离〕本包使用双花括号 `{{key}}` 语法；`core.source.rule.UrlTemplate`
 * 用单层花括号 `{key}`，两套占位互不替换、互不引用。
 */
object TplPattern {

    /** 占位符开标记；解析时按字符配对，不依赖单一正则处理嵌套。 */
    const val OPEN: String = "{{"

    /** 占位符闭标记。 */
    const val CLOSE: String = "}}"

    /**
     * 嵌套层数上限：模板文本里允许出现的占位嵌套深度。
     * 取 3 层足以覆盖「外层封面 → 中间章节 → 末段 ID」常规链路，又能拦住递归套娃。
     */
    const val MAX_DEPTH: Int = 3

    /** 键名字符集：字母 / 数字 / 下划线 / 点 / 连字符；空格、花括号、引号一律判非法。 */
    private val KEY_RE: Regex = Regex("[A-Za-z0-9_.-]+")

    /**
     * 键名是否合法。
     * 〔适用条件〕空串也判负：空键不查表、不填充，交由校验侧报 INVALID_KEY。
     */
    fun isValidKey(key: String): Boolean = KEY_RE.matches(key)

    /** 路径分隔符：`book.title` 这类嵌套键按点号分段，解析层只标注形态不下钻取值。 */
    const val PATH_SEP: Char = '.'
}
