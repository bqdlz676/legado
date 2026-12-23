package io.legado.app.core.chronicle

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * 二十四节气定气求解内核（纯 JVM，只引 kotlin.math；不联网、不读外部历书、不读系统时钟）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 [SolarTermPhenologyContract]：既有件管「节气 → 七十二候候名 / 物候 / 农事」文案表，
 *   不做日期定位、不产出交节时刻；本件只管天文定位——某 UTC 瞬间落在哪一气、该气与下一交节
 *   的交接时刻、节气内进度、节气盘连续角度与吸附档、当期初候名。两件共用同一套二十四节气位次，
 *   候名文案本体仍归既有物候表，本件只取每期初候一条作定位锚点。
 * - 对 [SolarTermWeatherContract]：既有件按公历近似月日查氛围参数，明示不做历书交节时刻推算；
 *   本件不产出雾 / 雨 / 雪 / 风 / 霾强度与色温，只回天文相位。
 * - 对 [SexagenaryCycleContract]：既有件管公元年干支；日级干支、月建换月不在本件，本件不推干支。
 *
 * ## 口径与边界（切片-27 §三 冲突 5 / 6 / 10 / 14）
 *
 * 定气定义：太阳视黄经每 15° 一气，立春锚 315°、春分 0°、夏至 90°、秋分 180°、冬至 270°。
 * 黄经取低精度级数（Meeus 低精度太阳位置公式，见 [Contract.apparentLongitudeDeg] KDoc），明示为
 * 近似，交节时刻容差 ±1 天；历书精度核对归数据代理另单，本件不引外部历表。
 *
 * 时区与换日：天文交节是 UTC 瞬间，本件按入参偏移分钟换算本地日标签；同一瞬间在不同偏移下可
 * 落不同本地日，结论以 [JieqiSnapshot.dayLabel] / [JieqiSnapshot.localDayDiffers] 区分。
 * 输入越界（偏移超 ±14h、吸附半径为负或非有限、时间戳超出可受理量程）一律落
 * [JieqiOutcome.InsufficientData]，禁 `null` 兜底、禁静默择一、禁抛运行时异常。
 */
interface JieqiSolverContract {

    /**
     * 节气盘吸附请求（不可变）。
     *
     * @param enabled 是否启用松手吸附；关闭时连续角度原样返回，不向刻度靠拢。
     * @param radiusDeg 吸附半径（度）；0 = 仅恰在刻度上才吸附；大于半格 7.5° 时最近刻度必落入
     *   半径，等价于「始终吸附最近刻度」。负值 / 非有限值由闸门拒绝。
     */
    data class SnapRequest(
        val enabled: Boolean,
        val radiusDeg: Double,
    )

    /**
     * 单节气条目（不可变）。
     *
     * @param index 节气序位 0..23；0 = 立春，按黄经顺行。
     * @param name 节气名（如「春分」）；查询与回源以此为键。
     * @param anchorLongitudeDeg 锚定太阳视黄经（度）；立春 315、其后每气 +15 回绕。
     * @param houFirst 本期初候名（一期只载 24 初候，次末候归二期扩表）。
     * @param houKey 初候文案键；本件不内置候句文案，展示层按键取文案表。
     */
    data class TermEntry(
        val index: Int,
        val name: String,
        val anchorLongitudeDeg: Double,
        val houFirst: String,
        val houKey: String,
    )

    /**
     * 求解成功快照（不可变标量集；不持有可变列表，供帧状态直接消费）。
     *
     * @param termIndex 所处节气序位 0..23。
     * @param termName 所处节气名。
     * @param anchorLongitudeDeg 所处节气锚黄经。
     * @param startUtcMillis 本节气交接时刻（UTC 毫秒，低精度近似）。
     * @param nextUtcMillis 下一节气交接时刻（UTC 毫秒，低精度近似）。
     * @param progress01 节气内进度 [0, 1]；0 = 刚交节，趋近 1 = 临近下一交节。
     * @param dialDeg 节气盘连续角度 [0, 360)；随黄经连续推进，不跳档。
     * @param snapped 是否吸附到最近节气刻度。
     * @param snappedDeg 吸附后角度；未吸附时回落到 [dialDeg] 连续值。
     * @param houFirst 当期初候名。
     * @param houKey 初候文案键。
     * @param zoneOffsetMinutes 实际生效的时区偏移（分钟）；换日关闭时按 UTC 计日。
     * @param dayLabel 生效口径下的本地日标签 `yyyy-MM-dd`。
     * @param localDayDiffers 本地日标签是否与 UTC 日不同（跨日界可区分结论）。
     */
    data class JieqiSnapshot(
        val termIndex: Int,
        val termName: String,
        val anchorLongitudeDeg: Double,
        val startUtcMillis: Long,
        val nextUtcMillis: Long,
        val progress01: Double,
        val dialDeg: Double,
        val snapped: Boolean,
        val snappedDeg: Double,
        val houFirst: String,
        val houKey: String,
        val zoneOffsetMinutes: Int,
        val dayLabel: String,
        val localDayDiffers: Boolean,
    )

    /**
     * 两态封闭结论：常态求解 / 数据不足或非法入参，互斥，禁 null 兜底。
     * 分支优先级：入参硬伤先于一切计算；可受理才落 [Resolved]。
     */
    sealed interface JieqiOutcome {

        /** 常态求解成功：节气、交接时刻、进度、角度与初候均已确定。 */
        data class Resolved(val snapshot: JieqiSnapshot) : JieqiOutcome

        /**
         * 数据不足 / 不可受理：时间戳越量程、偏移越界、半径非法或非有限；
         * [reason] 带回中文理由，不就近截断、不落默认节气。
         */
        data class InsufficientData(val reason: String) : JieqiOutcome
    }

    /** 判定规则与定气口径集中处（纯函数，阈值 / 系数单一来源，供单测逐例核对）。 */
    object Contract {

        /** 节气总数：二十四节气，每气黄经 15°。 */
        const val TERM_COUNT: Int = 24

        /** 相邻节气锚黄经间隔（度）。 */
        const val GRID_DEG: Double = 15.0

        /** 半格角度（度）：吸附半径超过此值时最近刻度必落入半径。 */
        const val HALF_GRID_DEG: Double = 7.5

        /** 一昼夜毫秒数；日内换算与进度分母共用此值。 */
        const val DAY_MS: Double = 86_400_000.0

        /** 年长（回归年，天）；交节回卷与方向安全步长用。 */
        const val YEAR_DAYS: Double = 365.2422

        /** 太阳平黄经日均行度（度 / 天）；交节反解的粗估步长用。 */
        const val MOTION_DEG_PER_DAY: Double = 360.0 / YEAR_DAYS

        /** 可受理时区偏移下界（分钟）：UTC-14，越界显式拒绝。 */
        const val MIN_OFFSET_MINUTES: Int = -14 * 60

        /** 可受理时区偏移上界（分钟）：UTC+14，越界显式拒绝。 */
        const val MAX_OFFSET_MINUTES: Int = 14 * 60

        /**
         * 可受理时间戳下界（毫秒）：约公元前 8000 年；超出量程 Double 儒略日精度不足以保秒级，
         * 显式拒绝而不是给出不可信结论。兜底取值理由见报告 §公式与误差表。
         */
        const val MIN_EPOCH_MILLIS: Long = -252_455_376_000_000L

        /** 可受理时间戳上界（毫秒）：约公元 8000 年；理由同 [MIN_EPOCH_MILLIS]。 */
        const val MAX_EPOCH_MILLIS: Long = 252_455_376_000_000L

        /** 交节时刻容差（天）：低精度级数对历书的标称误差带，单测按此口径断言。 */
        const val TOLERANCE_DAYS: Double = 1.0

        /** J2000.0 儒略日（2000-01-01 12:00 UTC）；级数时间变量 T 的起算点。 */
        private const val J2000_JD: Double = 2451545.0

        /** 1970-01-01 00:00 UTC 对应的儒略日；毫秒戳与儒略日换算用。 */
        private const val JD_EPOCH: Double = 2440587.5

        /** 立春锚黄经；其余节气锚角由 [315 + 15·i] 回绕得到。 */
        private const val LICHUN_LONGITUDE: Double = 315.0

        /**
         * 二十四节气固定表（序位 / 名 / 锚黄经 / 初候 / 文案键）。
         *
         * 出处：太阳黄经定气定义（每 15° 一气，立春 315° 起）；初候名对照既有物候表
         * [SolarTermPhenologyContract.Contract.PHENOLOGY] 各节气候次 1 条目（一期 24 初候，
         * 切片-27 §三 冲突 10）。候句释义、农事条目不进本件，展示层按 [houKey] 取文案表。
         */
        val TERMS: List<TermEntry> = listOf(
            TermEntry(0, "立春", 315.0, "东风解冻", "chronicle.jieqi.hou.first.00"),
            TermEntry(1, "雨水", 330.0, "獭祭鱼", "chronicle.jieqi.hou.first.01"),
            TermEntry(2, "惊蛰", 345.0, "桃始华", "chronicle.jieqi.hou.first.02"),
            TermEntry(3, "春分", 0.0, "玄鸟至", "chronicle.jieqi.hou.first.03"),
            TermEntry(4, "清明", 15.0, "桐始华", "chronicle.jieqi.hou.first.04"),
            TermEntry(5, "谷雨", 30.0, "萍始生", "chronicle.jieqi.hou.first.05"),
            TermEntry(6, "立夏", 45.0, "蝼蝈鸣", "chronicle.jieqi.hou.first.06"),
            TermEntry(7, "小满", 60.0, "苦菜秀", "chronicle.jieqi.hou.first.07"),
            TermEntry(8, "芒种", 75.0, "螳螂生", "chronicle.jieqi.hou.first.08"),
            TermEntry(9, "夏至", 90.0, "鹿角解", "chronicle.jieqi.hou.first.09"),
            TermEntry(10, "小暑", 105.0, "温风至", "chronicle.jieqi.hou.first.10"),
            TermEntry(11, "大暑", 120.0, "腐草为萤", "chronicle.jieqi.hou.first.11"),
            TermEntry(12, "立秋", 135.0, "凉风至", "chronicle.jieqi.hou.first.12"),
            TermEntry(13, "处暑", 150.0, "鹰乃祭鸟", "chronicle.jieqi.hou.first.13"),
            TermEntry(14, "白露", 165.0, "鸿雁来", "chronicle.jieqi.hou.first.14"),
            TermEntry(15, "秋分", 180.0, "雷始收声", "chronicle.jieqi.hou.first.15"),
            TermEntry(16, "寒露", 195.0, "鸿雁来宾", "chronicle.jieqi.hou.first.16"),
            TermEntry(17, "霜降", 210.0, "豺乃祭兽", "chronicle.jieqi.hou.first.17"),
            TermEntry(18, "立冬", 225.0, "水始冰", "chronicle.jieqi.hou.first.18"),
            TermEntry(19, "小雪", 240.0, "虹藏不见", "chronicle.jieqi.hou.first.19"),
            TermEntry(20, "大雪", 255.0, "鹖鴠不鸣", "chronicle.jieqi.hou.first.20"),
            TermEntry(21, "冬至", 270.0, "蚯蚓结", "chronicle.jieqi.hou.first.21"),
            TermEntry(22, "小寒", 285.0, "雁北乡", "chronicle.jieqi.hou.first.22"),
            TermEntry(23, "大寒", 300.0, "鸡始乳", "chronicle.jieqi.hou.first.23"),
        )

        /**
         * 求解入口：UTC 毫秒戳 + 时区偏移 + 换日口径 + 吸附请求 → 两态结论。
         * 本函数纯：不读时钟、不读定位、不抛异常、不做网络读取；同输入恒同输出。
         *
         * @param utcMillis 物理瞬间（UTC 毫秒）；须落 [MIN_EPOCH_MILLIS, MAX_EPOCH_MILLIS]。
         * @param zoneOffsetMinutes 时区偏移分钟（如东八区 = 480）；须落 ±14·60 内。
         * @param followLocalDay 是否按本地日换日；false 时日标签按 UTC 日界。
         * @param snap 节气盘吸附请求；关闭时角度连续不吸附。
         */
        fun solve(
            utcMillis: Long,
            zoneOffsetMinutes: Int,
            followLocalDay: Boolean,
            snap: SnapRequest,
        ): JieqiOutcome {
            // 闸门①：时间戳越量程；不夹取到边界，不落默认节气。
            if (utcMillis < MIN_EPOCH_MILLIS || utcMillis > MAX_EPOCH_MILLIS) {
                return JieqiOutcome.InsufficientData(
                    "时间戳越量程：$utcMillis 不在可受理区间 " +
                        "[$MIN_EPOCH_MILLIS, $MAX_EPOCH_MILLIS]，不臆断节气归属",
                )
            }
            // 闸门②：时区偏移越界（±14h 之外）；偏移是本地日标签口径，不参与天文黄经计算。
            if (zoneOffsetMinutes < MIN_OFFSET_MINUTES || zoneOffsetMinutes > MAX_OFFSET_MINUTES) {
                return JieqiOutcome.InsufficientData(
                    "时区偏移越界：$zoneOffsetMinutes 分钟，须落 " +
                        "[$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES]（±14h）",
                )
            }
            // 闸门③：吸附半径非法；NaN / 无穷 / 负值不进距离比较。
            if (!snap.radiusDeg.isFinite() || snap.radiusDeg < 0.0) {
                return JieqiOutcome.InsufficientData(
                    "吸附半径非法：${snap.radiusDeg} 度，须为非负有限值",
                )
            }

            val jd = julianDay(utcMillis)
            val longitude = apparentLongitudeDeg(jd)
            val termIndex = termIndexAt(longitude)
            val current = TERMS[termIndex]
            val next = TERMS[(termIndex + 1) % TERM_COUNT]

            val startMillis = crossingMillis(current.anchorLongitudeDeg, utcMillis, past = true)
            val nextMillis = crossingMillis(next.anchorLongitudeDeg, utcMillis, past = false)
            val progress = progressBetween(startMillis, nextMillis, utcMillis)

            val effectiveOffset = if (followLocalDay) zoneOffsetMinutes else 0
            val dayLabel = dayLabelOf(utcMillis, effectiveOffset)
            val utcDayLabel = dayLabelOf(utcMillis, 0)
            val snapped = snapResolution(longitude, snap)

            val snapshot = JieqiSnapshot(
                termIndex = termIndex,
                termName = current.name,
                anchorLongitudeDeg = current.anchorLongitudeDeg,
                startUtcMillis = startMillis,
                nextUtcMillis = nextMillis,
                progress01 = progress,
                dialDeg = longitude,
                snapped = snapped.first,
                snappedDeg = snapped.second,
                houFirst = current.houFirst,
                houKey = current.houKey,
                zoneOffsetMinutes = effectiveOffset,
                dayLabel = dayLabel,
                localDayDiffers = dayLabel != utcDayLabel,
            )
            return JieqiOutcome.Resolved(snapshot)
        }

        /**
         * 由黄经定节气序位：以立春 315° 为零点顺行，每 15° 一气；回绕到 [0, 24)。
         */
        fun termIndexAt(longitudeDeg: Double): Int {
            val theta = normDeg(longitudeDeg - LICHUN_LONGITUDE)
            val raw = floor(theta / GRID_DEG).toInt()
            return raw.coerceIn(0, TERM_COUNT - 1)
        }

        /**
         * 低精度太阳视黄经级数（度，归一到 [0, 360)）。
         *
         * 公式口径（Meeus《Astronomical Algorithms》低精度太阳位置，本仓只取黄经分量）：
         * 平黄经 L0 = 280.46646 + 36000.76983·T + 0.0003032·T²；
         * 平近点角 M = 357.52911 + 35999.05029·T − 0.0001537·T²；
         * 中心差 C = (1.914602 − 0.004817·T − 0.000014·T²)·sin M
         *   + (0.019993 − 0.000101·T)·sin 2M + 0.000289·sin 3M；
         * 视黄经 λ = L0 + C − 0.00569（章动 / 光行差常数项近似）。
         * T 为 J2000 起算儒略世纪数。误差量级与参考交节预演见报告 §公式与误差表。
         */
        fun apparentLongitudeDeg(jd: Double): Double {
            val t = (jd - J2000_JD) / 36525.0
            val meanLong = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
            val mRad = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) * PI / 180.0
            val center = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
                (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
                0.000289 * sin(3.0 * mRad)
            return normDeg(meanLong + center - 0.00569)
        }

        /** 平黄经（度，未加中心差）；交节反解粗估步长用。 */
        private fun meanLongitudeDeg(jd: Double): Double {
            val t = (jd - J2000_JD) / 36525.0
            return normDeg(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        }

        /** 毫秒戳 → 儒略日；1970-01-01 00:00 UTC = JD 2440587.5。 */
        private fun julianDay(utcMillis: Long): Double = utcMillis / DAY_MS + JD_EPOCH

        /**
         * 反解某锚黄经的交接时刻：[past] = true 取不晚于参考时刻的最近一次，false 取之后最近一次。
         * 粗估按平黄经日行度迈步，再以视黄经残差牛顿修正 6 轮；方向安全步长兜底跨回卷年。
         */
        private fun crossingMillis(targetDeg: Double, refMillis: Long, past: Boolean): Long {
            val jd0 = julianDay(refMillis)
            val mean0 = meanLongitudeDeg(jd0)
            var diff = wrap180(targetDeg - mean0)
            if (past && diff > 0.0) diff -= 360.0
            if (!past && diff < 0.0) diff += 360.0
            var jd = jd0 + diff / MOTION_DEG_PER_DAY
            repeat(6) {
                val residual = wrap180(targetDeg - apparentLongitudeDeg(jd))
                jd += residual / MOTION_DEG_PER_DAY
            }
            var millis = ((jd - JD_EPOCH) * DAY_MS).toLong()
            val yearMs = (YEAR_DAYS * DAY_MS).toLong()
            // 年份回绕双向守卫：过去交点落到晚于参考点一天内、未来交点落到早于参考点一天内，
            // 均说明牛顿步长跨回卷年；对称地按一整年回拨 / 补回，避免进度区间倒挂。
            if (past && millis > refMillis + DAY_MS.toLong()) millis -= yearMs
            if (past && millis < refMillis - yearMs) millis += yearMs
            if (!past && millis < refMillis - DAY_MS.toLong()) millis += yearMs
            if (!past && millis > refMillis + yearMs) millis -= yearMs
            return millis
        }

        /** 节气内进度：交节瞬间为 0，临近下一交节趋近 1；跨度非正压回 0，不除零。 */
        private fun progressBetween(startMillis: Long, nextMillis: Long, nowMillis: Long): Double {
            val span = nextMillis - startMillis
            if (span <= 0L) return 0.0
            val raw = (nowMillis - startMillis).toDouble() / span.toDouble()
            return raw.coerceIn(0.0, 1.0)
        }

        /**
         * 吸附求解：关闭吸附直接回落连续角；开启时取最近节气刻度，距离 ≤ 半径判吸附成功。
         * @return Pair(是否吸附, 最终角度)。
         */
        private fun snapResolution(dialDeg: Double, snap: SnapRequest): Pair<Boolean, Double> {
            if (!snap.enabled) return false to dialDeg
            var bestIndex = 0
            var bestDistance = Double.MAX_VALUE
            for (entry in TERMS) {
                val distance = abs(wrap180(dialDeg - entry.anchorLongitudeDeg))
                if (distance < bestDistance) {
                    bestDistance = distance
                    bestIndex = entry.index
                }
            }
            if (bestDistance <= snap.radiusDeg) return true to TERMS[bestIndex].anchorLongitudeDeg
            return false to dialDeg
        }

        /** 本地日标签：毫秒戳按偏移折到本地午夜日，纯算术 civil 换算，格式 yyyy-MM-dd。 */
        private fun dayLabelOf(utcMillis: Long, offsetMinutes: Int): String {
            val localMillis = utcMillis + offsetMinutes * 60_000L
            val epochDay = Math.floorDiv(localMillis, 86_400_000L)
            val civil = civilFromEpochDay(epochDay)
            return "%04d-%02d-%02d".format(civil[0], civil[1], civil[2])
        }

        /**
         * 纪元日 → (年, 月, 日)；Hinnant 纯算术 civil 算法，不引日期库。
         * 入参为 floorDiv 后的整日序号，可负（公元前回卷段同样适用）。
         */
        private fun civilFromEpochDay(epochDay: Long): LongArray {
            val z = epochDay + 719468L
            val era = floor((if (z >= 0) z else z - 146096L).toDouble() / 146097.0).toLong()
            val dayOfEra = z - era * 146097L
            val yearOfEra = floor(
                (dayOfEra - dayOfEra / 1460L + dayOfEra / 36524L - dayOfEra / 146096L)
                    .toDouble() / 365.0,
            ).toLong()
            val year = yearOfEra + era * 400L
            val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
            val monthPrime = floor((5 * dayOfYear + 2) / 153.0).toLong()
            val day = dayOfYear - (153 * monthPrime + 2) / 5 + 1L
            val month = if (monthPrime < 10L) monthPrime + 3L else monthPrime - 9L
            val civilYear = if (month <= 2L) year + 1L else year
            return longArrayOf(civilYear, month, day)
        }

        /** 角度归一到 [0, 360)。 */
        private fun normDeg(deg: Double): Double {
            val wrapped = deg % 360.0
            return if (wrapped < 0.0) wrapped + 360.0 else wrapped
        }

        /** 角度差归一到 [-180, 180)；跨 0° 与跨 360° 视为同一条最短弧。 */
        private fun wrap180(deg: Double): Double {
            val wrapped = normDeg(deg + 180.0)
            return wrapped - 180.0
        }
    }
}

/**
 * 节气定气求解纯函数门面（归功能侧）：规则收口在 [JieqiSolverContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。写法口径同 chronicle 既有门面：全限定嵌套类型。
 */
object JieqiSolver : JieqiSolverContract {

    /** 求解门面：委托 [JieqiSolverContract.Contract.solve]，纯函数无附加状态。 */
    fun solve(
        utcMillis: Long,
        zoneOffsetMinutes: Int,
        followLocalDay: Boolean,
        snap: JieqiSolverContract.SnapRequest,
    ): JieqiSolverContract.JieqiOutcome =
        JieqiSolverContract.Contract.solve(utcMillis, zoneOffsetMinutes, followLocalDay, snap)
}
