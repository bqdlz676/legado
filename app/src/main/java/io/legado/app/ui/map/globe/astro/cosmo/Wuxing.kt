package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 五行五方锚点表 + 五行当令 / 德行表（纯 JVM 内核）。
 *
 * 出处：切片-27 T1（418–425 行，五方锚点）、T6（459–464 行，五行当令与德行）、
 * 冲突 15（209–213 行，相对中原的示意偏移）、冲突 8（161–166 行，单字不进全局词典）。
 * 口径：五锚点标 tier3「方位示意」，不画扇区衬底，不压既有城池标签；
 * 德行短语逐字照录《尚书·洪范》（`app/src/main/assets/books/尚书.txt:307`）；
 * 长夏（土）归季月末段，条目内注明「季夏归土」通行说（T6 第 4 条未验证项）。
 * 适用条件：供道相五方锚点布置、季节段读法与名物卡五行行呈现；本对象不做命理语义。
 */
object Wuxing {

    /**
     * 五行枚举（§4.6.2.7 `reigningElement: Wuxing`；木 / 火 / 土 / 金 / 水）。
     * @param element 行名；@param direction 五方；@param virtue 《洪范》德行短语；@param seasonRange 当令季节段。
     */
    enum class Wuxing(val element: String, val direction: String, val virtue: String, val seasonRange: String) {
        MU("木", "东", "曲直", "春"),
        HUO("火", "南", "炎上", "夏"),
        TU("土", "中", "稼穑", "长夏"),
        JIN("金", "西", "从革", "秋"),
        SHUI("水", "北", "润下", "冬");
    }

    /**
     * 五方锚点（T1 第 2 条字段：element / direction / lat / lng / colorToken / reignSeason）。
     * @param colorToken 当令取色 token 名（`brandGold`）；非当令映射 `textTertiary` alpha 0.35（§4.3 第 4 条）。
     */
    data class Anchor(
        val element: Wuxing,
        val direction: String,
        val lat: Double,
        val lng: Double,
        val colorToken: String,
        val reignSeason: String,
    )

    /**
     * 五行德行行（T6 第 1 条字段：element / seasonRange / direction / virtue / shengKe）。
     * @param shengKe 相生相克短语（知识呈现，不做推演命理）；相生在前，相克在后。
     */
    data class WuxingRow(
        val element: Wuxing,
        val seasonRange: String,
        val direction: String,
        val virtue: String,
        val shengKe: List<String>,
    )

    /** 当令取色 token（§4.3 第 4 条：锚点表五个共用此一处，不再逐行抄字符串）。 */
    private const val ANCHOR_COLOR_TOKEN: String = "brandGold"

    /** 中原锚点（冲突 15 指定的常量名）：五方锚点的基准点，也是南 / 北两点的经度来源。 */
    const val CENTRAL_LAT: Double = 34.0
    const val CENTRAL_LNG: Double = 112.0

    /** 四正相对中原的示意偏移（tier3「方位示意」）：东 +5°经、西 −5°经、南 −4°纬、北 +4°纬。 */
    private const val EAST_LNG_OFFSET_DEG: Double = 5.0
    private const val SOUTH_LAT_OFFSET_DEG: Double = 4.0

    /**
     * 锚点经纬（T1 第 3 条数值逐字：中原 (34.0,112.0)、东 (34.0,117.0)、西 (34.0,107.0)、
     * 南 (30.0,112.0)、北 (38.0,112.0)）。**这是锚点表唯一独有的数据**：
     * 方位字与季节段都来自枚举（`Wuxing.direction` / `Wuxing.seasonRange`），不在此重抄。
     *
     * 为什么改成「中原 + 偏移」而不是五个字面量：34.0 原先出现三次、112.0 出现四次，
     * 改一个基准点要手改七处，漏一处就出现「南北与中不在同一条经线」这种看不出来的错位；
     * 现在基准点只有 [CENTRAL_LAT] / [CENTRAL_LNG] 一处，偏移量两个常量。
     */
    private val ANCHOR_COORDS: Map<Wuxing, Pair<Double, Double>> = mapOf(
        Wuxing.MU to (CENTRAL_LAT to CENTRAL_LNG + EAST_LNG_OFFSET_DEG),
        Wuxing.HUO to (CENTRAL_LAT - SOUTH_LAT_OFFSET_DEG to CENTRAL_LNG),
        Wuxing.TU to (CENTRAL_LAT to CENTRAL_LNG),
        Wuxing.JIN to (CENTRAL_LAT to CENTRAL_LNG - EAST_LNG_OFFSET_DEG),
        Wuxing.SHUI to (CENTRAL_LAT + SOUTH_LAT_OFFSET_DEG to CENTRAL_LNG),
    )

    /**
     * 五方锚点表（序：木 / 火 / 土 / 金 / 水 = 东 / 南 / 中 / 西 / 北，与枚举声明序一致）。
     * 出处：《礼记·月令》五位帝神行；《春秋左传·昭公二十九年》五官段
     * （`app/src/main/assets/books/春秋左传.txt:3439`）。
     *
     * 为什么改成派生：旧写法把「东/南/中/西/北」「春/夏/长夏/秋/冬」两组字符串各抄一遍，
     * 与枚举是同一份事实的两处副本；`WuxingTest` 的「锚点与枚举同值且锚点序与枚举同序」只能事后比对，
     * 派生则是**结构上不可能不一致**。枚举闭合（五行五方），[values] 全量映射即完整。
     */
    val ANCHORS: List<Anchor> = Wuxing.values().map { e ->
        val (lat, lng) = ANCHOR_COORDS.getValue(e)
        Anchor(
            element = e,
            direction = e.direction,
            lat = lat,
            lng = lng,
            colorToken = ANCHOR_COLOR_TOKEN,
            reignSeason = e.seasonRange,
        )
    }

    /**
     * 五锚点是否全落在中国区盒内（冲突 15 第 3 条「都在 18–45N / 73–135E 中国区盒内」）。
     *
     * 为什么放在主代码而不是只写在测试里：`CosmoParams.CHINA_BOX_*` 四个常量此前**零消费**——
     * 只有测试里另抄了一遍 18/45/73/135。常量与测试各持一份，改任一边都不会红。
     * 这里把它收成唯一判据，宿主要做运行时自检（或验收要 grep）都只认这一处；
     * 返回 false 不抛：锚点是编译期常量，真越界属设计错误，应由调用方断言，派生层不许在初始化时崩。
     */
    fun allAnchorsInsideChinaBox(): Boolean = ANCHOR_COORDS.values.all { (lat, lng) ->
        lat in CosmoParams.CHINA_BOX_MIN_LAT..CosmoParams.CHINA_BOX_MAX_LAT &&
            lng in CosmoParams.CHINA_BOX_MIN_LNG..CosmoParams.CHINA_BOX_MAX_LNG
    }

    /** 相生相克短语（五行德行表唯一独有的数据；其余四列全部由枚举派生）。 */
    private val SHENG_KE: Map<Wuxing, List<String>> = mapOf(
        Wuxing.MU to listOf("木生火", "木克土"),
        Wuxing.HUO to listOf("火生土", "火克金"),
        Wuxing.TU to listOf("土生金", "土克水"),
        Wuxing.JIN to listOf("金生水", "金克木"),
        Wuxing.SHUI to listOf("水生木", "水克火"),
    )

    /**
     * 五行德行表（T6 第 3 条：德行短语与《洪范》原文逐字；相生相克为通行知识呈现）。
     * 旁证《春秋繁露》五行义（仓内 `app/src/main/assets/books/春秋繁露.txt`，条目回源对应篇句）。
     *
     * 同 [ANCHORS] 的口径：季节段 / 方位 / 德行三列由枚举派生，表里只留相生相克这一列独有数据。
     */
    val ROWS: List<WuxingRow> = Wuxing.values().map { e ->
        WuxingRow(e, e.seasonRange, e.direction, e.virtue, SHENG_KE.getValue(e))
    }

    /**
     * 由太阳黄经判当令五行（四立为界，长夏归土；§4.6.2.7）。
     * 区间按黄经：木 [315,45)、火 [45,105)、土 [105,135)、金 [135,225)、水 [225,315)。
     * 边界幂等：同一黄经重复调用逐字段相等；入参越界先归一化。
     */
    fun reigningElementAt(solarLongitudeDeg: Double): Wuxing {
        val lon = Jieqi.normalizeDeg(solarLongitudeDeg)
        return when {
            lon < 45.0 || lon >= 315.0 -> Wuxing.MU
            lon < 105.0 -> Wuxing.HUO
            lon < 135.0 -> Wuxing.TU
            lon < 225.0 -> Wuxing.JIN
            else -> Wuxing.SHUI
        }
    }

    /**
     * 按五行取锚点；枚举闭合，不返回 null。
     *
     * 消费方现状：本域主代码无调用点（`grep anchorOf(` 于 `astro/` 只命中本行）——`CosmoLayer`
     * 直接按 [ANCHORS] 同序遍历，`reigningElementAt` 拿到的是枚举本身。保留给
     * 「已知当令五行、要取它的方位点」的域外调用（名物卡跳锚、罗盘定位）。若域外确认不用可删。
     */
    fun anchorOf(element: Wuxing): Anchor = ANCHORS.first { it.element == element }
}
