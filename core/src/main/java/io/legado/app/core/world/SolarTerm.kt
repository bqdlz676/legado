package io.legado.app.core.world

/**
 * 二十四节气注册表：节气 ↔ 季节 ↔ 大观园物象 的联动口径。
 *
 * 口径（总纲 §三「地域气候、昼夜更迭、二十四节气物象化，对应大观园春桃夏荷秋菊冬雪」）：
 * 每个节气归属一个气象季节；季节物象组由 [SeasonPreset.floraTokens] 承载，本表只做
 * 「节气 → 季节 → 季节物象组」的联动查询，不重复登记素材键，避免两份清单漂移。
 *
 * 四季分组（农历每季六节气）：
 * - 春：立春 · 雨水 · 惊蛰 · 春分 · 清明 · 谷雨
 * - 夏：立夏 · 小满 · 芒种 · 夏至 · 小暑 · 大暑
 * - 秋：立秋 · 处暑 · 白露 · 秋分 · 寒露 · 霜降
 * - 冬：立冬 · 小雪 · 大雪 · 冬至 · 小寒 · 大寒
 *
 * 不可变：枚举封闭取值，wire 键与资产 JSON `solar_term` 字段逐字对齐。
 */
enum class SolarTerm(
    /** wire 键：小写拼音 slug，供资产 JSON / 装配侧对齐；不认不出回落 null，由调用侧留槽。 */
    val wire: String,
    /** 节气直显名；卡片直显用，不随素材键漂移。 */
    val label: String,
    /** 归属气象季节；季节物象组经 [Season] 关联到对应 preset。 */
    val season: Season,
) {
    // ── 春 ──────────────────────────────────────────────
    LICHUN("lichun", "立春", Season.SPRING),
    YUSHUI("yushui", "雨水", Season.SPRING),
    JINGZHE("jingzhe", "惊蛰", Season.SPRING),
    CHUNFEN("chunfen", "春分", Season.SPRING),
    QINGMING("qingming", "清明", Season.SPRING),
    GUAYU("guayu", "谷雨", Season.SPRING),

    // ── 夏 ──────────────────────────────────────────────
    LIXIA("lixia", "立夏", Season.SUMMER),
    XIAOMAN("xiaoman", "小满", Season.SUMMER),
    MANGZHONG("mangzhong", "芒种", Season.SUMMER),
    XIAZHI("xiazhi", "夏至", Season.SUMMER),
    XIAOSHU("xiaoshu", "小暑", Season.SUMMER),
    DASHU("dashu", "大暑", Season.SUMMER),

    // ── 秋 ──────────────────────────────────────────────
    LIQIU("liqiu", "立秋", Season.AUTUMN),
    CHUSHU("chushu", "处暑", Season.AUTUMN),
    BAILU("bailu", "白露", Season.AUTUMN),
    QIUFEN("qiufen", "秋分", Season.AUTUMN),
    HANLU("hanlu", "寒露", Season.AUTUMN),
    SHUANGJIANG("shuangjiang", "霜降", Season.AUTUMN),

    // ── 冬（含跨年的小寒 / 大寒，气象归冬）──────────────────
    LIDONG("lidong", "立冬", Season.WINTER),
    XIAOXUE("xiaoxue", "小雪", Season.WINTER),
    DAXUE("daxue", "大雪", Season.WINTER),
    DONGZHI("dongzhi", "冬至", Season.WINTER),
    XIAOHAN("xiaohan", "小寒", Season.WINTER),
    DAHAN("dahan", "大寒", Season.WINTER);

    companion object {
        /**
         * 按 wire 键解析；大小写 / 前后空白不敏感。
         * 认不出返 null——节气是快照可选槽位，不强行塞一个春季节气，避免错配物象。
         */
        fun fromWire(raw: String?): SolarTerm? =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() }

        /** 归属某季节的全部节气，按农历时序排列；每季固定六节。 */
        fun termsFor(season: Season): List<SolarTerm> =
            entries.filter { it.season == season }
    }
}
