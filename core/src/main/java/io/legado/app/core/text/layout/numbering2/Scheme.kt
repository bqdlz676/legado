package io.legado.app.core.text.layout.numbering2

/**
 * 编号体制：章内重起 / 全书连号 / 字形套式。
 *
 * 〔口径〕PER_CHAPTER 每章从 1 重数，章间号段断开；GLOBAL 同种类跨章连续递增；
 * ROMAN_STYLE 按全书连号推进，字形 ≤9999 出汉字数字、超 9999 回落阿拉伯数字。
 */
enum class Scheme {

    /** 章内重起：进入新章从 1 重新计数。 */
    PER_CHAPTER,

    /** 全书连号：同种类跨章连续递增，上段末号 +1 接下段首号。 */
    GLOBAL,

    /** 字形套式：汉字数字为主，超位阶回落阿拉伯；标签记 styled。 */
    ROMAN_STYLE;

    companion object {

        /**
         * 体制解析回执。
         *
         * @property scheme 实际采用的体制；未知名回落 [PER_CHAPTER]。
         * @property invalid 入参非法触发了回落。
         * @property assumed 体制名未识别，按 [PER_CHAPTER] 假设采用。
         */
        data class Resolution(
            val scheme: Scheme,
            val invalid: Boolean,
            val assumed: Boolean,
        )

        /**
         * 体制标签：perChapter / global / styled，供统计与留痕对账。
         *
         * @param scheme 已裁决体制。
         */
        fun tagOf(scheme: Scheme): String = when (scheme) {
            PER_CHAPTER -> "perChapter"
            GLOBAL -> "global"
            ROMAN_STYLE -> "styled"
        }

        /**
         * 按名字解析体制；未知 / 空名判 [Resolution.invalid] 回落 [PER_CHAPTER] 标 [Resolution.assumed]。
         *
         * 为什么回落章内重起：章内重起是最不易跨章撞号的默认进位，
         * 宁可给一套保守可用体制并留痕，也不让编号整体连号错位。
         *
         * @param name 体制名（不区分大小写）；null / 空白按未知处理。
         */
        fun parse(name: String?): Resolution {
            val key = name?.trim()?.lowercase() ?: ""
            val resolved = when (key) {
                "per_chapter", "perchapter", "chapter", "章内", "每章", "分章" -> PER_CHAPTER
                "global", "book", "全书", "通号", "连号" -> GLOBAL
                "roman_style", "romanstyle", "styled", "汉字", "套式" -> ROMAN_STYLE
                else -> null
            }
            return if (resolved == null) {
                Resolution(scheme = PER_CHAPTER, invalid = true, assumed = true)
            } else {
                Resolution(scheme = resolved, invalid = false, assumed = false)
            }
        }
    }
}
