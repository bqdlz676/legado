package io.legado.app.core.text.layout.kerning

/**
 * 字对间距分类（纯 JVM、确定性规则；零平台依赖、零时钟、零网络）。
 *
 * 〔分工边界〕本层只判「这个字属于哪一类、该跟邻字留什么缝」，不分词、不画、
 * 不做避头尾；真实字形宽由排版测量层回填，本层拿字号当 em 估算缝宽。
 *
 * 〔九类口径〕
 * - [CJK] 汉字及兼容表意文字；中西混排的主体格。
 * - [LATIN] 拉丁字母；与汉字、数字相邻时按字对表收紧。
 * - [DIGIT] 阿拉伯数字；单列便于数字间不松、数字与西文同类连排。
 * - [OPEN_BRACKET] 开括号 / 左引号：贴前字侧。
 * - [CLOSE_BRACKET] 闭括号 / 右引号：贴后字侧。
 * - [MIDDLE_DOT] 间隔号：居中悬浮，前后各留半级缝。
 * - [CONNECTOR] 连接号 / 破折号 / 连字符：两端与邻字同体连排。
 * - [SPACE] 空白：含半角 / 全角空格与换行制表；缝由换行层另管，本类只打标。
 * - [OTHER] 一切未收录字符；未知落此不抛异常，分类表缺字交上游字表排查。
 *
 * 〔未知口径〕未收录一律 [OTHER]，不静默降级成 CJK 也不抛；保证任何输入流都能出类型列。
 */
enum class GlyphClass {

    CJK,
    LATIN,
    DIGIT,
    OPEN_BRACKET,
    CLOSE_BRACKET,
    MIDDLE_DOT,
    CONNECTOR,
    SPACE,
    OTHER;

    companion object {

        /** 开括号 / 左引号：成对出现于行首侧。 */
        private val OPEN = setOf('（', '【', '《', '〈', '『', '〔', '［', '｛', '“', '‘', '«', '‹')

        /** 闭括号 / 右引号：成对出现于行末侧。 */
        private val CLOSE = setOf('）', '】', '》', '〉', '』', '〕', '］', '｝', '”', '’', '»', '›')

        /** 间隔号：中点类悬浮符，不贴基线。 */
        private val MIDDLE = setOf('·', '・', '‧')

        /** 连接号：破折 / 半破折 / 减号 / 连字符 / 波浪号。 */
        private val CONNECT = setOf('—', '–', '−', '-', '~', '〜', '～', '―')

        /** 空白：半角空白、制表、换行、回车、全角空格。 */
        private val SPACES = setOf(' ', '\t', '\n', '\r', '　')

        /**
         * 单字归类；匹配顺序：空白 → 成对括号 → 中点 → 连接号 → 数字 → 拉丁 → 汉字 → 其他。
         * 顺序有意为之：一个字符只归一类，先判标点类避免被拉丁 / 数字表截走。
         */
        fun classify(ch: Char): GlyphClass = when {
            ch in SPACES -> SPACE
            ch in OPEN -> OPEN_BRACKET
            ch in CLOSE -> CLOSE_BRACKET
            ch in MIDDLE -> MIDDLE_DOT
            ch in CONNECT -> CONNECTOR
            ch.isDigit() -> DIGIT
            ch in 'a'..'z' || ch in 'A'..'Z' -> LATIN
            isCjk(ch.code) -> CJK
            else -> OTHER
        }

        /** 逐字类型列；长度恒等于入参字数，空串返空表不崩。 */
        fun classifyAll(text: String): List<GlyphClass> =
            text.map { classify(it) }

        /** 表意文字范围：基本区 / 扩展 A / 兼容表意；单 Char 只判 BMP 内码位。 */
        private fun isCjk(code: Int): Boolean =
            code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF || code in 0xF900..0xFAFF
    }
}
