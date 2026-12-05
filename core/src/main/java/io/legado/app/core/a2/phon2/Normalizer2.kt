package io.legado.app.core.a2.phon2

/**
 * 拼音切分内核内置表（不可变常量）。
 *
 * 为什么表随内核内置而不引外部拼音库：core 层要求零平台依赖、可被纯 JVM 复用；
 * 全量异读与 rare syllable 归上层数据包挂接，本层只钉死「可切分音节族」这条硬口径。
 * 表内 ü 为规范体；输入侧 v 与 j/q/x/y 后 u 由 [Normalizer2] 归一到 ü。
 */
internal object PhonTables2 {

    /** 声母全集；空串代表零声母。 */
    val ONSETS: Set<String> = setOf(
        "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h",
        "j", "q", "x", "zh", "ch", "sh", "r", "z", "c", "s", "y", "w",
    )

    /** 韵母全集（规范 ü 体）。 */
    val FINALS: Set<String> = setOf(
        "a", "o", "e", "i", "u", "ü",
        "ai", "ei", "ui", "ao", "ou", "iu", "ie", "üe", "er",
        "an", "en", "in", "un", "ün", "ang", "eng", "ing", "ong",
        "ia", "iao", "ian", "iang", "iong",
        "ua", "uo", "uai", "uan", "uang", "ueng", "üan",
    )

    /** j/q/x/y 后书写 u 实为 ü 的推定声母族。 */
    val UMLAUT_ONSETS: Set<String> = setOf("j", "q", "x", "y")

    /**
     * 规范体可切分音节族（无声调）。
     *
     * 收录普通话常用音节；表外音节在切分时落 INVALID 占位，不猜读音兜底。
     */
    val CANONICAL: Set<String> = setOf(
        // 零声母
        "a", "o", "e", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "er",
        "yi", "ya", "ye", "yao", "you", "yan", "yin", "yang", "ying", "yong", "yo",
        "wu", "wa", "wo", "wai", "wei", "wan", "wen", "wang", "weng",
        "yü", "yüe", "yüan", "yün",
        // b p m f
        "bo", "bai", "bei", "bao", "bei", "beng", "bi", "bie", "bian", "bin", "bing", "ban", "bang", "bu",
        "po", "pai", "pei", "pou", "peng", "pi", "pie", "pian", "pin", "ping", "pan", "pang", "pu",
        "mo", "mai", "mei", "mou", "me", "mi", "mie", "mian", "min", "ming", "man", "mang", "mu",
        "fo", "fei", "fan", "fang", "feng", "fu",
        // d t n l
        "da", "de", "dai", "dei", "dou", "dao", "deng", "di", "die", "dian", "ding", "dan", "dang", "dong", "du", "duo", "dui", "dun",
        "ta", "te", "tai", "tou", "tao", "teng", "ti", "tie", "tian", "ting", "tan", "tang", "tong", "tu", "tuo", "tui", "tun",
        "na", "ne", "nai", "nei", "nao", "nou", "neng", "ni", "nie", "nian", "nin", "ning", "nan", "nang", "nong", "nu", "nuo", "nü", "nüe",
        "la", "le", "lai", "lei", "lao", "lou", "leng", "li", "lie", "lian", "lin", "ling", "lan", "lang", "long", "lu", "luo", "liu", "lun", "lü", "lüe",
        // g k h
        "ga", "ge", "gai", "gei", "gou", "gao", "gang", "geng", "gong", "gu", "guo", "gui", "guan", "guang",
        "ka", "ke", "kai", "kou", "kao", "kang", "keng", "kong", "ku", "kuo", "kui", "kuan", "kuang",
        "ha", "he", "hai", "hei", "hou", "hao", "hang", "heng", "hong", "hu", "huo", "hui", "huan", "huang",
        // j q x（规范 ü 体）
        "ji", "jia", "jie", "jiao", "jiu", "jian", "jin", "jiang", "jing", "jiong", "jü", "jüe", "jüan", "jün",
        "qi", "qia", "qie", "qiao", "qiu", "qian", "qin", "qiang", "qing", "qiong", "qü", "qüe", "qüan", "qün",
        "xi", "xia", "xie", "xiao", "xiu", "xian", "xin", "xiang", "xing", "xiong", "xü", "xüe", "xüan", "xün",
        // zh ch sh r z c s
        "zha", "zhe", "zhai", "zhei", "zhou", "zhao", "zhang", "zheng", "zhong", "zhu", "zhuo", "zhui", "zhuan", "zhuang",
        "cha", "che", "chai", "chou", "chang", "cheng", "chong", "chu", "chuo", "chui", "chuan", "chuang",
        "sha", "she", "shai", "shou", "shao", "shan", "sheng", "shu", "shuo", "shui", "shuan", "shuang",
        "re", "rao", "rou", "ran", "rang", "reng", "rong", "ru", "ruo", "rui", "ruan",
        "za", "ze", "zai", "zei", "zou", "zao", "zan", "zeng", "zong", "zu", "zuo", "zui", "zuan",
        "ca", "ce", "cai", "cou", "cao", "can", "ceng", "cong", "cu", "cuo", "cui", "cuan",
        "sa", "se", "sai", "sou", "sao", "san", "seng", "song", "su", "suo", "sui", "suan",
    )
}

/**
 * ü / v / u 元音归一辅助件。
 *
 * 归一口径：输入 `v` 确定性转写为 ü（输入法约定）；j/q/x/y 后书写的 `u` 按
 * 普通话音系推定读 ü，记推定标记；字面 ü 原样保留。归一不改写声母韵母切分。
 */
object Normalizer2 {

    /** 归一回执：规范体字母 + 推定 umlaut 的音节计数。 */
    data class NormOutcome2(val normalized: String, val inferredUmlaut: Int)

    /** 把单个字母体归一到规范 ü 体。 */
    fun normalize(body: String): NormOutcome2 {
        val onset = longestOnset(body)
        val out = StringBuilder(body.length)
        var inferred = 0
        body.forEachIndexed { index, c ->
            when {
                c == 'v' -> out.append('ü')
                c == 'u' && onset in PhonTables2.UMLAUT_ONSETS && index >= onset.length -> {
                    out.append('ü')
                    inferred++
                }
                else -> out.append(c)
            }
        }
        return NormOutcome2(out.toString(), inferred)
    }

    /** 拆出声母与韵母；无匹配声母时声母为空串（零声母）。 */
    fun decompose(syllable: String): Pair<String, String> {
        val onset = longestOnset(syllable)
        return onset to syllable.substring(onset.length)
    }

    /** 取最长声母前缀；zh/ch/sh 优先于 z/c/s 匹配。 */
    private fun longestOnset(body: String): String {
        var best = ""
        for (onset in PhonTables2.ONSETS) {
            if (body.startsWith(onset) && onset.length > best.length) {
                best = onset
            }
        }
        return best
    }
}
