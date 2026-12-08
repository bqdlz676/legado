package io.legado.app.ui.map.globe.astro.cosmo

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.floor
import kotlin.math.sin

/**
 * N-020 国学宇宙观层 · 二十四节气锚表与定气黄经公式（纯 JVM 内核）。
 *
 * 出处：切片-27 冲突 5（140–145 行，定气 + 明示近似）、T2（427–433 行，字段 / 出处 / 单测锚点）、
 * §4.6.2.3（赤纬公式）、§4.6.2.4（jieqi 含黄经锚角）。
 * 口径：节气按定气定义——太阳视黄经每 15° 一气，立春 315° 起；本层用低精度周年公式，
 * 明示为近似，时刻容差 ±1 天，单测只断言区间与锚角对应，不断言交节钟点（冲突 5 第 1/4 条）。
 * 适用条件：供 S1 契约派生与 S2 节气盘 / 物候线读数；历算精度归《中国天文年历》核对，未核前标 🟢黄。
 */
object Jieqi {

    /**
     * 一条节气锚位（T2 第 2 条字段逐字对齐）。
     *
     * @param name 节气名（立春…冬至 24 个）；
     * @param solarLongitudeDeg 黄经锚角，0/15/…/345，等差 15°；
     * @param monthBranch 月建（节气为界，立春换寅月，冲突 6 第 1 条）；
     * @param messageGua 当月消息卦名（与 [Guaqi] 同卦气说体系）；
     * @param lüName 当月节气音比之律（与 [Lüli] 一一对应）；
     * @param houFirst 一期初候 1 条（冲突 10：次候 / 末候 48 条二期扩）。
     */
    data class Jieqi(
        val name: String,
        val solarLongitudeDeg: Double,
        val monthBranch: String,
        val messageGua: String,
        val lüName: String,
        val houFirst: String,
    )

    /**
     * 一条初候记录（§4.6.2.5 `hou: Hou?`；一期仅初候 24，次末候 null）。
     * @param name 候名（如「东风解冻」）；@param jieqiName 所属节气；@param sourceRef 库内原文行号锚点。
     */
    data class Hou(val name: String, val jieqiName: String, val sourceRef: String)

    /**
     * 二十四节气表（T2 第 2 条；按黄经 0°→345° 升序，便于最近锚角吸附）。
     * 物候初候对照《礼记·月令》十二月段（`app/src/main/assets/books/礼记.txt:875` 起）；
     * 律名对照同段「律中」条目；卦气说配卦通行传承（T3 第 3 条，流派差异不做唯一正统断言）。
     */
    val JIEQI_TABLE: List<Jieqi> = listOf(
        Jieqi("春分", 0.0, "卯", "临", "夹钟", "玄鸟至"),
        Jieqi("清明", 15.0, "辰", "泰", "姑洗", "桐始华"),
        Jieqi("谷雨", 30.0, "辰", "泰", "姑洗", "萍始生"),
        Jieqi("立夏", 45.0, "巳", "大壮", "仲吕", "蝼蝈鸣"),
        Jieqi("小满", 60.0, "巳", "大壮", "仲吕", "苦菜秀"),
        Jieqi("芒种", 75.0, "午", "夬", "蕤宾", "螳螂生"),
        Jieqi("夏至", 90.0, "午", "夬", "蕤宾", "鹿角解"),
        Jieqi("小暑", 105.0, "未", "乾", "林钟", "温风至"),
        Jieqi("大暑", 120.0, "未", "乾", "林钟", "腐草为萤"),
        Jieqi("立秋", 135.0, "申", "姤", "夷则", "凉风至"),
        Jieqi("处暑", 150.0, "申", "姤", "夷则", "鹰乃祭鸟"),
        Jieqi("白露", 165.0, "酉", "遁", "南吕", "鸿鴈来"),
        Jieqi("秋分", 180.0, "酉", "遁", "南吕", "玄鸟归"),
        Jieqi("寒露", 195.0, "戌", "否", "无射", "鸿鴈来宾"),
        Jieqi("霜降", 210.0, "戌", "否", "无射", "豺乃祭兽"),
        Jieqi("立冬", 225.0, "亥", "观", "应钟", "水始冰"),
        Jieqi("小雪", 240.0, "亥", "观", "应钟", "虹藏不见"),
        Jieqi("大雪", 255.0, "子", "剥", "黄钟", "鹖旦不鸣"),
        Jieqi("冬至", 270.0, "子", "剥", "黄钟", "蚯蚓结"),
        Jieqi("小寒", 285.0, "丑", "坤", "大吕", "鴈北乡"),
        Jieqi("大寒", 300.0, "丑", "坤", "大吕", "鸡乳"),
        Jieqi("立春", 315.0, "寅", "复", "大蔟", "东风解冻"),
        Jieqi("雨水", 330.0, "寅", "复", "大蔟", "獭祭鱼"),
        Jieqi("惊蛰", 345.0, "卯", "临", "夹钟", "桃始华"),
    )

    /** 初候 → 库内《礼记》行号锚点（T2 第 3 条；一期只挂初候，行号以切片 §五 T4 回源清单为准）。 */
    private val HOU_SOURCE: Map<String, String> = mapOf(
        "玄鸟至" to "礼记.txt:905",
        "桐始华" to "礼记.txt:921",
        "萍始生" to "礼记.txt:921",
        "蝼蝈鸣" to "礼记.txt:947",
        "苦菜秀" to "礼记.txt:947",
        "螳螂生" to "礼记.txt:971",
        "鹿角解" to "礼记.txt:987",
        "温风至" to "礼记.txt:993",
        "腐草为萤" to "礼记.txt:993",
        "凉风至" to "礼记.txt:1015",
        "鹰乃祭鸟" to "礼记.txt:1015",
        "鸿鴈来" to "礼记.txt:1033",
        "玄鸟归" to "礼记.txt:1033",
        "鸿鴈来宾" to "礼记.txt:1065",
        "豺乃祭兽" to "礼记.txt:1065",
        "水始冰" to "礼记.txt:1095",
        "虹藏不见" to "礼记.txt:1095",
        "鹖旦不鸣" to "礼记.txt:1123",
        "蚯蚓结" to "礼记.txt:1139",
        "鴈北乡" to "礼记.txt:1151",
        "鸡乳" to "礼记.txt:1151",
        "东风解冻" to "礼记.txt:877",
        "獭祭鱼" to "礼记.txt:877",
        "桃始华" to "礼记.txt:901",
    )

    /** 初候记录索引；一期 24 条齐全，次候 / 末候不建表（冲突 10 第 1 条）。 */
    val HOU_TABLE: List<Hou> = JIEQI_TABLE.map {
        Hou(it.houFirst, it.name, HOU_SOURCE[it.houFirst] ?: "出处待核")
    }

    /**
     * 低精度太阳视黄经（§4.6.2.2；明示近似，容差 ±1 天）。
     * 取 UTC 年积日按周年正弦反解；与既有 `Sun.direction` 的赤纬相位同口径（冲突 5 第 3 条），
     * 不读椭圆轨道 / 章动分量，满足「节气刻度 + 六读法同帧」的呈现需求。
     */
    fun solarLongitudeDeg(utcMillis: Long): Double {
        val localDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val dayOfYear = localDate.dayOfYear.toDouble()
        val raw = (dayOfYear - 81.0) * 360.0 / 365.25
        return ((raw % 360.0) + 360.0) % 360.0
    }

    /**
     * 直射赤纬 δ = arcsin(sin 23.44° · sin λ)（§4.6.2.3）；
     * 视觉倾角沿用 23.5 双轨口径，历算公式用 23.44（冲突 5 第 3 条）。结果钳制在 [-23.44, 23.44]。
     */
    fun declinationDeg(solarLongitudeDeg: Double): Double {
        val tiltRad = CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG * PI / 180.0
        val lonRad = normalizeDeg(solarLongitudeDeg) * PI / 180.0
        val value = asin(sin(tiltRad) * sin(lonRad)) * 180.0 / PI
        return value.coerceIn(-CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG, CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG)
    }

    /** 由黄经锚角找最近节气（节气盘离散落点用；连续拖拽过程不吸附，冲突 14 第 1 条）。 */
    fun jieqiAt(solarLongitudeDeg: Double): Jieqi {
        val lon = normalizeDeg(solarLongitudeDeg)
        val index = floor(lon / CosmoParams.SOLAR_LONGITUDE_SPACING_DEG + 0.5).toLong()
            .mod(JIEQI_TABLE.size)
        return JIEQI_TABLE[index.toInt()]
    }

    /** 由节气名取初候；查不到返回 null（边界不抛异常，禁 null 兜底之外的假命中）。 */
    fun houOf(jieqiName: String): Hou? = HOU_TABLE.firstOrNull { it.jieqiName == jieqiName }

    /** 黄经归一化到 [0, 360)；幂等，重复调用结果逐位相等；非有限值回 0°，不抛受控异常。 */
    fun normalizeDeg(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        return (((deg % 360.0) + 360.0) % 360.0).coerceIn(0.0, 359.9999)
    }

    /** 整数取模（Kotlin `%` 对负数保留符号，这里一律回正，避免月建 / 卦序越界）。 */
    private fun Long.mod(n: Int): Long = ((this % n) + n) % n
}
