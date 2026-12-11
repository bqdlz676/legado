package io.legado.app.core.bookidentity.norm

/**
 * 书名归一化：同名书合并前消除全角/标点/版本标注/繁简/大小写造成的排版差异。
 * 纯函数、无 IO、无时钟，输入原始书名输出可比较的规范串。
 */
object TitleNormalizer {

    // 繁简常用字小表：只收录书名高频字，避免引入外部繁简库；键为繁体、值为简体。
    private val TRAD_TO_SIMP = mapOf(
        "書" to "书", "夢" to "梦", "說" to "说", "記" to "记",
        "傳" to "传", "論" to "论", "詩" to "诗", "學" to "学",
        "國" to "国", "華" to "华", "龍" to "龙", "鳳" to "凤",
        "劍" to "剑", "俠" to "侠", "樓" to "楼", "閣" to "阁",
        "戰" to "战", "雲" to "云", "霧" to "雾", "靈" to "灵"
    )

    // 版本/装帧类后缀：这类标注不参与同名判定，命中即整段剔除。
    private val SUFFIXES = listOf(
        "修订版", "完整版", "珍藏版", "典藏版", "插图版", "注释版", "全本"
    )

    // 常见半角/全角标点：不同版本写法不一，保留只会制造差异，统一剔除。
    private val PUNCTUATION = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~。，、；：？！“”‘’（）《》〈〉【】「」『』·…—～"

    /** 全角字符偏移：全角 ASCII 与半角相差 0xFEE0，按此映射一次转宽字符。 */
    private fun toHalfWidth(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '　' -> sb.append(' ') // 全角空格归一为普通空格，便于后续整体剔除
                in '！'..'～' -> sb.append((ch.code - 0xFEE0).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** 剔除标点与空白：空格对书名匹配无意义，直接删除而非折叠为单空格。 */
    private fun stripPunctuation(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch.isWhitespace()) continue
            if (ch in PUNCTUATION) continue
            sb.append(ch)
        }
        return sb.toString()
    }

    /** 剔除版本后缀：反复剥离直到稳定，覆盖"全本修订版"这类叠加标注；再清残留空括号。 */
    private fun stripSuffix(input: String): String {
        var current = input
        var changed = true
        while (changed) {
            changed = false
            for (suffix in SUFFIXES) {
                if (current.endsWith(suffix)) {
                    current = current.removeSuffix(suffix)
                    changed = true
                    break
                }
            }
        }
        return current.replace("()", "").replace("（）", "")
    }

    /** 繁简映射：按字符逐个替换，只覆盖小表内高频字；表外字符保持原样。 */
    private fun tradToSimp(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(TRAD_TO_SIMP[ch.toString()] ?: ch)
        }
        return sb.toString()
    }

    /**
     * 归一入口：全角→半角 → 去标点空格 → 去版本后缀 → 繁简映射 → 小写。
     * 顺序不可乱：必须先转半角，后续括号/后缀匹配才稳定。
     */
    fun of(raw: String): String {
        if (raw.isBlank()) return ""
        val half = toHalfWidth(raw)
        val noPunct = stripPunctuation(half)
        val noSuffix = stripSuffix(noPunct)
        val simp = tradToSimp(noSuffix)
        return simp.lowercase()
    }
}
