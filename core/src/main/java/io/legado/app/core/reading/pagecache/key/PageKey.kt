package io.legado.app.core.reading.pagecache.key

/**
 * 页身份键：章序 [chapter] + 章内页序 [page]，均 0 起始；纯 JVM 不可变纯数据。
 *
 * 〔口径〕
 * - 与既有 `core/reading/position`、`page/progress` 同系：页序在章内重置，不用全局页号；
 *   跨章先后比较先看章序、再看章内页序（见 [KeyOrder]）。
 * - 任一序号 < 0 即非法：[of] 回落 [Invalid] 哨兵，不抛异常；非法键不进缓存、不进预取，
 *   由调用方落「无此页」分支。
 * - [encode] 为稳定串化（`ch:pg` 两段式），[parse] 反解；脏串 / 缺段 / 非数字 / 负值
 *   一律返 null，不猜脏值、不把脏段当 0 静默读入。
 */
data class PageKey(val chapter: Int, val page: Int, val valid: Boolean) {

    /** 是否合法身份键；非法键只作哨兵，不参与比较排序之外的任何业务。 */
    val isValid: Boolean get() = valid

    /** 稳定串化；非法键不串化（返空串），反解侧由 [parse] 兜底返 null。 */
    fun encode(): String = if (valid) "$chapter$SEPARATOR$page" else ""

    companion object {
        const val SEPARATOR = ':'

        /** 非法哨兵：两序号置 -1，[valid] = false；全层共用同一实例。 */
        val Invalid: PageKey = PageKey(-1, -1, false)

        /** 组装；章序或页序为负即回落 [Invalid]，不抛异常。 */
        fun of(chapter: Int, page: Int): PageKey =
            if (chapter < 0 || page < 0) Invalid else PageKey(chapter, page, true)

        /**
         * 反解 `ch:pg`：必须恰两段、两段均为非负整数；缺段、空段、非数字、负值返 null。
         */
        fun parse(raw: String?): PageKey? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.trim().split(SEPARATOR)
            if (parts.size != 2) return null
            val chapter = parts[0].trim().toIntOrNull() ?: return null
            val page = parts[1].trim().toIntOrNull() ?: return null
            if (chapter < 0 || page < 0) return null
            return PageKey(chapter, page, true)
        }
    }
}
