package io.legado.app.core.a2.pinyin2

/**
 * 汉字转拼音。
 *
 * 为什么表外字原样返回并标 unmapped 而不是猜读音：多音字与生僻字的读音一旦靠近似规则
 * 猜出来，会混进排序、检索结果且无声响；宁可留原字交上层补表，也不产出一个看着像
 * 拼音的错值。非汉字字符（标点、拉丁、假名等）按透传处理，不记 unmapped。
 */

/**
 * 单字转换回执。
 *
 * @param char 原字
 * @param pinyin 首选读音（无声调数字）；表外汉字等于原字，透传字符等于原字符
 * @param polyphone 该字在本层表内登记为多音字，取的是首选读音
 * @param unmapped CJK 表意字查无本字读音，已原样回落
 * @param hasReading 是否真正落到拼音音节；透传字符与表外字均为 false，不占音节位
 */
data class CharPinyin(
    val char: Char,
    val pinyin: String,
    val polyphone: Boolean,
    val unmapped: Boolean,
    val hasReading: Boolean,
)

/**
 * 整串转换结果。
 *
 * @param entries 逐字回执，顺序与原串一致
 * @param charCount 参与转换的字符总数（含透传与表外）
 * @param syllableCount 真正落到拼音音节的字数（ mapped + polyphone ），供平均音节数摊算
 */
data class ConvertResult(
    val entries: List<CharPinyin>,
    val charCount: Int,
    val syllableCount: Int,
)

/**
 * 汉字拼音转换器：内附精简常用字表，多音字取首选并打 polyphone 标记。
 *
 * 为什么多音字只存首选而不存全读：排序与检索首读已够用；并列读音属数据资产，
 * 应由上层全量表挂接，本层标记 polyphone 提示「此字有他读，别当唯一读音」。
 */
object PinyinConverter {

    /** 常用字首选读音精简表（无声调数字）。 */
    private val PREFERRED: Map<Char, String> = mapOf(
        '一' to "yi", '二' to "er", '十' to "shi", '人' to "ren", '三' to "san",
        '大' to "da", '小' to "xiao", '山' to "shan", '土' to "tu", '口' to "kou",
        '马' to "ma", '木' to "mu", '水' to "shui", '火' to "huo", '日' to "ri",
        '月' to "yue", '中' to "zhong", '天' to "tian", '心' to "xin", '文' to "wen",
        '方' to "fang", '手' to "shou", '王' to "wang", '石' to "shi", '田' to "tian",
        '白' to "bai", '目' to "mu", '四' to "si", '生' to "sheng", '禾' to "he",
        '北' to "bei", '汉' to "han", '林' to "lin", '国' to "guo", '金' to "jin",
        '鱼' to "yu", '高' to "gao", '海' to "hai", '来' to "lai", '地' to "di",
        '西' to "xi",
    )

    /** 多音字登记表：第一项为首选读音，其余为他读（本层不下钻）。 */
    private val POLYPHONE: Map<Char, List<String>> = mapOf(
        '行' to listOf("xing", "hang"),
        '长' to listOf("chang", "zhang"),
        '乐' to listOf("le", "yue"),
        '重' to listOf("zhong", "chong"),
    )

    /**
     * 整串转换；空串返回空结果，不拆空、不产占位音节。
     */
    fun convert(text: String): ConvertResult {
        if (text.isEmpty()) return ConvertResult(emptyList(), 0, 0)
        val entries = text.map { mapChar(it) }
        val syllables = entries.count { it.hasReading }
        return ConvertResult(
            entries = entries,
            charCount = entries.size,
            syllableCount = syllables,
        )
    }

    /** 单字分流：常用字、多音字、表外汉字、非汉字四路。 */
    private fun mapChar(char: Char): CharPinyin {
        if (!isCjk(char)) {
            // 非汉字按透传：保留原字符，不计 unmapped，也不占音节位。
            return CharPinyin(char, char.toString(), polyphone = false, unmapped = false, hasReading = false)
        }
        POLYPHONE[char]?.let { readings ->
            return CharPinyin(char, readings.first(), polyphone = true, unmapped = false, hasReading = true)
        }
        PREFERRED[char]?.let { reading ->
            return CharPinyin(char, reading, polyphone = false, unmapped = false, hasReading = true)
        }
        // 表外汉字：原样回落，标记 unmapped，读音位留空给上层补表。
        return CharPinyin(char, char.toString(), polyphone = false, unmapped = true, hasReading = false)
    }

    /** CJK 统一表意文字基本平面判定；扩展区字同样走表外回落。 */
    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return code in 0x4E00..0x9FFF
    }
}
