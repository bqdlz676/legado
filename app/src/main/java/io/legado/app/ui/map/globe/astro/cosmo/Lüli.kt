package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 十二律吕表（纯 JVM 内核）。
 *
 * 出处：切片-27 T5（451–457 行，字段 / 出处 / 单测锚点 / 未验证项）。
 * 律名对照《礼记·月令》律中条目（`app/src/main/assets/books/礼记.txt:875` 起十二月段）；
 * 比数对照《管子·地员》体系——仓内虽有 `管子.txt`，切片口径标「三分损益通行比，文献待补」，
 * 本层不做唯一正统比数断言（T5 第 3 条）。
 * 未验证：律高音高一期不发声（冲突 19，D27 音效未就绪时律名 / 律数仅文字显示）；
 * [relativeRatio] 仅文字展示，不做合成调音（T5 第 5 条）。
 * 适用条件：历法牌律徽与月令卡音律行读数；与 T4 `soundLü` 一一对应无缺漏（T5 第 4 条）。
 */
object Lüli {

    /**
     * 一条律（T5 第 2 条字段：lüName / relativeRatio / pairedMonth）。
     * @param relativeRatio 三分损益通行近似比（以黄钟 = 1.0 归一）；文献待补，不做音高合成。
     */
    data class Lü(val lüName: String, val relativeRatio: Double, val pairedMonth: String)

    /**
     * 十二律表（按月令月次排列，与 T4 十二月 `soundLü` 一一对应）。
     * 比数为五度相生 / 三分损益通行近似值，精确比数待《管子·地员》《吕氏春秋》对校后回填。
     */
    val LÜ_TABLE: List<Lü> = listOf(
        Lü("大蔟", 1.1250, "孟春"),
        Lü("夹钟", 1.0679, "仲春"),
        Lü("姑洗", 1.1852, "季春"),
        Lü("仲吕", 1.6648, "孟夏"),
        Lü("蕤宾", 1.0535, "仲夏"),
        Lü("林钟", 1.3333, "季夏"),
        Lü("夷则", 1.4047, "孟秋"),
        Lü("南吕", 1.7778, "仲秋"),
        Lü("无射", 1.2486, "季秋"),
        Lü("应钟", 1.5802, "孟冬"),
        Lü("黄钟", 1.0000, "仲冬"),
        Lü("大吕", 1.0535, "季冬"),
    )

    /** 按月令月次取律；月次为 12 行闭合表，查不到回退黄钟（不抛异常、不假命中）。 */
    fun lüOf(monthName: String): Lü =
        LÜ_TABLE.firstOrNull { it.pairedMonth == monthName } ?: LÜ_TABLE.first { it.lüName == "黄钟" }

    /** 按律名取律；查不到返回 null（边界由调用方降级，不构造半成品律）。 */
    fun lüByName(lüName: String): Lü? = LÜ_TABLE.firstOrNull { it.lüName == lüName }

    /** 十二律名完整性自检用：去重后应为 12 个（T5 第 4 条单测锚点）。 */
    fun distinctNames(): Set<String> = LÜ_TABLE.map { it.lüName }.toSet()
}
