package io.legado.app.core.text.layout.numbering2

/**
 * 编号种类：图 / 表 / 注 / 分项。
 *
 * 〔硬不变量〕四类必须各自独立计数：图三与表三共存不撞号。计数器按种类分开，
 * 任何跨种类共享计数都会让正文「图三」「表三」各自引用错位——这是本层不可放开的口径。
 */
enum class Kind {

    /** 插图：前缀「图」。 */
    FIGURE,

    /** 表格：前缀「表」。 */
    TABLE,

    /** 注文：前缀「注」。 */
    NOTE,

    /** 分项：前缀「（」，成串时包在全角括号内。 */
    ITEM;

    companion object {

        /**
         * 种类解析回执。
         *
         * @property kind 实际采用的种类；未知名回落 [NOTE]。
         * @property invalid 入参非法触发了回落。
         * @property assumed 种类名未识别，按 [NOTE] 假设采用。
         */
        data class Resolution(
            val kind: Kind,
            val invalid: Boolean,
            val assumed: Boolean,
        )

        /**
         * 取种类前缀：图 / 表 / 注 / （。
         *
         * @param kind 已裁决种类。
         */
        fun prefixOf(kind: Kind): String = when (kind) {
            FIGURE -> "图"
            TABLE -> "表"
            NOTE -> "注"
            ITEM -> "（"
        }

        /**
         * 按名字解析种类；未知 / 空名判 [Resolution.invalid] 回落 [NOTE] 标 [Resolution.assumed]。
         *
         * 为什么回落注文：图 / 表 / 分项标识缺失时，按注号占位最不抢版式位置；
         * 留痕交上层复核，不让一条编号整体空白。
         *
         * @param name 种类名（不区分大小写）；null / 空白按未知处理。
         */
        fun parse(name: String?): Resolution {
            val key = name?.trim()?.lowercase() ?: ""
            val resolved = when (key) {
                "figure", "fig", "image", "图", "插图", "图版" -> FIGURE
                "table", "tab", "表", "表格" -> TABLE
                "note", "注", "注文", "脚注", "注记" -> NOTE
                "item", "分项", "项", "（" -> ITEM
                else -> null
            }
            return if (resolved == null) {
                Resolution(kind = NOTE, invalid = true, assumed = true)
            } else {
                Resolution(kind = resolved, invalid = false, assumed = false)
            }
        }
    }
}
