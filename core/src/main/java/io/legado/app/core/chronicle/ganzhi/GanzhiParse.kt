package io.legado.app.core.chronicle.ganzhi

/**
 * 史书干支串解析：在任意包裹语汇中定位相邻的「天干字 + 地支字」，且须配成六十甲子之一。
 *
 * 受理形态（示例，非白名单穷举）：「甲子年」「甲子」「歲在甲子」「岁在甲子」「甲子之歲」
 * 「甲子之岁」。解析不出（字不在表、奇偶不配、无相邻干支位）一律返 null，不猜、不就近取字、
 * 不补默认干支。本件纯字符串处理：不读时钟、不联网、不引日期库。
 */
object GanzhiParse {

    /**
     * 解析入口。入参可空；返回合法干支；无法归属返 null。
     * 扫描相邻两字：首字落天干、次字落地支、配法入六十甲子，三者同时满足才命中。
     */
    fun parse(raw: String?): Ganzhi? {
        val text = raw?.trim().orEmpty()
        if (text.length < 2) return null
        val chars = text.toCharArray()
        for (i in 0 until chars.size - 1) {
            val stem = Stem.byLabel(chars[i]) ?: continue
            val branch = Branch.byLabel(chars[i + 1]) ?: continue
            // 配法不入六十甲子（如甲丑）：跳过该位继续扫，不在此位硬凑。
            Ganzhi.pair(stem, branch)?.let { return it }
        }
        return null
    }

    /** 仅取干支两字串；解析不出返 null。 */
    fun labelOf(raw: String?): String? = parse(raw)?.label
}
