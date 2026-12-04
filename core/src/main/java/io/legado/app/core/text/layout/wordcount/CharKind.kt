package io.legado.app.core.text.layout.wordcount

/**
 * 字符类别：汉字 / 拉丁字母 / 数字 / 标点符号 / 空白 / 其他。
 *
 * 〔归属口径〕归类只走 Unicode 脚本与一般类别，不猜语种；归不进前五类的落 [OTHER]，
 * 由计数层标 assumed 留痕——拿不准的字符不许当汉字，避免把外文、符号、乱码抬进大字口径。
 */
enum class CharKind {

    /** 表意汉字（CJK 统一及扩展区，按 Unicode 脚本 HAN 判定）。 */
    HAN,

    /** 拉丁字母；连续字母在加权口径里并成一个词。 */
    LATIN,

    /** 十进制数字；连续数字在加权口径里并成一个数。 */
    DIGIT,

    /** 标点与符号；正文与加权口径都不计。 */
    PUNCT,

    /** 空白：半角空格、全角空格、制表、换行等 Unicode 空白统一归此。 */
    SPACE,

    /** 归属拿不准的其他字符；计数层按 assumed 留痕，不当汉字。 */
    OTHER,
    ;

    companion object {

        /** 标点 / 符号类一般类别；这些字符不进正文口径。 */
        private val PUNCT_OR_SYMBOL = setOf(
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt(),
            Character.MATH_SYMBOL.toInt(),
            Character.CURRENCY_SYMBOL.toInt(),
            Character.MODIFIER_SYMBOL.toInt(),
            Character.OTHER_SYMBOL.toInt(),
        )

        /**
         * 判定单字符类别。
         *
         * 顺序即优先级：空白先于一切；汉字按脚本 HAN 先于数字，避免汉字数字被归成 DIGIT；
         * 拉丁字母限定 LATIN 脚本且确为字母，其他脚本字母落 OTHER 不混进拉丁词。
         */
        fun of(ch: Char): CharKind {
            val cp = ch.code
            if (ch.isWhitespace()) return SPACE
            if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN) return HAN
            if (ch.isDigit()) return DIGIT
            if (ch.isLetter() &&
                Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN
            ) return LATIN
            if (PUNCT_OR_SYMBOL.contains(Character.getType(cp))) return PUNCT
            return OTHER
        }
    }
}
