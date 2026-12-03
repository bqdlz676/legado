package io.legado.app.core.chronicle

/**
 * 政权并行纪年对照内核（纯 JVM，功能侧冻结项；不联网、不读外部年表文件）。
 *
 * ## 要解决的问题
 *
 * 同一公元年在多个并立政权下各有年号与年次：如公元 221 年既为曹魏黄初二年、
 * 又为蜀汉章武元年。本层给定公元年（可再加政权标识），返回该年在各政权下的纪年；
 * 跨越更替年的政权按起止年区间判断归属，仍处并立期的政权全部并列列出，不静默择一。
 * 同一年号被不同朝代复用（如「建元」先后为东晋、前秦使用）时按政权标识区分，
 * 不混为同一条目。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W75 年表（[ChronicleTableContract]）：W75 是**单朝**换算内核——年号 ↔ 公元年、
 *   干支正逆推、事件按主锚年成表、原著 / 史实冲突并列；它的年号表假设一条年号归属唯一
 *   正统，不处理同年多政权并立。本层只做「同年在多政权下各是什么纪年」的对照，不排事件行卷、
 *   不算干支、不做原著与史实年份冲突留痕；两套表互不读写，扩表时各自追加。
 * - 对 W84 节气（[SolarTermWeatherContract]）：W84 是天文 / 物候口径——公历日期查节气、
 *   节气内进度与氛围参数；它不做任何朝代纪年换算。本层不碰节气交节时刻、不输出气象参数。
 * - 年表 UI（并立政权行卷、政权筛选跳转）、真实全量政权年号表扩表另单；本内核只给
 *   不可变结论与纯函数，不持有画布状态、不读平台时钟。
 *
 * ## 口径与边界
 *
 * 政权与年号条目为内置常量（依据见 [Contract.REGISTRY] KDoc）；空表、公元年非法（≤0）、
 * 政权标识空白、政权未登记、注册表起止倒置、同政权同区间重复登记、同政权区间重叠、
 * 年号在同期被两政权复用，一律落到 sealed 分支并带回中文理由，禁 `null` 兜底、
 * 禁就近猜测朝代、禁静默择一、禁空白态。本层只按公元自然年归区间，不处理农历置闰、
 * 改元当月日级归属；日级日历归日历层另单。
 */
interface RegimeCalendarContract {

    /**
     * 单条政权年号在位条目（不可变；内置常量或注入只读快照）。
     *
     * @param regime 政权机器标识（如「wei-cao」）；并立消歧与指定政权查询以此为键，大小写敏感。
     * @param regimeLabel 政权可读名（如「曹魏」）；仅标注回源，不参与换算裁决。
     * @param era 年号名（如「黄初」）；同名可跨政权复用，配对 [regime] 才是唯一键。
     * @param ruler 在位者可读名（如「魏文帝 曹丕」）；仅标注回源。
     * @param firstYear 该年号元年对应的公元年；年次 1 即落此年。
     * @param lastYear 该年号在位末年对应的公元年；查询年超出此区间即越出归属。
     */
    data class RegimeEraEntry(
        val regime: String,
        val regimeLabel: String,
        val era: String,
        val ruler: String,
        val firstYear: Int,
        val lastYear: Int,
    )

    /**
     * 某政权在某公元年下解得的纪年（不可变；已折减元年偏移，年次自 1 起计）。
     *
     * @param regime 政权机器标识，回指 [RegimeEraEntry.regime]。
     * @param regimeLabel 政权可读名。
     * @param era 年号名。
     * @param ruler 在位者可读名。
     * @param eraYear 年号序年（元年 = 1）；= 公元年 - 元年 + 1。
     * @param firstYear 该年号元年公元年，区间回源用。
     * @param lastYear 该年号末年公元年，区间回源用。
     */
    data class ResolvedEra(
        val regime: String,
        val regimeLabel: String,
        val era: String,
        val ruler: String,
        val eraYear: Int,
        val firstYear: Int,
        val lastYear: Int,
    )

    /**
     * 政权在位年份区间（闭区间，两端含）；供越出分支回源该政权在册的最早 / 最晚纪年。
     *
     * @param lower 该政权在册最早元年公元年（含）。
     * @param upper 该政权在册最晚末年公元年（含）。
     */
    data class YearSpan(
        val lower: Int,
        val upper: Int,
    )

    /**
     * 四态封闭结论：单政权解得 / 多政权并立 / 越出在册区间 / 数据不足，互斥，禁 null 兜底。
     * 分支优先级：注册表硬伤与非法入参先落 [InsufficientData]；指定政权在册但年越界落
     * [Outside]；同年命中唯一政权落 [Resolved]；命中 ≥2 政权落 [Contested] 并列不择优。
     */
    sealed interface RegimeResult {

        /**
         * 单政权解得：该年在册且只命中一个政权年号。
         *
         * @param era 解得纪年（含政权、年号、年次）。
         * @param regime 政权机器标识，与 [ResolvedEra.regime] 成对，便于调用方直接取键。
         */
        data class Resolved(
            val era: ResolvedEra,
            val regime: String,
        ) : RegimeResult

        /**
         * 多政权并立：该年同时被 ≥2 个在册政权区间覆盖；[eras] 按政权标识、年号确定性排序，
         * 全部并列保留，不按正统 / 强弱择优。
         *
         * @param eras 并立各政权纪年，排序口径见 [Contract.CONTESTED_ORDER]。
         * @param reason 并立依据一句中文，说明并列口径。
         */
        data class Contested(
            val eras: List<ResolvedEra>,
            val reason: String,
        ) : RegimeResult

        /**
         * 越出区间：指定政权在册，但查询年不在其任何年号区间内；[span] 为该政权在册总跨度，
         * 不猜测该年归属别的政权。
         *
         * @param regime 政权机器标识。
         * @param span 该政权在册最早元年至最晚末年的闭区间。
         */
        data class Outside(
            val regime: String,
            val span: YearSpan,
        ) : RegimeResult

        /**
         * 数据不足 / 不可受理：公元年 ≤0、政权标识空白、政权未登记、注册表起止倒置、
         * 同政权同区间重复登记、同政权区间重叠、年号同期被复用、注册表为空；
         * [reason] 带回中文理由，不就近截断、不落默认纪年。
         */
        data class InsufficientData(val reason: String) : RegimeResult
    }

    /** 判定规则与纪年口径集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 并立清单排序键：先按政权机器标识字典序，再按年号名，最后按元年；
         * 保证同一输入两次求解次序一致，不随注册表遍历序漂移。
         */
        val CONTESTED_ORDER: Comparator<ResolvedEra> =
            compareBy({ it.regime }, { it.era }, { it.firstYear })

        /**
         * 内置政权年号并立表。
         *
         * 依据：正史通行纪年常识——三国魏蜀吴建国改元年份、东晋康帝与前秦苻坚复用「建元」、
         * 曹魏与前秦复用「甘露」，仅覆盖本单夹具与演示所需条目；真实全量政权年号表
         * （含十六国、南北朝、五代十国并立与历代改元）另单扩表，本层不联网、不读外部
         * 年表文件。扩表时条目按此结构追加，不改换算函数。
         *
         * 复用条目刻意取**不重叠**两段：同名年号分属不同政权且年份区间不相交，
         * 以验证「按政权区分不混」；若两段同期相交，属注册表硬伤，校验闸门拒绝入表。
         */
        val REGISTRY: List<RegimeEraEntry> = listOf(
            // 三国并立段：220 魏称帝改黄初，221 蜀称帝改章武，222 吴改黄武。
            RegimeEraEntry("wei-cao", "曹魏", "黄初", "魏文帝 曹丕", 220, 226),
            RegimeEraEntry("shu-han", "蜀汉", "章武", "汉昭烈帝 刘备", 221, 223),
            RegimeEraEntry("wu-dong", "东吴", "黄武", "吴大帝 孙权", 222, 229),
            // 年号复用段一：「建元」东晋 343–344 与前秦 365–385，区间不相交，按政权区分。
            RegimeEraEntry("jin-dong", "东晋", "建元", "晋康帝 司马岳", 343, 344),
            RegimeEraEntry("qian-qin", "前秦", "建元", "秦宣昭帝 苻坚", 365, 385),
            // 年号复用段二：「甘露」曹魏 256–260 与前秦 359–364，区间不相交，按政权区分。
            RegimeEraEntry("wei-cao", "曹魏", "甘露", "高贵乡公 曹髦", 256, 260),
            RegimeEraEntry("qian-qin", "前秦", "甘露", "秦宣昭帝 苻坚", 359, 364),
        )

        /**
         * 指定政权纪年入口：公元年 + 政权标识 → 四态结论；校验顺序见 [RegimeResult] KDoc。
         * 本函数纯：不读时钟、不抛异常、不做网络读取。
         *
         * @param year 公元年（须为正整数；本层不做公元前纪年）。
         * @param regime 政权机器标识；空白或未登记落 [RegimeResult.InsufficientData]。
         * @param registry 政权年号表注入快照；默认 [REGISTRY]，空表落数据不足。
         */
        fun resolve(
            year: Int,
            regime: String,
            registry: List<RegimeEraEntry> = REGISTRY,
        ): RegimeResult {
            // 闸门①：注册表硬伤先拦；表不成结构，后续归属判断无意义。
            val registryIssue = validateRegistry(registry)
            if (registryIssue != null) {
                return RegimeResult.InsufficientData(registryIssue)
            }
            // 闸门②：公元年非法；本层只收公元正数年，公元前不折算、不占位。
            if (year <= 0) {
                return RegimeResult.InsufficientData(
                    "公元年非法（$year ≤ 0），本层不做公元前纪年折算",
                )
            }
            // 闸门③：政权标识空白不可回源；未登记政权不猜朝代归属。
            if (regime.isBlank()) {
                return RegimeResult.InsufficientData("政权标识空白，纪年无法归属")
            }
            val mine = registry.filter { it.regime == regime }
            if (mine.isEmpty()) {
                return RegimeResult.InsufficientData(
                    "政权「$regime」未登记，不臆断其纪年归属",
                )
            }

            val hit = mine.firstOrNull { year in it.firstYear..it.lastYear }
                ?: return RegimeResult.Outside(
                    regime = regime,
                    span = YearSpan(
                        lower = mine.minOf { it.firstYear },
                        upper = mine.maxOf { it.lastYear },
                    ),
                )
            return RegimeResult.Resolved(era = toResolvedEra(hit, year), regime = regime)
        }

        /**
         * 并立对照入口：公元年 → 四态结论；同年命中 ≥2 政权落 [RegimeResult.Contested] 并列。
         * 本函数纯：不读时钟、不抛异常、不做网络读取。
         *
         * @param year 公元年（须为正整数）。
         * @param registry 政权年号表注入快照；默认 [REGISTRY]。
         */
        fun resolveAll(
            year: Int,
            registry: List<RegimeEraEntry> = REGISTRY,
        ): RegimeResult {
            val registryIssue = validateRegistry(registry)
            if (registryIssue != null) {
                return RegimeResult.InsufficientData(registryIssue)
            }
            if (year <= 0) {
                return RegimeResult.InsufficientData(
                    "公元年非法（$year ≤ 0），本层不做公元前纪年折算",
                )
            }

            val hits = registry.filter { year in it.firstYear..it.lastYear }
            if (hits.isEmpty()) {
                // 无在册政权覆盖该年：不猜邻接政权、不留空白态，显式带回理由。
                return RegimeResult.InsufficientData(
                    "公元 $year 年无在册政权年号覆盖，纪年对照无条目可列",
                )
            }
            val eras = hits.map { toResolvedEra(it, year) }.sortedWith(CONTESTED_ORDER)
            return when (eras.size) {
                1 -> RegimeResult.Resolved(era = eras.first(), regime = eras.first().regime)
                else -> RegimeResult.Contested(
                    eras = eras,
                    reason = "公元 $year 年有 ${eras.size} 个政权并立，各政权纪年并列保留，不按正统择优",
                )
            }
        }

        /**
         * 注册表逐条闸门：返回中文理由即硬伤；null = 条目齐备可进入归属判断。
         * 校验项：标签空白、年份非正、起止倒置、同政权同区间重复、同政权区间重叠、
         * 年号同期跨政权复用。
         */
        private fun validateRegistry(registry: List<RegimeEraEntry>): String? {
            if (registry.isEmpty()) {
                return "政权年号表为空，无纪年条目可对照"
            }
            for (entry in registry) {
                if (entry.regime.isBlank() || entry.regimeLabel.isBlank() ||
                    entry.era.isBlank() || entry.ruler.isBlank()
                ) {
                    return "存在政权 / 年号 / 在位者标签空白的条目，纪年无法回源定位"
                }
                if (entry.firstYear <= 0 || entry.lastYear <= 0) {
                    return "条目「${entry.regimeLabel}·${entry.era}」年份非正整数：" +
                        "${entry.firstYear}–${entry.lastYear}，本层不收公元前纪年"
                }
                if (entry.firstYear > entry.lastYear) {
                    return "条目「${entry.regimeLabel}·${entry.era}」起止年倒置：" +
                        "元年 ${entry.firstYear} 晚于末年 ${entry.lastYear}"
                }
            }

            // 同政权同区间重复登记：政权、年号、起止年全同即重复，不允许两条并列占位。
            val seen = HashSet<Triple<String, String, Pair<Int, Int>>>()
            for (entry in registry) {
                val key = Triple(entry.regime, entry.era, entry.firstYear to entry.lastYear)
                if (!seen.add(key)) {
                    return "同政权「${entry.regime}」年号「${entry.era}」区间 " +
                        "${entry.firstYear}–${entry.lastYear} 重复登记"
                }
            }

            // 同政权区间重叠：同一政权两条年号年份相交，归属不可判，注册表结构硬伤。
            val byRegime = registry.groupBy { it.regime }
            for ((regime, entries) in byRegime) {
                for (i in entries.indices) {
                    for (j in i + 1 until entries.size) {
                        val a = entries[i]
                        val b = entries[j]
                        if (a.firstYear <= b.lastYear && b.firstYear <= a.lastYear) {
                            return "政权「$regime」年号「${a.era}」${a.firstYear}–${a.lastYear} " +
                                "与「${b.era}」${b.firstYear}–${b.lastYear} 区间重叠，归属不可判"
                        }
                    }
                }
            }

            // 年号同期跨政权复用：同名年号分属不同政权且区间相交，同年归属歧义，拒绝入表；
            // 不相交的复用（如两段「建元」）放行，查询时按政权标识消歧。
            val byEra = registry.groupBy { it.era }
            for ((era, entries) in byEra) {
                for (i in entries.indices) {
                    for (j in i + 1 until entries.size) {
                        val a = entries[i]
                        val b = entries[j]
                        if (a.regime != b.regime &&
                            a.firstYear <= b.lastYear && b.firstYear <= a.lastYear
                        ) {
                            return "年号「$era」在同期被两政权复用：" +
                                "${a.regimeLabel} ${a.firstYear}–${a.lastYear} 与 " +
                                "${b.regimeLabel} ${b.firstYear}–${b.lastYear} 区间相交，归属歧义"
                        }
                    }
                }
            }
            return null
        }

        /** 条目 + 公元年 → 解得纪年；年次 = 公元年 - 元年 + 1（元年 = 1）。 */
        private fun toResolvedEra(entry: RegimeEraEntry, year: Int): ResolvedEra =
            ResolvedEra(
                regime = entry.regime,
                regimeLabel = entry.regimeLabel,
                era = entry.era,
                ruler = entry.ruler,
                eraYear = year - entry.firstYear + 1,
                firstYear = entry.firstYear,
                lastYear = entry.lastYear,
            )
    }
}

/**
 * 政权并行纪年对照纯函数门面（归功能侧）：规则收口在
 * [RegimeCalendarContract.Contract]，本对象只做门面转发。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object RegimeCalendarAdvisor : RegimeCalendarContract {

    /** 指定政权纪年门面：委托 [RegimeCalendarContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        year: Int,
        regime: String,
        registry: List<RegimeCalendarContract.RegimeEraEntry> = RegimeCalendarContract.Contract.REGISTRY,
    ): RegimeCalendarContract.RegimeResult =
        RegimeCalendarContract.Contract.resolve(year, regime, registry)

    /** 并立对照门面：委托 [RegimeCalendarContract.Contract.resolveAll]。 */
    fun resolveAll(
        year: Int,
        registry: List<RegimeCalendarContract.RegimeEraEntry> = RegimeCalendarContract.Contract.REGISTRY,
    ): RegimeCalendarContract.RegimeResult =
        RegimeCalendarContract.Contract.resolveAll(year, registry)
}
