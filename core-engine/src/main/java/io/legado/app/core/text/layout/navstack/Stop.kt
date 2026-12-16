package io.legado.app.core.text.layout.navstack

/**
 * 跳转来源种类：滚动 / 目录 / 检索命中 / 批注 / 交叉引用 / 外链。
 * 为何分种：后退提示与后续溯源按来源分组呈现，未知来源不得凭空归类。
 */
enum class NavKind { SCROLL, TOC, SEARCH, NOTE, XREF, LINK }

/**
 * 阅读跳转点：章序号 + 页序号 + 章内字偏移 + 来源种类。
 *
 * 〔口径〕
 * - [invalid]：chapterIndex <0（负章序是占位，无法归属真章）；上层遇 invalid 跳过。
 * - [assumed]：来源种类未知，回落 [NavKind.LINK]；位置仍可用，但归类不可信。
 * - [clamped]：charOffset <0，钳为 0；偏移不可信但章页仍可用。
 *
 * @property chapterIndex 章序号；<0 判 [invalid]。
 * @property pageIndex 页序号；<0 保留（只知章不知页），本层不钳不标。
 * @property charOffset 章内字偏移；<0 钳 0 并标 [clamped]。
 * @property kind 归一后的来源种类。
 */
data class Stop(
    val chapterIndex: Int,
    val pageIndex: Int,
    val charOffset: Int,
    val kind: NavKind,
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
) {

    companion object {
        /**
         * 组装跳转点并做归一：负偏移钳 0，未知来源回落 LINK。
         *
         * @param kindName 来源种类原始串；空串或不匹配枚举名均判未知回落。
         */
        fun of(
            chapterIndex: Int,
            pageIndex: Int,
            charOffset: Int,
            kindName: String?,
        ): Stop {
            val known = kindName?.let { name -> NavKind.entries.firstOrNull { it.name == name } }
            val assumed = known == null
            val kind = known ?: NavKind.LINK
            val chapterInvalid = chapterIndex < 0
            val clamped = charOffset < 0
            return Stop(
                chapterIndex = chapterIndex,
                pageIndex = pageIndex,
                charOffset = if (clamped) 0 else charOffset,
                kind = kind,
                invalid = chapterInvalid,
                assumed = assumed,
                clamped = clamped,
            )
        }

        /** 枚举重载：来源明确，不产生 assumed。 */
        fun of(
            chapterIndex: Int,
            pageIndex: Int,
            charOffset: Int,
            kind: NavKind,
        ): Stop = Stop(
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            charOffset = if (charOffset < 0) 0 else charOffset,
            kind = kind,
            invalid = chapterIndex < 0,
            assumed = false,
            clamped = charOffset < 0,
        )
    }
}
