package io.legado.app.ui.map.globe.astro.cosmo

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * N-020 国学宇宙观层 · 二十四节气锚表与定气黄经公式（纯 JVM 内核）。
 *
 * 出处：切片-27 冲突 5（140–145 行，定气 + 明示近似）、T2（427–433 行，字段 / 出处 / 单测锚点）、
 * §4.6.2.3（赤纬公式）、§4.6.2.4（jieqi 含黄经锚角）。
 * 口径：节气按定气定义——太阳视黄经每 15° 一气，立春 315° 起。
 * 精度：视黄经用 Meeus 简化星历（平黄经 + 中心差三项 + 章动/光行差改正），误差约 0.01°
 * ＝约 15 分钟时间量级，比「定气 ±1 天」的呈现要求富余两个数量级；不再用「年积日线性整除」那种
 * 一天一跳的粗式（旧式在交节当天的读数会整天不动，卦条与锋线也跟着整天不动）。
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
     * 造一行节气：`messageGua` 由月建派生（唯一源 [Guaqi.guaOf]），不在这里再抄一遍。
     *
     * 历史教训：十二消息卦曾整表错位两个月（冬至显示「剥」、立春显示「复」），根因就是
     * 「月建 → 消息卦」这条对应关系在节气表与卦表各手写一份，改一处忘另一处。
     * 现在卦只从月建一处取，抄错的可能性从 24 处降到 0。
     */
    private fun row(
        name: String,
        lon: Double,
        branch: String,
        lüName: String,
        houFirst: String,
    ): Jieqi = Jieqi(name, lon, branch, Guaqi.guaOf(branch).guaName, lüName, houFirst)

    /**
     * 二十四节气表（T2 第 2 条；按黄经 0°→345° 升序，便于最近锚角吸附）。
     * 物候初候对照《礼记·月令》十二月段（`app/src/main/assets/books/礼记.txt:875` 起）；
     * 律名对照同段「律中」条目；卦由月建派生（[row]），不另抄。
     */
    val JIEQI_TABLE: List<Jieqi> = listOf(
        row("春分", 0.0, "卯", "夹钟", "玄鸟至"),
        row("清明", 15.0, "辰", "姑洗", "桐始华"),
        row("谷雨", 30.0, "辰", "姑洗", "萍始生"),
        row("立夏", 45.0, "巳", "仲吕", "蝼蝈鸣"),
        row("小满", 60.0, "巳", "仲吕", "苦菜秀"),
        row("芒种", 75.0, "午", "蕤宾", "螳螂生"),
        row("夏至", 90.0, "午", "蕤宾", "鹿角解"),
        row("小暑", 105.0, "未", "林钟", "温风始至"),
        row("大暑", 120.0, "未", "林钟", "腐草为萤"),
        row("立秋", 135.0, "申", "夷则", "凉风至"),
        row("处暑", 150.0, "申", "夷则", "鹰乃祭鸟"),
        row("白露", 165.0, "酉", "南吕", "鸿鴈来"),
        row("秋分", 180.0, "酉", "南吕", "雷始收声"),
        row("寒露", 195.0, "戌", "无射", "鸿鴈来宾"),
        row("霜降", 210.0, "戌", "无射", "豺乃祭兽"),
        row("立冬", 225.0, "亥", "应钟", "水始冰"),
        row("小雪", 240.0, "亥", "应钟", "虹藏不见"),
        row("大雪", 255.0, "子", "黄钟", "鹖旦不鸣"),
        row("冬至", 270.0, "子", "黄钟", "蚯蚓结"),
        row("小寒", 285.0, "丑", "大吕", "鴈北乡"),
        row("大寒", 300.0, "丑", "大吕", "鸡乳"),
        row("立春", 315.0, "寅", "大蔟", "东风解冻"),
        row("雨水", 330.0, "寅", "大蔟", "獭祭鱼"),
        row("惊蛰", 345.0, "卯", "夹钟", "桃始华"),
    )

    /**
     * 初候 → 库内《礼记》行号锚点（T2 第 3 条；一期只挂初候，行号以切片 §五 T4 回源清单为准）。
     *
     * 一句多候的口径（极易被误判为行号抄错）：礼记一段常把同月两候写在同一句里，
     * 例如 921「桐始华，田鼠化为鴽，虹始见，萍始生。」（清明 15° 与谷雨 30° 同属辰月）、
     * 947「蝼蝈鸣，蚯蚓出，王瓜生，苦菜秀。」（立夏与小满同属巳月）。全表共 8 组两条初候共用一行。
     * 所以「同一行号出现两次」是正确的；取候仍按节气各取其一，不合并、不互相顶替。
     * 不变量断言见 `CosmoProvenanceTest.初候-同句共用行号的两候必同月建`（共用一行必同月建，错月即红）。
     */
    internal val HOU_SOURCE: Map<String, String> = mapOf(
        "玄鸟至" to "礼记.txt:905",
        "桐始华" to "礼记.txt:921",
        "萍始生" to "礼记.txt:921",
        "蝼蝈鸣" to "礼记.txt:947",
        "苦菜秀" to "礼记.txt:947",
        "螳螂生" to "礼记.txt:971",
        "鹿角解" to "礼记.txt:987",
        "温风始至" to "礼记.txt:993",
        "腐草为萤" to "礼记.txt:993",
        "凉风至" to "礼记.txt:1015",
        "鹰乃祭鸟" to "礼记.txt:1015",
        "鸿鴈来" to "礼记.txt:1033",
        "雷始收声" to "礼记.txt:1053",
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
     * 太阳视黄经（°），Meeus 简化星历（§4.6.2.2 的「定气」实现）。
     *
     * 为什么换掉年积日线性式：旧式 `(dayOfYear-81)*360/365.25` 一天只变一次，交节当天读数整天不动，
     * 卦条阳爻与物候锋线也跟着整天不动，推演拨到小时级时看不出变化；且平黄经不匀，二分二至附近
     * 每气可差到 0.3°（约 7 小时）。现式三差改正后残差 ~0.01°，代价是三次三角函数，仍在纯函数里。
     * 输入 UTC 毫秒，输出 [0, 360)；非有限输入不抛（经 normalizeDeg 兜底为 0）。
     */
    fun solarLongitudeDeg(utcMillis: Long): Double {
        if (utcMillis == Long.MIN_VALUE || utcMillis == Long.MAX_VALUE) return 0.0
        val t = julianCenturies(utcMillis)
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) * PI / 180.0
        val center = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m) +
            (0.019993 - 0.000101 * t) * sin(2 * m) +
            0.000289 * sin(3 * m)
        val omega = (125.04 - 1934.136 * t) * PI / 180.0
        // 章动 + 光行差改正：视黄经 = 真黄经 − 0.00569° − 0.00478°·sin Ω
        val apparent = l0 + center - 0.00569 - 0.00478 * sin(omega)
        return normalizeDeg(apparent)
    }

    /**
     * 真太阳时差（分钟）：视太阳时 − 平太阳时，全年在 −14.3 ～ +16.4 分之间摆动。
     *
     * 出处与状态（必须写清，否则下一个人会以为是规格要求）：
     * - 切片-27 全文没有「真太阳时 / 日晷 / 正午」条目（已逐字 grep 无命中），本函数**不是规格要求**；
     * - 当前**零消费者**（`grep equationOfTimeMinutes` 只命中本文件与两条用例）。
     * 保留理由：坤舆图二期若要「正午线 / 日晷读数」或把交节时刻从区时换到地方视时，这是唯一正确的换算项，
     * 公式为 NOAA 标准式（黄赤交角 + 偏心率 + 近日点三项），量纲分钟、正值为日晷快于钟表。
     * 铁律：它只作备用数学件，**不得**进入命理排盘（时柱口径见 wins 第三十七节）。
     */
    fun equationOfTimeMinutes(utcMillis: Long): Double {
        if (utcMillis == Long.MIN_VALUE || utcMillis == Long.MAX_VALUE) return 0.0
        val t = julianCenturies(utcMillis)
        val l0 = (280.46646 + 36000.76983 * t) * PI / 180.0
        val m = (357.52911 + 35999.05029 * t) * PI / 180.0
        val e = 0.016708634 - 0.000042037 * t
        val epsilon = (23.439291 - 0.0130042 * t) * PI / 180.0
        val y = tan(epsilon / 2).let { it * it }
        val value = y * sin(2 * l0) - 2 * e * sin(m) +
            4 * e * y * sin(m) * cos(2 * l0) -
            0.5 * y * y * sin(4 * l0) -
            1.25 * e * e * sin(2 * m)
        return value * 180.0 / PI * 4.0
    }

    /** 自 J2000.0 起的儒略世纪数（UTC；日长按 86400 秒，忽略闰秒）。 */
    private fun julianCenturies(utcMillis: Long): Double =
        (utcMillis / CosmoParams.DAY_MS.toDouble() + 2_440_587.5 - 2_451_545.0) / 36_525.0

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

    /**
     * 当令节气（交节即换）：λ 落在「锚角 ≤ λ < 锚角+15°」的那一气。
     *
     * 为什么必须与 [jieqiAt]（最近锚角）分开并存：盘面标签取最近刻度是对的（针在两口之间时靠近谁标谁），
     * 但月建、月令、当令卦必须在**交节那一刻**换。最近锚角会让月建提前 7.5°（约 7.6 天）改月，
     * 于是年干支已按 λ≥315 换了、月干支还停在上个月，两条读数互相打脸。
     * 实测 2026-01-28…02-03：最近锚角判「立春/寅月」，而立春交节在 02-04 04:02，那几天应是丑月。
     */
    fun jieqiAtExact(solarLongitudeDeg: Double): Jieqi {
        val lon = normalizeDeg(solarLongitudeDeg)
        val index = floor(lon / CosmoParams.SOLAR_LONGITUDE_SPACING_DEG).toLong()
            .mod(JIEQI_TABLE.size)
        return JIEQI_TABLE[index.toInt()]
    }

    /**
     * 视黄经 → 时刻：在 [nearUtcMillis] 附近求「太阳视黄经正好等于 [targetLongitudeDeg]」的时刻。
     *
     * 为什么内核必须有这条逆解：宿主（`host/CosmoClockResolver.jieqiUtcMillis`）现用
     * `dayOfYear = 81 + λ·365.25/360` 的匀速逆式，把「黄经均速推进」当了真。实际太阳视黄经
     * 因轨道偏心率在近日点快、远地点慢，单度用时 23.7–25.1 小时不等，累计到下半年偏移超过一天，
     * 于是「冬至」卡座会落在 12/21 20:00（此时 λ=269.63 < 270）而显示成大雪。
     * 本函数直接对黄经函数二分求根，交点时刻误差只剩黄经公式本身的 ±15 分钟量级。
     *
     * 单调性：视黄经在一个回归年内严格单调递增（0→360），所以窗口内穿越唯一，
     * 二分只需要「左端差为负、右端差为正」的括；跨 0°/360° 的节气（春分）用 [wrap180] 折回处理。
     *
     * @param targetLongitudeDeg 目标视黄经（度；越界自动归一到 [0,360)）
     * @param nearUtcMillis 参考时刻。先扫 ±20 日（> 相邻节气最长间隔 15.8 日，正常调用一次即中），
     *   再退 ±200 日（覆盖「随手给当前时刻」的误用；±200 日是安全值：任何目标黄经与参考时刻的角距
     *   都不会超过 180°，而 200 日≈197° 已越过对径点，够把穿越包进窗口）。
     *   宽窗内会括住十几次穿越，[searchCrossing] 按「距 near 最近」取，不会返回窗口里最早的那次。
     * @return 穿越时刻（UTC 毫秒）；极端输入或两段窗口都没括到（黄经函数不再单调，属被改坏）时
     *   原样返回 [nearUtcMillis]（不抛、不返回 0、不编答案）
     */
    fun utcMillisOfLongitude(targetLongitudeDeg: Double, nearUtcMillis: Long): Long {
        if (nearUtcMillis == Long.MIN_VALUE || nearUtcMillis == Long.MAX_VALUE) return nearUtcMillis
        val target = normalizeDeg(targetLongitudeDeg)
        val dayMs = CosmoParams.DAY_MS
        // 两段窗口：先窄（20 日，够覆盖「已给粗估时刻」的常见调用），再宽（±200 日，覆盖「随手给当前时刻」的误用）。
        // 为什么要宽的那一段：接口是公开的，若调用方拿「此刻」当参考去求下一个立春，窄窗口里根本没有穿越，
        // 静默返回原值会让节气盘跳到错误位置；宽窗口保证任何参考时刻都能找到最近一次穿越。
        for (halfWindowDays in intArrayOf(20, 200)) {
            val found = searchCrossing(target, nearUtcMillis, halfWindowDays * dayMs)
            if (found != null) return found
        }
        return nearUtcMillis
    }

    /**
     * 在 [near ± halfWindowMs] 内找 λ 穿越并二分割到亚秒；找不到返回 null。
     *
     * 为什么返回「最近的那次」而不是「第一次扫到的那次」：宽窗（±200 日）会括住十几次穿越，
     * 从窗口左端顺序扫必然先撞上最早的一次——于是「拿此刻求下一个立春」会返回 200 天前的立春，
     * 与 KDoc「找到最近一次穿越」的承诺相反，调用方（节气盘落点、卡面时刻）会整块跳到去年。
     * 所以这里记录所有括、按 |t − near| 取最小。窄窗通常只有 0~1 个括，行为与旧版一致。
     */
    private fun searchCrossing(target: Double, nearUtcMillis: Long, halfWindowMs: Long): Long? {
        val dayMs = CosmoParams.DAY_MS
        var bestT: Long? = null
        var bestDist = Long.MAX_VALUE
        var leftT = nearUtcMillis - halfWindowMs
        var leftD = wrap180Deg(solarLongitudeDeg(leftT) - target)
        while (leftT < nearUtcMillis + halfWindowMs) {
            val rightT = leftT + dayMs
            val rightD = wrap180Deg(solarLongitudeDeg(rightT) - target)
            if (leftD <= 0.0 && rightD > 0.0) {
                var lo = leftT
                var hi = rightT
                // 60 次二分把 1 日区间压到 1 日 / 2^60，实际由黄经函数的连续精度封顶（亚秒级）。
                repeat(60) {
                    val mid = lo + (hi - lo) / 2
                    if (wrap180Deg(solarLongitudeDeg(mid) - target) < 0.0) lo = mid else hi = mid
                }
                val mid = lo + (hi - lo) / 2
                val dist = kotlin.math.abs(mid - nearUtcMillis)
                if (dist < bestDist) {
                    bestDist = dist
                    bestT = mid
                }
            }
            leftT = rightT
            leftD = rightD
        }
        // 窗口内没有括：交给调用方拿回原值，不编答案。
        return bestT
    }

    /**
     * 角度差折到 **(−180, 180]**：求根时跨 0°/360° 的唯一处理点。
     *
     * 开闭方向是判据的一部分，别改成 [−180, 180)：−180 折成 +180 后，扫过「目标的对径点」出现的是
     * 正→负跳变，与 [searchCrossing] 的负→正判据相反，所以不会被误判成一次穿越；
     * 若把 −180 留在负侧，对径点处会冒出「−181 → −179」式的假穿越，而宽窗（±200 日）里
     * 它比真穿越更靠近参考时刻，二分后会把冬至算成夏至。
     */
    private fun wrap180Deg(deg: Double): Double {
        var x = deg % 360.0
        if (x > 180.0) x -= 360.0
        if (x <= -180.0) x += 360.0
        return x
    }

    /** 由节气名取初候；查不到返回 null（边界不抛异常，禁 null 兜底之外的假命中）。 */
    fun houOf(jieqiName: String): Hou? = HOU_TABLE.firstOrNull { it.jieqiName == jieqiName }

    /** 黄经归一化到 [0, 360)；幂等，重复调用结果逐位相等；非有限值回 0°，不抛受控异常。 */
    fun normalizeDeg(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        // 上界为什么不取 360：360 归一后等于 0，`floor(360/15)=24` 会取到 JIEQI_TABLE[24] 越界。
        // 上界为什么不取 359.9999（旧值）：那等于人为制造 1e-4° 的不连续缺口，
        // 交节求根（utcMillisOfLongitude）在跨年处会把残差顶到阈值边缘；用 359.999999 既防越界又不缺精度。
        return (((deg % 360.0) + 360.0) % 360.0).coerceIn(0.0, 359.999999)
    }

    /** 整数取模（Kotlin `%` 对负数保留符号，这里一律回正，避免月建 / 卦序越界）。 */
    private fun Long.mod(n: Int): Long = ((this % n) + n) % n
}
