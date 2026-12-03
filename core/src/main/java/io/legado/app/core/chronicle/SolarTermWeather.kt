package io.legado.app.core.chronicle

import kotlin.math.max
import kotlin.math.min

/**
 * 二十四节气与书中气象联动契约（功能侧冻结项，纯 JVM，不联网、不读真实天气、不读系统时钟）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W65 夜读调光（`core/.../render/NightShadeContract.kt`）：W65 管「一日之内」的时刻曲线——
 *   日出 / 日落分钟数驱动色温、亮度、暖色蒙层、蓝光削减；本层管「一年之内」的节气与正文词驱动
 *   场景氛围——雾 / 雨 / 雪 / 风 / 霾五态强度、云量、天光色温偏移、粒子上限、节气冷暖指数。
 *   两层都只接收调用方注入的日期与本地分钟，core 自己不判钟点、不读平台状态；两层参数在视觉层
 *   的叠加顺序与绘制归另单，本层不做渲染、不持有画布状态。
 * - 对 W75 年表（[ChronicleTableContract]）：W75 管历史事件的年号 / 干支 / 史实纪年换算；
 *   本层不做纪年换算，只取调用方注入的公历公元日期查节气与节气内进度，不回推年号、不排年表。
 * - 粒子与天光绘制、真实天气接入另单：本契约只输出不可变参数集与 sealed 结论。
 *
 * ## 口径与边界
 *
 * 节气表为内置常量（近似公历日期，依据见 [Contract.SOLAR_TERMS] KDoc），不引外部历书、不联网。
 * 日期非法、节气表缺失、粒子上限为负、覆盖词未登记、过渡窗超半径、时刻越界、非有限输入，一律落到
 * [WeatherOutcome.InsufficientData]，禁 `null` 兜底、禁静默取默认氛围、禁抛运行时异常。
 */
interface SolarTermWeatherContract {

    /**
     * 场景气象五态 + 晴态；晴态是无显著降水 / 浮尘的中性档，其余五态各有基线参数行。
     * 〔为什么单列 CLEAR〕节气基线里春分 / 立夏 / 夏至等取晴态，覆盖词表不回写晴态，避免把「无天气词」误判成覆盖。
     */
    enum class WeatherKind {
        /** 雾：低能见度、近地浮气，粒子轻缓、云量偏柔。 */
        FOG,

        /** 雨：液态降水，云量高、粒子密集下落。 */
        RAIN,

        /** 雪：固态降水，粒子缓降、色温偏冷白。 */
        SNOW,

        /** 风：气流扰动，粒子横向漂移、云量偏薄。 */
        WIND,

        /** 霾：浮尘颗粒，能见度下降、天光偏浊黄。 */
        HAZE,

        /** 晴：无显著气象现象的中性基线档。 */
        CLEAR,
    }

    /**
     * 求解后的场景氛围参数集（全部为可调系数，视觉层按自身管线解释单位；本层不渲染）。
     *
     * @param kind 气象态；基线由节气推出，正文词覆盖时由覆盖表改写。
     * @param intensity 该气象态强度，闭区间 [0, 1]；0 = 无此现象。
     * @param cloudCover 云量，闭区间 [0, 1]；1 = 满天云。
     * @param colorTempShiftK 天光色温相对基线的偏移量（开尔文）；正值偏冷蓝，负值偏暖黄。
     * @param particleCap 粒子数量上限（非负整数）；视觉层按此上限分配粒子池，本层不生成粒子。
     * @param warmthIndex 节气冷暖指数，闭区间 [-1, 1]；-1 为最冷（冬至），1 为最热（夏至）。
     * @param daylight 当日日照亮度剖面，闭区间 [0, 1]；由注入时刻推出，与气象态正交。
     */
    data class Climate(
        val kind: WeatherKind,
        val intensity: Double,
        val cloudCover: Double,
        val colorTempShiftK: Double,
        val particleCap: Int,
        val warmthIndex: Double,
        val daylight: Double,
    )

    /**
     * 内置节气表条目（不可变）。
     *
     * @param label 节气名（如「立春」）；覆盖与回源以此为键。
     * @param month 近似公历月（1–12）。
     * @param day 近似公历日（1–31）；本表为定性氛围档，不做历书交节时刻推算。
     * @param kind 该节气基线气象态。
     * @param warmth 节气冷暖指数 [-1, 1]；冬至 -1、夏至 1，其余按四季位次排布。
     * @param intensity 基线强度 [0, 1]。
     * @param cloudCover 基线云量 [0, 1]。
     * @param shiftK 基线色温偏移（开尔文）。
     * @param particleCap 基线粒子上限（非负整数）。
     */
    data class TermEntry(
        val label: String,
        val month: Int,
        val day: Int,
        val kind: WeatherKind,
        val warmth: Double,
        val intensity: Double,
        val cloudCover: Double,
        val shiftK: Double,
        val particleCap: Int,
    )

    /**
     * 节气定位快照：所处节气、节气内进度与已过天数。
     *
     * @param label 所处节气名。
     * @param progress01 节气内进度，闭区间 [0, 1]；0 = 交节当日，1 = 交节次日之前。
     * @param daysElapsed 自该节气交节日起已过的天数（含交节当日为 0）。
     */
    data class TermSnapshot(
        val label: String,
        val progress01: Double,
        val daysElapsed: Int,
    )

    /**
     * 正文 / 显式覆盖词条目（不可变）。
     *
     * @param kind 命中后改写的气象态。
     * @param intensity 覆盖强度 [0, 1]。
     * @param cloudCover 覆盖云量 [0, 1]。
     * @param shiftK 覆盖色温偏移（开尔文）。
     * @param particleCap 覆盖粒子上限（非负整数）。
     * @param note 覆盖来源一句中文（气象词 / 节气词），回源用。
     */
    data class WordOverride(
        val kind: WeatherKind,
        val intensity: Double,
        val cloudCover: Double,
        val shiftK: Double,
        val particleCap: Int,
        val note: String,
    )

    /**
     * 五态封闭结论：常态求解 / 正文词覆盖 / 跨节气过渡 / 数据不足，互斥，禁 null 兜底。
     * 分支优先级：数据不足先于覆盖，覆盖先于过渡，全部确定且不在过渡窗内才落 [Resolved]。
     */
    sealed interface WeatherOutcome {

        /**
         * 常态求解成功：参数由节气基线 + 注入时刻推出，未被正文词覆盖、未处过渡窗。
         *
         * @param climate 氛围参数集。
         * @param term 节气定位快照。
         */
        data class Resolved(
            val climate: Climate,
            val term: TermSnapshot,
        ) : WeatherOutcome

        /**
         * 正文词 / 显式词覆盖生效：气象态与气象相关参数取覆盖表，节气冷暖指数与日照剖面仍走基线。
         *
         * @param climate 覆盖后的氛围参数集。
         * @param source 命中词条或注入词原文，不得为空串。
         * @param reason 覆盖来源说明（如「正文气象词」「正文节气词」）。
         */
        data class Overridden(
            val climate: Climate,
            val source: String,
            val reason: String,
        ) : WeatherOutcome

        /**
         * 跨节气过渡：处于相邻两节气交界前后的过渡窗内，参数为前后两基线的缓动插值；
         * [from] 为前一节气快照，[to] 为后一节气快照，气象态按插值位次归属。
         */
        data class Transitioning(
            val climate: Climate,
            val from: TermSnapshot,
            val to: TermSnapshot,
        ) : WeatherOutcome

        /**
         * 数据不足 / 不可受理：日期非法、节气表缺失、粒子上限为负、覆盖词未登记、过渡窗超半径、
         * 时刻越界或输入含非有限值；[reason] 带回中文理由，不就近截断、不落默认氛围。
         */
        data class InsufficientData(val reason: String) : WeatherOutcome
    }

    /** 判定规则与节气口径集中处（纯函数，阈值 / 系数单一来源，供单测逐例核对）。 */
    object Contract {

        /** 一昼夜分钟数：本地时刻合法闭半开区间 [0, 1440)，越界显式拒绝。 */
        const val DAY_MINUTES: Double = 1440.0

        /** 默认过渡窗宽（天）：相邻节气交界前后各留此天数走缓动，避免氛围在交节日生硬跳变。 */
        const val DEFAULT_TRANSITION_DAYS: Double = 3.0

        /**
         * 过渡窗半径上限（天）：节气平均长度约 15.2 天，半窗不得越过 7 天，否则两节气基线
         * 会互相稀释到失去位次意义；超半径显式拒绝，不夹取。
         */
        const val MAX_TRANSITION_DAYS: Double = 7.0

        /** 粒子上限合法下界：小于 0 无粒子池意义，显式拒绝不夹取。 */
        const val MIN_PARTICLE_CAP: Int = 0

        /**
         * 内置二十四节气表。
         *
         * 依据：通行二十四节气近似公历日期（立春 2/4、雨水 2/19 …… 冬至 12/22），冷暖位次按
         * 天文常识排布——冬至最冷（-1.0）、夏至最热（1.0），其余按四季位次插值；气象态归属为
         * 按物候常识推演（雪归冬月、雨归春末夏初与白露、雾归立春 / 清明 / 霜降、风归惊蛰 / 芒种 /
         * 立秋、霾归小暑 / 大暑 / 立冬）。本表只服务定性氛围，不做交节时刻推算；真实历书交节时刻、
         * 节气精确到时分另单接入，本层不联网、不读外部历表文件。
         */
        val SOLAR_TERMS: List<TermEntry> = listOf(
            TermEntry("小寒", 1, 6, WeatherKind.SNOW, -0.85, 0.55, 0.70, -150.0, 120),
            TermEntry("大寒", 1, 20, WeatherKind.SNOW, -0.95, 0.65, 0.75, -160.0, 150),
            TermEntry("立春", 2, 4, WeatherKind.FOG, -0.45, 0.35, 0.45, -60.0, 60),
            TermEntry("雨水", 2, 19, WeatherKind.RAIN, -0.30, 0.45, 0.65, -40.0, 90),
            TermEntry("惊蛰", 3, 6, WeatherKind.WIND, -0.10, 0.40, 0.40, 0.0, 70),
            TermEntry("春分", 3, 21, WeatherKind.CLEAR, 0.10, 0.10, 0.30, 60.0, 30),
            TermEntry("清明", 4, 5, WeatherKind.FOG, 0.25, 0.30, 0.35, 40.0, 50),
            TermEntry("谷雨", 4, 20, WeatherKind.RAIN, 0.35, 0.50, 0.60, 30.0, 100),
            TermEntry("立夏", 5, 6, WeatherKind.CLEAR, 0.50, 0.10, 0.30, 80.0, 30),
            TermEntry("小满", 5, 21, WeatherKind.RAIN, 0.55, 0.40, 0.55, 60.0, 80),
            TermEntry("芒种", 6, 6, WeatherKind.WIND, 0.70, 0.35, 0.45, 100.0, 60),
            TermEntry("夏至", 6, 21, WeatherKind.CLEAR, 1.00, 0.05, 0.20, 150.0, 20),
            TermEntry("小暑", 7, 7, WeatherKind.HAZE, 0.85, 0.40, 0.50, 120.0, 50),
            TermEntry("大暑", 7, 23, WeatherKind.HAZE, 0.90, 0.50, 0.55, 110.0, 60),
            TermEntry("立秋", 8, 8, WeatherKind.WIND, 0.60, 0.30, 0.35, 70.0, 50),
            TermEntry("处暑", 8, 23, WeatherKind.CLEAR, 0.45, 0.10, 0.30, 50.0, 30),
            TermEntry("白露", 9, 8, WeatherKind.RAIN, 0.25, 0.35, 0.50, 0.0, 70),
            TermEntry("秋分", 9, 23, WeatherKind.CLEAR, 0.05, 0.10, 0.30, 40.0, 30),
            TermEntry("寒露", 10, 8, WeatherKind.HAZE, -0.15, 0.30, 0.40, -30.0, 40),
            TermEntry("霜降", 10, 23, WeatherKind.FOG, -0.35, 0.30, 0.45, -70.0, 50),
            TermEntry("立冬", 11, 7, WeatherKind.HAZE, -0.55, 0.35, 0.50, -90.0, 50),
            TermEntry("小雪", 11, 22, WeatherKind.SNOW, -0.70, 0.40, 0.60, -120.0, 100),
            TermEntry("大雪", 12, 7, WeatherKind.SNOW, -0.80, 0.50, 0.70, -140.0, 130),
            TermEntry("冬至", 12, 22, WeatherKind.SNOW, -1.00, 0.60, 0.75, -170.0, 140),
        )

        /**
         * 正文 / 显式覆盖词表：键为书中可能出现的气象词或节气词；未登记词不臆断归属，
         * 显式传入未登记词落 [WeatherOutcome.InsufficientData]。
         * 〔为什么词条单列〕基线参数属节气物候，覆盖参数属正文当即氛围，两套系数分表，改一处不串另一处。
         */
        val OVERRIDE_WORDS: Map<String, WordOverride> = mapOf(
            "雪" to WordOverride(WeatherKind.SNOW, 0.70, 0.70, -120.0, 110, "正文气象词「雪」"),
            "大雪" to WordOverride(WeatherKind.SNOW, 0.85, 0.80, -140.0, 150, "正文气象词「大雪」"),
            "小雪" to WordOverride(WeatherKind.SNOW, 0.50, 0.60, -100.0, 90, "正文气象词「小雪」"),
            "雨" to WordOverride(WeatherKind.RAIN, 0.60, 0.70, -30.0, 100, "正文气象词「雨」"),
            "细雨" to WordOverride(WeatherKind.RAIN, 0.35, 0.55, -10.0, 70, "正文气象词「细雨」"),
            "雾" to WordOverride(WeatherKind.FOG, 0.55, 0.50, -50.0, 70, "正文气象词「雾」"),
            "风" to WordOverride(WeatherKind.WIND, 0.45, 0.40, 20.0, 60, "正文气象词「风」"),
            "大风" to WordOverride(WeatherKind.WIND, 0.75, 0.45, 30.0, 90, "正文气象词「大风」"),
            "霾" to WordOverride(WeatherKind.HAZE, 0.55, 0.55, -60.0, 60, "正文气象词「霾」"),
            "大寒" to WordOverride(WeatherKind.SNOW, 0.70, 0.75, -160.0, 130, "正文节气词「大寒」"),
            "小寒" to WordOverride(WeatherKind.SNOW, 0.55, 0.70, -150.0, 110, "正文节气词「小寒」"),
            "霜降" to WordOverride(WeatherKind.FOG, 0.45, 0.50, -70.0, 60, "正文节气词「霜降」"),
            "白露" to WordOverride(WeatherKind.RAIN, 0.40, 0.55, 0.0, 80, "正文节气词「白露」"),
        )

        /**
         * 求解入口：公历日期 + 注入本地时刻 → 四态结论；校验顺序见 [WeatherOutcome] KDoc。
         * 本函数纯：不读时钟、不读天气、不抛异常、不做网络读取。
         *
         * @param year 公元年（须为正整数；仅用于二月闰日校验，不做纪年换算）。
         * @param month 公历月 [1, 12]。
         * @param day 公历日（须落在该月真实天数内）。
         * @param localMinute 本地时刻（自午夜起分钟数），闭半开区间 [0, 1440)。
         * @param bodyText 正文片段；null 或空白表示不做正文词扫描。
         * @param overrideWord 显式覆盖词；非空时必须在 [OVERRIDE_WORDS] 登记，未登记落数据不足。
         * @param transitionWindowDays 过渡窗宽（天）；默认 [DEFAULT_TRANSITION_DAYS]，不得超 [MAX_TRANSITION_DAYS]。
         * @param registry 节气表注入快照；默认 [SOLAR_TERMS]，空表落数据不足。
         */
        fun resolve(
            year: Int,
            month: Int,
            day: Int,
            localMinute: Double,
            bodyText: String? = null,
            overrideWord: String? = null,
            transitionWindowDays: Double = DEFAULT_TRANSITION_DAYS,
            registry: List<TermEntry> = SOLAR_TERMS,
        ): WeatherOutcome {
            // 闸门①：非有限输入（NaN / ±Infinity）不进剖面计算。
            if (!localMinute.isFinite() || !transitionWindowDays.isFinite()) {
                return WeatherOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity），无法求解节气气象",
                )
            }
            if (localMinute < 0.0 || localMinute >= DAY_MINUTES) {
                return WeatherOutcome.InsufficientData(
                    "时刻越界：本地时刻须落在 [0, 1440) 分钟，实得 $localMinute",
                )
            }
            if (!isValidDate(year, month, day)) {
                return WeatherOutcome.InsufficientData(
                    "日期非法：$year 年 $month 月 $day 日，不落默认节气、不臆断归属",
                )
            }
            if (registry.isEmpty()) {
                return WeatherOutcome.InsufficientData(
                    "节气表缺失：注入条目为空，无基线可求解氛围",
                )
            }
            val registryIssue = validateRegistry(registry)
            if (registryIssue != null) {
                return WeatherOutcome.InsufficientData(registryIssue)
            }
            if (transitionWindowDays < 0.0) {
                return WeatherOutcome.InsufficientData(
                    "过渡窗为负：$transitionWindowDays 天，窗宽不得小于 0",
                )
            }
            if (transitionWindowDays > MAX_TRANSITION_DAYS) {
                return WeatherOutcome.InsufficientData(
                    "过渡窗超半径：$transitionWindowDays 天 > 上限 $MAX_TRANSITION_DAYS 天，" +
                        "两节气基线会互相稀释，拒绝求解",
                )
            }

            val sorted = registry.sortedWith(compareBy({ it.month }, { it.day }))
            val snapshot = locateTerm(year, month, day, sorted)
                ?: return WeatherOutcome.InsufficientData(
                    "节气表内月份 / 日期排布不成环，无法定位所处节气",
                )
            val nextEntry = nextEntryOf(snapshot.index, sorted)
            val daylight = daylightAt(localMinute)
            val minuteShift = minuteTemperatureShift(localMinute)

            // 闸门②：显式覆盖词未登记即拒绝；登记则覆盖气象相关参数，冷暖与日照仍走基线。
            if (overrideWord != null) {
                val entry = OVERRIDE_WORDS[overrideWord]
                    ?: return WeatherOutcome.InsufficientData(
                        "覆盖词「$overrideWord」未登记，不臆断其气象归属",
                    )
                val base = baselineClimate(sorted[snapshot.index], daylight, minuteShift)
                val overridden = base.copy(
                    kind = entry.kind,
                    intensity = entry.intensity,
                    cloudCover = entry.cloudCover,
                    colorTempShiftK = entry.shiftK,
                    particleCap = entry.particleCap,
                )
                return WeatherOutcome.Overridden(
                    climate = overridden,
                    source = overrideWord,
                    reason = entry.note,
                )
            }

            // 闸门③：正文词扫描，取阅读序首个登记词；未登记的普通字词不覆盖、不报错。
            val bodyHit = matchBodyWord(bodyText)
            if (bodyHit != null) {
                val (word, entry) = bodyHit
                val base = baselineClimate(sorted[snapshot.index], daylight, minuteShift)
                val overridden = base.copy(
                    kind = entry.kind,
                    intensity = entry.intensity,
                    cloudCover = entry.cloudCover,
                    colorTempShiftK = entry.shiftK,
                    particleCap = entry.particleCap,
                )
                return WeatherOutcome.Overridden(
                    climate = overridden,
                    source = word,
                    reason = entry.note,
                )
            }

            // 闸门④：过渡窗前后各留半窗——交节前半窗（距下一节气 ≤ 窗宽）由当前缓动到下一；
            // 交节后半窗（交节次日起 ≤ 窗宽）由上一缓动到当前；窗外落常态求解。
            val prevIndex = (snapshot.index - 1 + sorted.size) % sorted.size
            val prevEntry = sorted[prevIndex]
            val inPostWindow = snapshot.snapshot.daysElapsed >= 1 &&
                snapshot.snapshot.daysElapsed.toDouble() <= transitionWindowDays
            val inPreWindow = snapshot.daysToNext <= transitionWindowDays
            if (inPostWindow || inPreWindow) {
                val fromEntry = if (inPostWindow) prevEntry else sorted[snapshot.index]
                val toEntry = if (inPostWindow) sorted[snapshot.index] else nextEntry
                val fromSnapshot = if (inPostWindow) {
                    TermSnapshot(prevEntry.label, 1.0, 0)
                } else {
                    snapshot.snapshot
                }
                val toSnapshot = if (inPostWindow) {
                    snapshot.snapshot
                } else {
                    TermSnapshot(nextEntry.label, 0.0, 0)
                }
                val t = if (inPostWindow) {
                    snapshot.snapshot.daysElapsed.toDouble() / transitionWindowDays
                } else {
                    1.0 - snapshot.daysToNext.toDouble() / transitionWindowDays
                }
                val eased = smoothstep(coerceUnit(t))
                val fromClimate = baselineClimate(fromEntry, daylight, minuteShift)
                val toClimate = baselineClimate(toEntry, daylight, minuteShift)
                return WeatherOutcome.Transitioning(
                    climate = blend(fromClimate, toClimate, eased),
                    from = fromSnapshot,
                    to = toSnapshot,
                )
            }

            val climate = baselineClimate(sorted[snapshot.index], daylight, minuteShift)
            return WeatherOutcome.Resolved(climate = climate, term = snapshot.snapshot)
        }

        /** 节气定位结果中间件：快照 + 在排序表中的下标 + 距下一节气天数。 */
        private data class Located(
            val index: Int,
            val snapshot: TermSnapshot,
            val daysToNext: Int,
        )

        /**
         * 定位公历日期所处节气：取日历序不晚于当日的最后一条；年末（大雪 / 冬至后）回卷到年初条目。
         * 进度 = 距交节日天数 / 距下一节气天数；两交节日同日时进度压回 0，不除零。
         */
        private fun locateTerm(year: Int, month: Int, day: Int, sorted: List<TermEntry>): Located? {
            var cursor = -1
            for (index in sorted.indices) {
                val entry = sorted[index]
                if (entry.month < month || (entry.month == month && entry.day <= day)) {
                    cursor = index
                }
            }
            if (cursor < 0) cursor = sorted.lastIndex // 早于立春：归属上一年末节气，跨年回卷。

            val current = sorted[cursor]
            val nextIndex = (cursor + 1) % sorted.size
            val next = sorted[nextIndex]
            val currentDays = dayOfYear(year, current.month, current.day)
            val targetDays = dayOfYear(year, month, day)
            var elapsed = targetDays - currentDays
            if (elapsed < 0) elapsed += daysInYear(year) // 回卷段：当前节气属上一公历年。
            val nextDays = dayOfYear(year, next.month, next.day)
            var span = nextDays - currentDays
            if (span <= 0) span += daysInYear(year)
            val progress = coerceUnit(elapsed.toDouble() / max(span.toDouble(), 1e-9))
            return Located(
                index = cursor,
                snapshot = TermSnapshot(
                    label = current.label,
                    progress01 = progress,
                    daysElapsed = elapsed,
                ),
                daysToNext = span - elapsed,
            )
        }

        /** 取后一条目；表长为 1 时回指自身（过渡插值退化为同基线，不报错）。 */
        private fun nextEntryOf(index: Int, sorted: List<TermEntry>): TermEntry =
            sorted[(index + 1) % sorted.size]

        /** 基线气候：条目系数 + 当日日照剖面与时刻色温修正；粒子上限沿用条目值。 */
        private fun baselineClimate(
            entry: TermEntry,
            daylight: Double,
            minuteShift: Double,
        ): Climate = Climate(
            kind = entry.kind,
            intensity = coerceUnit(entry.intensity),
            cloudCover = coerceUnit(entry.cloudCover),
            colorTempShiftK = entry.shiftK + minuteShift,
            particleCap = entry.particleCap,
            warmthIndex = entry.warmth,
            daylight = daylight,
        )

        /** 相邻基线缓动插值：标量线性、气象态按插值位次归属；t 已归一化。 */
        private fun blend(a: Climate, b: Climate, t: Double): Climate = Climate(
            kind = if (t < 0.5) a.kind else b.kind,
            intensity = lerp(a.intensity, b.intensity, t),
            cloudCover = lerp(a.cloudCover, b.cloudCover, t),
            colorTempShiftK = lerp(a.colorTempShiftK, b.colorTempShiftK, t),
            particleCap = (a.particleCap + (b.particleCap - a.particleCap) * t).toInt(),
            warmthIndex = lerp(a.warmthIndex, b.warmthIndex, t),
            daylight = lerp(a.daylight, b.daylight, t),
        )

        /** 日照亮度剖面：夜间低谷、清晨爬升、正午高位、黄昏回落；与 W65 时刻曲线正交不互相替换。 */
        private fun daylightAt(localMinute: Double): Double {
            val hour = localMinute / 60.0
            return when {
                hour < 5.0 -> 0.05
                hour < 9.0 -> lerp(0.05, 0.90, (hour - 5.0) / 4.0)
                hour < 16.0 -> 0.95
                hour < 19.0 -> lerp(0.95, 0.10, (hour - 16.0) / 3.0)
                else -> 0.05
            }
        }

        /** 时刻色温修正：白天偏冷、晨昏偏暖；叠加在节气基线偏移之上，不覆盖基线档位。 */
        private fun minuteTemperatureShift(localMinute: Double): Double {
            val daylight = daylightAt(localMinute)
            return daylight * 120.0 - (1.0 - daylight) * 60.0
        }

        /** 正文扫描：按词条长度降序先匹配「大雪 / 小雪 / 细雨 / 大风」等长词，避免被单字前缀截走。 */
        private fun matchBodyWord(bodyText: String?): Pair<String, WordOverride>? {
            if (bodyText == null || bodyText.isBlank()) return null
            val ordered = OVERRIDE_WORDS.entries.sortedByDescending { it.key.length }
            for (entry in ordered) {
                if (bodyText.contains(entry.key)) {
                    return entry.key to entry.value
                }
            }
            return null
        }

        /** 节气表逐条闸门：日期合法、系数落区间、粒子上限非负；返回中文理由即硬伤。 */
        private fun validateRegistry(registry: List<TermEntry>): String? {
            for (entry in registry) {
                if (entry.label.isBlank()) return "存在节气名空白的条目，氛围无法回源定位"
                if (entry.month !in 1..12 || entry.day !in 1..31) {
                    return "节气「${entry.label}」日期非法：${entry.month} 月 ${entry.day} 日"
                }
                if (entry.particleCap < MIN_PARTICLE_CAP) {
                    return "节气「${entry.label}」粒子上限为负：${entry.particleCap}，粒子池无意义"
                }
                if (!entry.warmth.isFinite() || !entry.intensity.isFinite() ||
                    !entry.cloudCover.isFinite() || !entry.shiftK.isFinite()
                ) {
                    return "节气「${entry.label}」系数含非有限值（NaN / ±Infinity）"
                }
                if (entry.warmth < -1.0 || entry.warmth > 1.0) {
                    return "节气「${entry.label}」冷暖指数越界 [-1, 1]：${entry.warmth}"
                }
                if (entry.intensity < 0.0 || entry.intensity > 1.0 ||
                    entry.cloudCover < 0.0 || entry.cloudCover > 1.0
                ) {
                    return "节气「${entry.label}」强度 / 云量越界 [0, 1]"
                }
            }
            return null
        }

        /** 公历日期合法性：月 1–12、日落该月天数；年 ≤0 视为非法，本层不做公元前纪年。 */
        private fun isValidDate(year: Int, month: Int, day: Int): Boolean {
            if (year <= 0 || month !in 1..12) return false
            return day in 1..daysInMonth(year, month)
        }

        /** 每月天数；二月按公历闰年规则（四年一闰、百年不闰、四百年再闰）。 */
        private fun daysInMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }

        /** 公历年天数；回卷段跨年后用它补天数差。 */
        private fun daysInYear(year: Int): Int =
            if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 366 else 365

        /** 年内积日（1 月 1 日 = 1）；调用前月份已过合法性闸门。 */
        private fun dayOfYear(year: Int, month: Int, day: Int): Int {
            var total = day
            for (m in 1 until month) total += daysInMonth(year, m)
            return total
        }

        /** 线性插值；t 已归一化，返回值落在两端点之间。 */
        private fun lerp(from: Double, to: Double, t: Double): Double =
            from + (to - from) * t

        /** smoothstep 缓动：过渡段首尾导数为 0，避免交节日氛围速度突变，口径同 W65 缓动段。 */
        private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

        /** 单位区间夹取：[0, 1]，用于进度、强度、云量、日照剖面的越界压回。 */
        private fun coerceUnit(value: Double): Double = min(1.0, max(0.0, value))
    }
}

/**
 * 节气气象纯函数门面（归功能侧）：规则收口在 [SolarTermWeatherContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [SolarTermWeatherContract.WeatherOutcome]，不裸写嵌套类型。
 */
object SolarTermWeatherAdvisor : SolarTermWeatherContract {

    /** 求解门面：委托 [SolarTermWeatherContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        year: Int,
        month: Int,
        day: Int,
        localMinute: Double,
        bodyText: String? = null,
        overrideWord: String? = null,
        transitionWindowDays: Double = SolarTermWeatherContract.Contract.DEFAULT_TRANSITION_DAYS,
        registry: List<SolarTermWeatherContract.TermEntry> = SolarTermWeatherContract.Contract.SOLAR_TERMS,
    ): SolarTermWeatherContract.WeatherOutcome =
        SolarTermWeatherContract.Contract.resolve(
            year, month, day, localMinute, bodyText, overrideWord,
            transitionWindowDays, registry,
        )
}
