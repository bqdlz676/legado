package io.legado.app.core.sourcetpl.tplparse

/**
 * 占位符形态分类：单层键 / 点路径嵌套键。
 *
 * 〔为什么只分两类〕填充侧下钻取值时，单层键查上下文顶层，嵌套键按点号分段逐层取；
 * 解析层先把形态标出来，避免填充侧重复判断字符串结构。
 */
enum class TplKind {

    /** 单层键：键名内无路径分隔符，直接查上下文顶层。 */
    SIMPLE,

    /** 嵌套键：形如 `book.title`，按点号分段逐层下钻；解析层只标注，不下钻取值。 */
    NESTED;

    companion object {
        /** 按键名是否含路径分隔符归类；空键归 SIMPLE，合法性另由 [TplPattern.isValidKey] 判。 */
        fun classify(key: String): TplKind =
            if (key.contains(TplPattern.PATH_SEP)) NESTED else SIMPLE
    }
}
