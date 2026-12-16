package io.legado.app.core.text.layout.punctpress

/**
 * 标点挤压分类（纯 JVM、确定性规则；零平台依赖、零时钟、零网络）。
 *
 * 〔分工边界〕本层只判「这个字符该占多少宽、行末能不能出界」，不做避头尾禁则
 * （行首禁开括号、行尾禁闭括号由 linebreak 层负责，本层不重复）。
 *
 * 〔七类口径〕
 * - [FULL_WIDTH] 全角：占满一格，不挤压（破折号、省略号、全角空格）。
 * - [HALF_PRESS] 半挤：逗号 / 句号 / 顿号，占半格。
 * - [FULL_PRESS] 全挤：分号 / 冒号 / 叹号 / 问号，挤压更狠，同级连击叠成一格。
 * - [OPEN_BRACKET] 开括号：左半，贴字侧，行首不悬挂。
 * - [CLOSE_BRACKET] 闭括号：右半，行末可悬挂出界。
 * - [HANG] 悬挂类：不成对的收尾标点，行末可出界，口径同闭括号。
 * - [PLAIN] 普通：汉字 / 字母 / 数字 / 一切未收录字符，占满一格。
 *
 * 〔未知口径〕未收录字符一律落 [PLAIN]，不抛异常、不静默降级；分类表缺字是上游
 * 字表问题，本层按普通字符占位，保证排版流不崩。
 */
enum class PunctClass {

    FULL_WIDTH,
    HALF_PRESS,
    FULL_PRESS,
    OPEN_BRACKET,
    CLOSE_BRACKET,
    HANG,
    PLAIN;

    companion object {

        /** 开括号：左半，成对出现于行首侧。 */
        private val OPEN = setOf('（', '【', '《', '〈', '『', '〔', '［', '｛', '“', '‘')

        /** 闭括号：右半，成对出现于行末侧，具备悬挂资格。 */
        private val CLOSE = setOf('）', '】', '》', '〉', '』', '〕', '］', '｝', '”', '’')

        /** 悬挂收尾符：不成对的右向收尾标记，行末可出界。 */
        private val HANG_SET = setOf('〟', '〛', '﹂', '﹞')

        /** 半挤句读：逗号 / 句号 / 顿号。 */
        private val HALF = setOf('，', '。', '、')

        /** 全挤句读：分号 / 冒号 / 叹号 / 问号；同级连击参与叠格。 */
        private val FULL = setOf('；', '：', '！', '？')

        /** 全角占位：破折号、省略号、全角空格，不参与挤压。 */
        private val WIDE = setOf('—', '…', '　')

        /**
         * 单字归类；匹配顺序：成对括号 → 悬挂符 → 半挤 → 全挤 → 全角 → 普通。
         * 顺序有意为之：一个字符只归一类，先判成对括号避免被句读表截走。
         */
        fun classify(ch: Char): PunctClass = when {
            ch in OPEN -> OPEN_BRACKET
            ch in CLOSE -> CLOSE_BRACKET
            ch in HANG_SET -> HANG
            ch in HALF -> HALF_PRESS
            ch in FULL -> FULL_PRESS
            ch in WIDE -> FULL_WIDTH
            else -> PLAIN
        }
    }
}
