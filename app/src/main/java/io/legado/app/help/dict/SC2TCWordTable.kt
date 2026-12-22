package io.legado.app.help.dict

/**
 * KNOW-PARALLEL-01 · 简繁词级离线词表（纯 JVM，不读资产 / 不依赖 Context）。
 *
 * 规格 §6.1：简繁对照用离线词表（Char.json / Word.json 思路）；无法转换保留原字并标注；
 * 词表缺失跳过转换只显示原文。
 *
 * 与既有 [io.legado.app.help.HanConv] 分工：HanConv 走 `ts.txt` / `st.txt` 单字映射
 * （Context 资产）；本件补常用词组层，长词优先命中。装配时把单字表读音 / 映射注入
 * [charMap] 兜底；词表与单字表都缺的字保留原字，记入 [ConvResult.missed] 供显式标注。
 */
object SC2TCWordTable {

    /** 未命中单字记录：原字 + 在原文中的下标。 */
    data class Miss(val char: Char, val index: Int)

    /**
     * 转换结论。
     *
     * @param text    转换后文本（未命中字保留原字）
     * @param missed  词表 / 单字表均未命中的汉字清单
     * @param hasMiss 是否存在未命中字（宿主据此挂「未转」标注）
     */
    data class ConvResult(
        val text: String,
        val missed: List<Miss>,
        val hasMiss: Boolean,
    ) {
        /** 标注展示串：未命中字以〔〕包裹，命中词照常输出；无未命中时与 [text] 同文。 */
        fun markedText(): String {
            if (!hasMiss) return text
            val missAt = missed.associateBy { it.index }
            val sb = StringBuilder(text.length + missed.size * 2)
            text.forEachIndexed { i, c ->
                if (missAt.containsKey(i)) sb.append('〔').append(c).append('〕') else sb.append(c)
            }
            return sb.toString()
        }
    }

    /** 简体 → 繁体常用词组（词级层；长词优先匹配）。 */
    private val SC_TO_TC: Map<String, String> = mapOf(
        "头发" to "頭髮", "面包" to "麵包", "里面" to "裡面", "后面" to "後面",
        "日记" to "日記", "网络" to "網絡", "记录" to "記錄", "声音" to "聲音",
        "学习" to "學習", "认识" to "認識", "说话" to "說話", "这样" to "這樣",
        "哪里" to "哪裡", "历史" to "歷史", "身体" to "身體", "告诉" to "告訴",
        "进来" to "進來", "时间" to "時間", "门户" to "門戶", "斗争" to "鬥爭",
        "云雾" to "雲霧", "花鸟" to "花鳥", "诗词" to "詩詞", "读书" to "讀書",
        "写字" to "寫字", "规则" to "規則", "语言" to "語言", "记忆" to "記憶",
        "评论" to "評論", "面条" to "麵條", "众生" to "眾生",
    )

    /** 繁体 → 简体：由词表反推，缺词回落单字表。 */
    private val TC_TO_SC: Map<String, String> = SC_TO_TC.entries.associate { (t, s) -> s to t }

    /** 简体转繁体；[charMap] 为宿主注入的单字映射（HanConv 资产派生），可空。 */
    fun toTrad(text: String, charMap: Map<Char, Char> = emptyMap()): ConvResult =
        convert(text, SC_TO_TC, charMap)

    /** 繁体转简体；[charMap] 为宿主注入的单字映射（HanConv 资产派生），可空。 */
    fun toSimp(text: String, charMap: Map<Char, Char> = emptyMap()): ConvResult =
        convert(text, TC_TO_SC, charMap)

    private fun convert(
        text: String,
        wordMap: Map<String, String>,
        charMap: Map<Char, Char>,
    ): ConvResult {
        if (text.isEmpty()) return ConvResult("", emptyList(), false)
        val out = StringBuilder(text.length)
        val missed = ArrayList<Miss>(4)
        var i = 0
        while (i < text.length) {
            // 长词优先：取 2 字词（本表词长均为 2）；命中整词跳两字
            val word = text.substring(i).take(2)
            val target = if (word.length == 2) wordMap[word] else null
            if (target != null) {
                out.append(target)
                i += 2
                continue
            }
            val c = text[i]
            val single = charMap[c]
            when {
                single != null -> out.append(single)
                c.isHanzi() -> {
                    // 词表与单字表均未命中：保留原字并登记未命中
                    out.append(c)
                    missed.add(Miss(c, i))
                }
                else -> out.append(c)
            }
            i += 1
        }
        return ConvResult(out.toString(), missed, missed.isNotEmpty())
    }

    private fun Char.isHanzi(): Boolean = this in '\u4e00'..'\u9fff'
}
