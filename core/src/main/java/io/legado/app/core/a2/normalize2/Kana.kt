package io.legado.app.core.a2.normalize2

/**
 * 日文假名与罗马字互转（五十音精简表）。
 *
 * 为什么表外字符单列 unmapped 而不是丢弃：假名串里混进表外符号（异体假名、拗音小
 * 假名等）时，转换结果仍要能回查是哪一位没对上；丢掉会让长度与位置双双错位。
 */

/** 输出假名文种。 */
enum class KanaScript { HIRAGANA, KATAKANA }

/**
 * 互转回执。
 *
 * @param text 转换结果；表外字符不并入结果
 * @param unmapped 本表查无对应读音的字符（按原顺序）
 */
data class KanaOutcome(
    val text: String,
    val unmapped: List<Char>,
)

/** 单个音节三向对照：罗马字 / 平假名 / 片假名。 */
private data class Syllable(val romaji: String, val hira: String, val kata: String)

/**
 * 假名罗马字转换器：五十音基本行 + 浊音 + 半浊音。
 *
 * 促音口径：っ/ッ 不单独成音节，下一个辅音双写；长音口径：ー 重复前一个元音，
 * 罗马字侧叠写元音在片假名后补 ー、平假名叠写元音假名。
 */
object KanaConverter {

    /** 五十音精简对照表。 */
    private val SYLLABLES: List<Syllable> = listOf(
        Syllable("a", "あ", "ア"), Syllable("i", "い", "イ"), Syllable("u", "う", "ウ"),
        Syllable("e", "え", "エ"), Syllable("o", "お", "オ"),
        Syllable("ka", "か", "カ"), Syllable("ki", "き", "キ"), Syllable("ku", "く", "ク"),
        Syllable("ke", "け", "ケ"), Syllable("ko", "こ", "コ"),
        Syllable("sa", "さ", "サ"), Syllable("shi", "し", "シ"), Syllable("su", "す", "ス"),
        Syllable("se", "せ", "セ"), Syllable("so", "そ", "ソ"),
        Syllable("ta", "た", "タ"), Syllable("chi", "ち", "チ"), Syllable("tsu", "つ", "ツ"),
        Syllable("te", "て", "テ"), Syllable("to", "と", "ト"),
        Syllable("na", "な", "ナ"), Syllable("ni", "に", "ニ"), Syllable("nu", "ぬ", "ヌ"),
        Syllable("ne", "ね", "ネ"), Syllable("no", "の", "ノ"),
        Syllable("ha", "は", "ハ"), Syllable("hi", "ひ", "ヒ"), Syllable("fu", "ふ", "フ"),
        Syllable("he", "へ", "ヘ"), Syllable("ho", "ほ", "ホ"),
        Syllable("ma", "ま", "マ"), Syllable("mi", "み", "ミ"), Syllable("mu", "む", "ム"),
        Syllable("me", "め", "メ"), Syllable("mo", "も", "モ"),
        Syllable("ya", "や", "ヤ"), Syllable("yu", "ゆ", "ユ"), Syllable("yo", "よ", "ヨ"),
        Syllable("ra", "ら", "ラ"), Syllable("ri", "り", "リ"), Syllable("ru", "る", "ル"),
        Syllable("re", "れ", "レ"), Syllable("ro", "ろ", "ロ"),
        Syllable("wa", "わ", "ワ"), Syllable("wo", "を", "ヲ"), Syllable("n", "ん", "ン"),
        Syllable("ga", "が", "ガ"), Syllable("gi", "ぎ", "ギ"), Syllable("gu", "ぐ", "グ"),
        Syllable("ge", "げ", "ゲ"), Syllable("go", "ご", "ゴ"),
        Syllable("za", "ざ", "ザ"), Syllable("zi", "じ", "ジ"), Syllable("ze", "ぜ", "ゼ"),
        Syllable("zo", "ぞ", "ゾ"),
        Syllable("da", "だ", "ダ"), Syllable("di", "ぢ", "ヂ"), Syllable("de", "で", "デ"),
        Syllable("do", "ど", "ド"),
        Syllable("ba", "ば", "バ"), Syllable("bi", "び", "ビ"), Syllable("bu", "ぶ", "ブ"),
        Syllable("be", "べ", "ベ"), Syllable("bo", "ぼ", "ボ"),
        Syllable("pa", "ぱ", "パ"), Syllable("pi", "ぴ", "ピ"), Syllable("pu", "ぷ", "プ"),
        Syllable("pe", "ぺ", "ペ"), Syllable("po", "ぽ", "ポ"),
    )

    private val ROMA_HIRA: Map<String, String> = SYLLABLES.associate { it.romaji to it.hira }
    private val ROMA_KATA: Map<String, String> = SYLLABLES.associate { it.romaji to it.kata }
    private val HIRA_ROMA: Map<Char, String> = SYLLABLES.associate { it.hira.first() to it.romaji }
    private val KATA_ROMA: Map<Char, String> = SYLLABLES.associate { it.kata.first() to it.romaji }

    /** 罗马字辅音集合；用于促音（叠辅音）判定。 */
    private val CONSONANTS: Set<Char> = setOf(
        'k', 'g', 's', 'z', 'j', 't', 'd', 'c', 'n', 'h', 'b', 'p', 'm', 'r', 'w', 'y',
    )

    /** 罗马字元音集合；用于长音（叠元音）判定。 */
    private val VOWELS: Set<Char> = setOf('a', 'i', 'u', 'e', 'o')

    /**
     * 假名 → 罗马字。
     */
    fun toRomaji(kana: String): KanaOutcome {
        val out = StringBuilder()
        val unmapped = mutableListOf<Char>()
        var geminate = false
        var prevVowel = ""
        for (ch in kana) {
            if (ch == 'っ' || ch == 'ッ') {
                geminate = true
                continue
            }
            if (ch == 'ー') {
                // 长音符号：重复前一个元音；开头缺元音可依时记表外。
                if (prevVowel.isEmpty()) unmapped.add(ch) else out.append(prevVowel)
                continue
            }
            val romaji = HIRA_ROMA[ch] ?: KATA_ROMA[ch]
            if (romaji == null) {
                unmapped.add(ch)
                continue
            }
            if (geminate) {
                out.append(romaji.first())
                geminate = false
            }
            out.append(romaji)
            prevVowel = romaji.last().toString()
        }
        return KanaOutcome(out.toString(), unmapped)
    }

    /**
     * 罗马字 → 假名；文种由 [script] 指定。
     */
    fun toKana(romaji: String, script: KanaScript): KanaOutcome {
        val table = if (script == KanaScript.HIRAGANA) ROMA_HIRA else ROMA_KATA
        val out = StringBuilder()
        val unmapped = mutableListOf<Char>()
        var i = 0
        // 促音标记位：发出促音符号后下一轮仍从该辅音起拼读音拍，不能把辅音消费掉。
        var geminateEmitted = false
        while (i < romaji.length) {
            val ch = romaji[i]
            // 促音：相邻两个相同辅音，先出促音符号；下标不推进，下一轮拼后面的辅音行。
            if (!geminateEmitted && ch in CONSONANTS &&
                i + 1 < romaji.length && romaji[i + 1] == ch
            ) {
                out.append(if (script == KanaScript.HIRAGANA) "っ" else "ッ")
                geminateEmitted = true
                continue
            }
            geminateEmitted = false
            // 长音：叠写元音；片假名后补 ー，平假名叠写元音假名。
            if (i + 1 < romaji.length && ch in VOWELS && romaji[i + 1] == ch) {
                val kana = table[ch.toString()]
                if (kana == null) {
                    unmapped.add(ch)
                } else {
                    out.append(kana)
                    if (script == KanaScript.KATAKANA) out.append("ー") else out.append(kana)
                }
                i += 2
                continue
            }
            val key = longestKey(romaji, i, table)
            if (key == null) {
                unmapped.add(ch)
                i++
                continue
            }
            out.append(table.getValue(key))
            i += key.length
        }
        return KanaOutcome(out.toString(), unmapped)
    }

    /** 从位置 i 起匹配最长的罗马字音拍键；无匹配返 null。 */
    private fun longestKey(s: String, i: Int, table: Map<String, String>): String? {
        var best: String? = null
        for (key in table.keys) {
            if (s.startsWith(key, i) && (best == null || key.length > best.length)) {
                best = key
            }
        }
        return best
    }
}
