package io.legado.app.core.kinsoku.rule

/**
 * 码点分类：禁则判定与排版分流共用的基础类别，输入一律为 Unicode 码点 Int。
 */
enum class CharClass {
    CJK,         // 汉字与 CJK 统一表意文字，行内可自由断行
    LATIN,       // 西文字母（含全角），按词处理时另行分词
    DIGIT,       // 数字（含全角），连续数字不宜从中间断开
    OPEN_PUNCT,  // 开括号类，禁止滞留在上一行行尾
    CLOSE_PUNCT, // 闭括号类，禁止出现在下一行行首
    SPACE,       // 各类空白，断行时按可切割点处理
    OTHER;       // 未识别字符，回退类别，不施加特殊禁则

    companion object {
        /** 按码点范围判定类别；不在已知范围内的字符一律回 OTHER，避免误判禁则。 */
        fun of(cp: Int): CharClass = when {
            isSpace(cp) -> SPACE
            cp in OPEN_PUNCTS -> OPEN_PUNCT
            cp in CLOSE_PUNCTS -> CLOSE_PUNCT
            cp in 0x30..0x39 || cp in 0xFF10..0xFF19 -> DIGIT
            cp in 0x41..0x5A || cp in 0x61..0x7A ||
                cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A -> LATIN
            isCjkIdeograph(cp) -> CJK
            else -> OTHER
        }

        // 常见空白：半角/全角空格、制表换行、各类窄空格与零宽符；空白不参与行首行尾禁则。
        private fun isSpace(cp: Int): Boolean = cp == 0x20 || cp == 0x3000 || cp == 0x09 ||
            cp == 0x0A || cp == 0x0D || cp in 0x2002..0x200B || cp == 0x202F ||
            cp == 0x205F || cp == 0xFEFF

        // CJK 统一表意文字各扩展平面；代理对已在上层转为码点 Int，这里直接按码点区间判断。
        private fun isCjkIdeograph(cp: Int): Boolean = cp in 0x3400..0x4DBF ||
            cp in 0x4E00..0x9FFF || cp in 0xF900..0xFAFF || cp in 0x20000..0x2A6DF ||
            cp in 0x2A700..0x2B73F || cp in 0x2B740..0x2B81F || cp in 0x2B820..0x2CEAF

        // 开括号集合：与 RuleDefaults.noLineEnd 对应，用于分类展示而非禁则执行本身。
        private val OPEN_PUNCTS = setOf(
            0xFF08, // （
            0x300C, // 「
            0x300E, // 『
            0x3010, // 【
            0x300A, // 《
            0x3014, // 〔
            0x3016, // 〖
            0x3018, // 〘
            0x301A, // 〚
            0x301D  // 〝
        )

        // 闭括号集合：与 RuleDefaults.noLineStart 对应，分类仅作参考。
        private val CLOSE_PUNCTS = setOf(
            0xFF09, // ）
            0x300D, // 」
            0x300F, // 』
            0x3011, // 】
            0x300B, // 》
            0x3015, // 〕
            0x3017, // 〗
            0x3019, // 〙
            0x301B, // 〛
            0x301E  // 〞
        )
    }
}
