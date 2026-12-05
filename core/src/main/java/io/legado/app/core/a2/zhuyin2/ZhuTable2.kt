package io.legado.app.core.a2.zhuyin2

/**
 * 注音 ↔ 拼音双向映射表（不可变常量）。
 *
 * 为什么表随内核内置而不引外部注音库：core 层要求零平台依赖、可被纯 JVM 复用；
 * 表内收录普通话常用音节，表外组合落 INVALID 占位，不猜读音兜底。调号位置口径：
 * 一声不标，二声 ˊ，三声 ˇ，四声 ˋ，轻声 ·，调号缀在注音符号之后。
 */
object ZhuTable2 {

    /** 拼音字母体 → 注音符号体（不含调号）。 */
    private val PINYIN_TO_ZHUYIN: Map<String, String> = mapOf(
        // b p m f
        "ba" to "ㄅㄚ", "pa" to "ㄆㄚ", "ma" to "ㄇㄚ", "fa" to "ㄈㄚ",
        "bo" to "ㄅㄛ", "po" to "ㄆㄛ", "mo" to "ㄇㄛ", "fo" to "ㄈㄛ",
        "bi" to "ㄅㄧ", "pi" to "ㄆㄧ", "mi" to "ㄇㄧ",
        "bai" to "ㄅㄞ", "pai" to "ㄆㄞ", "mai" to "ㄇㄞ",
        "bei" to "ㄅㄟ", "pei" to "ㄆㄟ", "mei" to "ㄇㄟ",
        "bao" to "ㄅㄠ", "pao" to "ㄆㄠ", "mao" to "ㄇㄠ",
        "ban" to "ㄅㄢ", "pan" to "ㄆㄢ", "man" to "ㄇㄢ", "fan" to "ㄈㄢ",
        "ben" to "ㄅㄣ", "pen" to "ㄆㄣ", "men" to "ㄇㄣ", "fen" to "ㄈㄣ",
        "bang" to "ㄅㄤ", "pang" to "ㄆㄤ", "mang" to "ㄇㄤ", "fang" to "ㄈㄤ",
        "beng" to "ㄅㄥ", "peng" to "ㄆㄥ", "meng" to "ㄇㄥ", "feng" to "ㄈㄥ",
        "bing" to "ㄅㄧㄥ", "ping" to "ㄆㄧㄥ", "ming" to "ㄇㄧㄥ",
        "bu" to "ㄅㄨ", "pu" to "ㄆㄨ", "mu" to "ㄇㄨ", "fu" to "ㄈㄨ",
        // d t n l
        "da" to "ㄉㄚ", "ta" to "ㄊㄚ", "na" to "ㄋㄚ", "la" to "ㄌㄚ",
        "de" to "ㄉㄜ", "te" to "ㄊㄜ", "ne" to "ㄋㄜ", "le" to "ㄌㄜ",
        "di" to "ㄉㄧ", "ti" to "ㄊㄧ", "ni" to "ㄋㄧ", "li" to "ㄌㄧ",
        "dai" to "ㄉㄞ", "tai" to "ㄊㄞ", "nai" to "ㄋㄞ", "lai" to "ㄌㄞ",
        "dei" to "ㄉㄟ", "nei" to "ㄋㄟ", "lei" to "ㄌㄟ",
        "dao" to "ㄉㄠ", "tao" to "ㄊㄠ", "nao" to "ㄋㄠ", "lao" to "ㄌㄠ",
        "dou" to "ㄉㄡ", "tou" to "ㄊㄡ",
        "dan" to "ㄉㄢ", "tan" to "ㄊㄢ", "nan" to "ㄋㄢ", "lan" to "ㄌㄢ",
        "neng" to "ㄋㄥ", "leng" to "ㄌㄥ",
        "dang" to "ㄉㄤ", "tang" to "ㄊㄤ", "nang" to "ㄋㄤ", "lang" to "ㄌㄤ",
        "deng" to "ㄉㄥ", "teng" to "ㄊㄥ",
        "ding" to "ㄉㄧㄥ", "ting" to "ㄊㄧㄥ", "ning" to "ㄋㄧㄥ", "ling" to "ㄌㄧㄥ",
        "du" to "ㄉㄨ", "tu" to "ㄊㄨ", "nu" to "ㄋㄨ", "lu" to "ㄌㄨ",
        "duo" to "ㄉㄨㄛ", "tuo" to "ㄊㄨㄛ", "nuo" to "ㄋㄨㄛ", "luo" to "ㄌㄨㄛ",
        "dong" to "ㄉㄨㄥ", "tong" to "ㄊㄨㄥ", "nong" to "ㄋㄨㄥ", "long" to "ㄌㄨㄥ",
        "nv" to "ㄋㄩ", "lv" to "ㄌㄩ",
        // g k h
        "ga" to "ㄍㄚ", "ka" to "ㄎㄚ", "ha" to "ㄏㄚ",
        "ge" to "ㄍㄜ", "ke" to "ㄎㄜ", "he" to "ㄏㄜ",
        "gai" to "ㄍㄞ", "kai" to "ㄎㄞ", "hai" to "ㄏㄞ",
        "gao" to "ㄍㄠ", "kao" to "ㄎㄠ", "hao" to "ㄏㄠ",
        "gou" to "ㄍㄡ", "kou" to "ㄎㄡ", "hou" to "ㄏㄡ",
        "gan" to "ㄍㄢ", "kan" to "ㄎㄢ", "han" to "ㄏㄢ",
        "gang" to "ㄍㄤ", "kang" to "ㄎㄤ", "hang" to "ㄏㄤ",
        "geng" to "ㄍㄥ", "keng" to "ㄎㄥ", "heng" to "ㄏㄥ",
        "gu" to "ㄍㄨ", "ku" to "ㄎㄨ", "hu" to "ㄏㄨ",
        "guo" to "ㄍㄨㄛ", "kuo" to "ㄎㄨㄛ", "huo" to "ㄏㄨㄛ",
        "gui" to "ㄍㄨㄟ", "kui" to "ㄎㄨㄟ", "hui" to "ㄏㄨㄟ",
        "guan" to "ㄍㄨㄢ", "kuan" to "ㄎㄨㄢ", "huan" to "ㄏㄨㄢ",
        "guang" to "ㄍㄨㄤ", "kuang" to "ㄎㄨㄤ", "huang" to "ㄏㄨㄤ",
        "gong" to "ㄍㄨㄥ", "kong" to "ㄎㄨㄥ", "hong" to "ㄏㄨㄥ",
        // j q x
        "ji" to "ㄐㄧ", "qi" to "ㄑㄧ", "xi" to "ㄒㄧ",
        "jia" to "ㄐㄧㄚ", "qia" to "ㄑㄧㄚ", "xia" to "ㄒㄧㄚ",
        "jie" to "ㄐㄧㄝ", "qie" to "ㄑㄧㄝ", "xie" to "ㄒㄧㄝ",
        "jiao" to "ㄐㄧㄠ", "qiao" to "ㄑㄧㄠ", "xiao" to "ㄒㄧㄠ",
        "jian" to "ㄐㄧㄢ", "qian" to "ㄑㄧㄢ", "xian" to "ㄒㄧㄢ",
        "jin" to "ㄐㄧㄣ", "qin" to "ㄑㄧㄣ", "xin" to "ㄒㄧㄣ",
        "jiang" to "ㄐㄧㄤ", "qiang" to "ㄑㄧㄤ", "xiang" to "ㄒㄧㄤ",
        "jing" to "ㄐㄧㄥ", "qing" to "ㄑㄧㄥ", "xing" to "ㄒㄧㄥ",
        "ju" to "ㄐㄩ", "qu" to "ㄑㄩ", "xu" to "ㄒㄩ",
        "jue" to "ㄐㄩㄝ", "que" to "ㄑㄩㄝ", "xue" to "ㄒㄩㄝ",
        "juan" to "ㄐㄩㄢ", "quan" to "ㄑㄩㄢ", "xuan" to "ㄒㄩㄢ",
        "jun" to "ㄐㄩㄣ", "qun" to "ㄑㄩㄣ", "xun" to "ㄒㄩㄣ",
        // zh ch sh r z c s
        "zha" to "ㄓㄚ", "cha" to "ㄔㄚ", "sha" to "ㄕㄚ",
        "zhe" to "ㄓㄜ", "che" to "ㄔㄜ", "she" to "ㄕㄜ", "re" to "ㄖㄜ",
        "zhai" to "ㄓㄞ", "chai" to "ㄔㄞ", "shai" to "ㄕㄞ",
        "zhao" to "ㄓㄠ", "chao" to "ㄔㄠ", "shao" to "ㄕㄠ", "rao" to "ㄖㄠ",
        "zhou" to "ㄓㄡ", "chou" to "ㄔㄡ", "shou" to "ㄕㄡ", "rou" to "ㄖㄡ",
        "zhan" to "ㄓㄢ", "chan" to "ㄔㄢ", "shan" to "ㄕㄢ", "ran" to "ㄖㄢ",
        "zhang" to "ㄓㄤ", "chang" to "ㄔㄤ", "shang" to "ㄕㄤ", "rang" to "ㄖㄤ",
        "zheng" to "ㄓㄥ", "cheng" to "ㄔㄥ", "sheng" to "ㄕㄥ", "reng" to "ㄖㄥ",
        "zhu" to "ㄓㄨ", "chu" to "ㄔㄨ", "shu" to "ㄕㄨ", "ru" to "ㄖㄨ",
        "zhuo" to "ㄓㄨㄛ", "chuo" to "ㄔㄨㄛ", "shuo" to "ㄕㄨㄛ", "ruo" to "ㄖㄨㄛ",
        "zhui" to "ㄓㄨㄟ", "chui" to "ㄔㄨㄟ", "shui" to "ㄕㄨㄟ", "rui" to "ㄖㄨㄟ",
        "zhuan" to "ㄓㄨㄢ", "chuan" to "ㄔㄨㄢ", "shuan" to "ㄕㄨㄢ", "ruan" to "ㄖㄨㄢ",
        "zhuang" to "ㄓㄨㄤ", "chuang" to "ㄔㄨㄤ", "shuang" to "ㄕㄨㄤ",
        "zhong" to "ㄓㄨㄥ", "chong" to "ㄔㄨㄥ", "rong" to "ㄖㄨㄥ",
        "za" to "ㄗㄚ", "ca" to "ㄘㄚ", "sa" to "ㄙㄚ",
        "ze" to "ㄗㄜ", "ce" to "ㄘㄜ", "se" to "ㄙㄜ",
        "zai" to "ㄗㄞ", "cai" to "ㄘㄞ", "sai" to "ㄙㄞ",
        "zao" to "ㄗㄠ", "cao" to "ㄘㄠ", "sao" to "ㄙㄠ",
        "zou" to "ㄗㄡ", "cou" to "ㄘㄡ", "sou" to "ㄙㄡ",
        "zan" to "ㄗㄢ", "can" to "ㄘㄢ", "san" to "ㄙㄢ",
        "zang" to "ㄗㄤ", "cang" to "ㄘㄤ", "sang" to "ㄙㄤ",
        "zeng" to "ㄗㄥ", "ceng" to "ㄘㄥ", "seng" to "ㄙㄥ",
        "zu" to "ㄗㄨ", "cu" to "ㄘㄨ", "su" to "ㄙㄨ",
        "zuo" to "ㄗㄨㄛ", "cuo" to "ㄘㄨㄛ", "suo" to "ㄙㄨㄛ",
        "zui" to "ㄗㄨㄟ", "cui" to "ㄘㄨㄟ", "sui" to "ㄙㄨㄟ",
        "zuan" to "ㄗㄨㄢ", "cuan" to "ㄘㄨㄢ", "suan" to "ㄙㄨㄢ",
        "zong" to "ㄗㄨㄥ", "cong" to "ㄘㄨㄥ", "song" to "ㄙㄨㄥ",
        // 零声母与齐齿 / 合口 / 撮口呼
        "a" to "ㄚ", "o" to "ㄛ", "e" to "ㄜ", "er" to "ㄦ",
        "ai" to "ㄞ", "ei" to "ㄟ", "ao" to "ㄠ", "ou" to "ㄡ",
        "an" to "ㄢ", "en" to "ㄣ", "ang" to "ㄤ", "eng" to "ㄥ",
        "yi" to "ㄧ", "ya" to "ㄧㄚ", "ye" to "ㄧㄝ", "yao" to "ㄧㄠ", "you" to "ㄧㄡ",
        "yan" to "ㄧㄢ", "yin" to "ㄧㄣ", "yang" to "ㄧㄤ", "ying" to "ㄧㄥ", "yong" to "ㄩㄥ",
        "wu" to "ㄨ", "wa" to "ㄨㄚ", "wo" to "ㄨㄛ", "wai" to "ㄨㄞ", "wei" to "ㄨㄟ",
        "wan" to "ㄨㄢ", "wen" to "ㄨㄣ", "wang" to "ㄨㄤ", "weng" to "ㄨㄥ",
        "yu" to "ㄩ", "yue" to "ㄩㄝ", "yuan" to "ㄩㄢ", "yun" to "ㄩㄣ",
        "min" to "ㄇㄧㄣ",
    )

    /** 反向表：注音符号体 → 拼音字母体。 */
    val ZHUYIN_TO_PINYIN: Map<String, String> =
        PINYIN_TO_ZHUYIN.entries.associate { (pinyin, zhuyin) -> zhuyin to pinyin }

    /** 声调 → 注音调号缀符；一声不标。 */
    private val TONE_MARKS: Map<Int, String> = mapOf(
        1 to "", 2 to "ˊ", 3 to "ˇ", 4 to "ˋ", 0 to "·",
    )

    /** 注音调号缀符 → 声调；用于从注音串反解。 */
    private val MARK_TO_TONE: Map<Char, Int> = mapOf(
        'ˊ' to 2, 'ˇ' to 3, 'ˋ' to 4, '·' to 0,
    )

    /** 按拼音查注音；表外返 null。 */
    fun zhuyinOf(pinyin: String): String? = PINYIN_TO_ZHUYIN[pinyin]

    /** 按注音查拼音；表外返 null。 */
    fun pinyinOf(zhuyin: String): String? = ZHUYIN_TO_PINYIN[zhuyin]

    /** 声调对应的调号缀符；越界返空串。 */
    fun toneSymbol(tone: Int): String = TONE_MARKS[tone] ?: ""

    /** 调号缀符反解声调；非调号返 null。 */
    fun toneOfMark(mark: Char): Int? = MARK_TO_TONE[mark]
}
