package io.legado.app.core.a2.tpl2

/**
 * 占位名校验辅助件（纯函数，不持状态）。
 *
 * 命名口径：首字符字母或下划线，其余字母 / 数字 / `_` / `-`；长度上限
 * [MAX_NAME_LEN]，超出由内核截断并记 CLAMPED。本件只做字符与长度判定，
 * 占位扫描归 [TplKernel2]。
 */
object Name2 {

    /** 占位名长度上限；超出截断到该长度。 */
    const val MAX_NAME_LEN: Int = 32

    /** 占位名是否合法：非空、首字符字母或下划线、字符集合合规。 */
    fun isValidName(name: String): Boolean {
        if (name.isEmpty()) return false
        val first = name[0]
        if (!(first.isLetter() || first == '_')) return false
        return name.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    /** 超长占位名截断到 [MAX_NAME_LEN]；未超长原样返回。 */
    fun clampName(name: String): String =
        if (name.length > MAX_NAME_LEN) name.substring(0, MAX_NAME_LEN) else name
}
