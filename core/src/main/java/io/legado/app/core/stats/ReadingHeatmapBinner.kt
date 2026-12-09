package io.legado.app.core.stats

import io.legado.app.core.date.CivilDate

/**
 * 日历行首口径：决定一周 7 行从星期几开始排。
 *
 * 为什么由入参给：阅读计时周口径（P-19 周一—周日）与部分日历年历视图（周日为首行）并存，
 * 内核不替调用方选；两种锚点都由同一张网格推导，行号坐标随锚点切换而确定。
 */
enum class WeekAnchor {
    /** 周一为行首：行序 周一=0 … 周日=6。 */
    MONDAY,

    /** 周日为行首：行序 周日=0 … 周六=6。 */
    SUNDAY,
}

/**
 * 热力图色名槽位：只取样板 P1 规格色板五槽，禁紫靛。
 *
 * 为什么内核只持色名不持裸色值：具体 ARGB 由视觉层令牌解析，功能内核保持零平台依赖；
 * [label] 为对外回源色名，验收按色名逐字对照，禁改字。
 */
enum class HeatColor(val label: String) {
    /** 墨色：预留主位；本件不启用，留给视觉层描边 / 最大值日高亮。 */
    INK("墨色"),

    /** 石青：中低阅读量档，冷色前景。 */
    AZURITE("石青"),

    /** 落文金：满档（区间内最高阅读量），暖色前景，对应暖金辉光语境。 */
    GOLD("落文金"),

    /** 绢帛底：区间内缺日的补零格底色，与有记录的零值日相区分。 */
    SILK("绢帛底"),

    /** 纸白：有记录但当日阅读时长为 0。 */
    PAPER("纸白"),
}

/**
 * 一条按日聚合的阅读输入（不可变纯数据）。
 *
 * @param date 日期字符串，ISO 口径 `yyyy-MM-dd`；格式非法的条目进脏数据留痕后剔除
 * @param seconds 当日阅读秒数；负值进脏数据留痕并按 0 入格，超大值封顶后入格
 */
data class DailyReading(
    val date: String,
    val seconds: Long,
)

/**
 * 一个日历格子：行列坐标、日期、入格时长、档位与色名的描述载体。
 *
 * 为什么坐标与色名捆在同一格对象：渲染层按格平铺即可，不再二次查表；内核只出描述，
 * 不持有绘制状态、不读视图尺寸。
 *
 * @param row 行号（0 起），行首星期由 [WeekAnchor] 决定
 * @param col 列号（0 起），一列对应一个自然周
 * @param date ISO 日期 `yyyy-MM-dd`
 * @param seconds 入格秒数；负值已钳为 0，超大值已封顶，原值见 [DirtyTrace]
 * @param tier 档位下标（0 起，上限 tierCount-1）；0 恒为零值 / 补零档
 * @param color [HeatColor.label]，验收按色名逐字对照
 * @param backfilled true = 区间内该日无任何输入，按区间补零；false = 有输入（含时长为 0）
 */
data class HeatCell(
    val row: Int,
    val col: Int,
    val date: String,
    val seconds: Long,
    val tier: Int,
    val color: String,
    val backfilled: Boolean,
)

/**
 * 脏数据留痕载体：非法 / 越界条目不静默丢弃，原值原样留存供回查。
 *
 * @param date 入参原始日期串；解析失败时保留原串
 * @param reportedSeconds 入参原始秒数，不截断、不钳制
 * @param reason 判定分支一句话说明，取值见本模块常量
 */
data class DirtyTrace(
    val date: String,
    val reportedSeconds: Long,
    val reason: String,
)

/**
 * 区间最大值日：并列最大值取日期较早的一天（稳定序，先到先得）。
 */
data class MaxDay(
    val date: String,
    val seconds: Long,
)

/**
 * 区间几何描述：只出数值，不绘制。
 *
 * @param cellEdge 格边长（与间距同单位，单位口径由视觉层定；内核不换算 px/dp）
 * @param gap 格与格之间的间距
 * @param anchor 行首星期口径
 */
data class HeatGeometry(
    val cellEdge: Int,
    val gap: Int,
    val anchor: WeekAnchor,
)

/**
 * 分箱流程的封闭结果集合。
 *
 * 为什么用 sealed 而不是抛异常 / 返回 null：空数据、区间倒置、日期格式非法、档数非法各自是
 * 一条显式分支；调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
 */
sealed interface HeatmapOutcome {

    /** 空数据态：调用方传入的日聚合列表为空，不产出任何格子。 */
    data object NoData : HeatmapOutcome

    /** 区间非法态：起止日期倒置或日期格式非法；整批中止，不做分箱。 */
    data class InvalidRange(
        /** 非法原因一句话说明。 */
        val reason: String,
        /** 入参原始起点串；结构级缺失时为 null。 */
        val rawStart: String?,
        /** 入参原始终点串；结构级缺失时为 null。 */
        val rawEnd: String?,
    ) : HeatmapOutcome

    /** 配置非法态：档数小于 1，或几何尺寸为负；整批中止，不做分箱。 */
    data class InvalidConfig(
        /** 非法原因一句话说明。 */
        val reason: String,
        /** 入参请求的档数；几何非法时回退 -1。 */
        val requestedTierCount: Int,
    ) : HeatmapOutcome

    /**
     * 分箱成功态：区间内每一天都有一格（缺输入日补零），脏数据单独留痕，不并入格子时长。
     */
    data class Binned(
        /** 按日期升序排列的格子；行列坐标已按 [geometry] 锚点推导。 */
        val cells: List<HeatCell>,
        /** 区间内合法入格秒数之和（补零日计 0，脏数据原值不计入）。 */
        val totalSeconds: Long,
        /** 最大值日；全部为 0 / 补零时为 null（显式无最大值，不就近取第一天）。 */
        val maxDay: MaxDay?,
        /** 空档日清单：入格秒数为 0 的日期，按日期升序；含有记录的零值日与补零日。 */
        val emptyDays: List<String>,
        /** 脏数据留痕，保持入参出现顺序。 */
        val dirtyTraces: List<DirtyTrace>,
        /** 几何描述（格边长 / 间距 / 行首锚点）原样回传。 */
        val geometry: HeatGeometry,
        /** 实际生效档数（1 起）。 */
        val tierCount: Int,
    ) : HeatmapOutcome
}

/**
 * 阅读日历热力图分箱与色阶裁决纯函数内核。
 *
 * 职责边界：本件只做「按日聚合时长 → 日历网格坐标 + 档位 + 色名描述」；不做自然周切周
 * （归 [WeeklyReadingAccumulator]）、不做连续天数判定（归 habit 域）、不做任何绘制。
 * 可直接吃周累计 / 连续天数两件的日级输出：日聚合表为 `日期 + 秒` 即可接入。
 *
 * 纯度：不读系统时钟、不读默认时区、不持有可变状态；同一份输入两次调用结果完全一致。
 * 分档口径：按区间内最大值做相对线性分箱（非固定分钟阈值）——固定阈值跨阅读强度不可比，
 * 相对分箱在区间强弱变化时仍能拉开层次；零值恒为纸白，满档落文金，其余正值取石青。
 *
 * 封顶口径：单日时长硬封顶 [MAX_DURATION_SECONDS]（24 小时），超出部分进脏痕、不并入累计；
 * 并列最大值取日期较早者（稳定序）。
 */
object ReadingHeatmapBinner {

    /** 单日时长封顶：24 小时 = 86_400 秒；超过即封顶并留痕。 */
    const val MAX_DURATION_SECONDS: Long = 86_400L

    /** 默认格边长：规格未给尺寸，按小方格观感兜底（W21：规格缺项标注兜底，数值可由调用方入参覆盖）。 */
    const val DEFAULT_CELL_EDGE: Int = 12

    /** 默认格间距：与格边长同单位，兜底取值；调用方可入参覆盖。 */
    const val DEFAULT_GAP: Int = 3

    /** 档数下限：至少 1 档；小于 1 判配置非法。 */
    const val MIN_TIER_COUNT: Int = 1

    /** 脏数据原因：时长为负。 */
    const val REASON_NEGATIVE: String = "时长为负，按 0 入格并留痕"

    /** 脏数据原因：时长超过 24 小时封顶。 */
    const val REASON_OVERFLOW: String = "时长超过 24 小时，封顶 86400 秒并留痕"

    /** 脏数据原因：日期格式非法。 */
    const val REASON_BAD_DATE: String = "日期格式非法（应为 yyyy-MM-dd），该条剔除并留痕"

    /** 区间非法原因：起止倒置。 */
    const val REASON_RANGE_REVERSED: String = "区间起点晚于终点"

    /** 区间非法原因：日期格式非法。 */
    const val REASON_RANGE_BAD_DATE: String = "区间日期格式非法（应为 yyyy-MM-dd）"

    /** 配置非法原因：档数小于 1。 */
    const val REASON_TIER_TOO_LOW: String = "档数小于 1"

    /** 配置非法原因：几何尺寸为负。 */
    const val REASON_GEOMETRY_NEGATIVE: String = "格边长或间距为负"

    /**
     * 把一批日聚合阅读时长归到调用方给定的日历区间，产出格子列表、区间总量、最大值日与空档日。
     *
     * @param entries 按日聚合的阅读列表；空列表返回 [HeatmapOutcome.NoData]
     * @param rangeStart 区间起点日期串（`yyyy-MM-dd`，含当天）
     * @param rangeEnd 区间终点日期串（`yyyy-MM-dd`，含当天）；早于起点返回 [HeatmapOutcome.InvalidRange]
     * @param anchor 一周行首口径，默认周一
     * @param tierCount 色阶档数（1 起）；小于 1 返回 [HeatmapOutcome.InvalidConfig]
     * @param cellEdge 格边长；不传取 [DEFAULT_CELL_EDGE]
     * @param gap 格间距；不传取 [DEFAULT_GAP]
     */
    fun bin(
        entries: List<DailyReading>,
        rangeStart: String,
        rangeEnd: String,
        anchor: WeekAnchor = WeekAnchor.MONDAY,
        tierCount: Int,
        cellEdge: Int = DEFAULT_CELL_EDGE,
        gap: Int = DEFAULT_GAP,
    ): HeatmapOutcome {
        val start = parseDate(rangeStart)
            ?: return HeatmapOutcome.InvalidRange(REASON_RANGE_BAD_DATE, rangeStart, rangeEnd)
        val end = parseDate(rangeEnd)
            ?: return HeatmapOutcome.InvalidRange(REASON_RANGE_BAD_DATE, rangeStart, rangeEnd)
        if (start > end) {
            return HeatmapOutcome.InvalidRange(REASON_RANGE_REVERSED, rangeStart, rangeEnd)
        }
        if (tierCount < MIN_TIER_COUNT) {
            return HeatmapOutcome.InvalidConfig(REASON_TIER_TOO_LOW, tierCount)
        }
        if (cellEdge < 1 || gap < 0) {
            return HeatmapOutcome.InvalidConfig(REASON_GEOMETRY_NEGATIVE, tierCount)
        }
        if (entries.isEmpty()) {
            return HeatmapOutcome.NoData
        }

        val dirtyTraces = mutableListOf<DirtyTrace>()
        val byDate = LinkedHashMap<String, Long>()
        for (entry in entries) {
            val date = parseDate(entry.date)
            if (date == null) {
                dirtyTraces += DirtyTrace(entry.date, entry.seconds, REASON_BAD_DATE)
                continue
            }
            val clamped = when {
                entry.seconds < 0 -> {
                    dirtyTraces += DirtyTrace(entry.date, entry.seconds, REASON_NEGATIVE)
                    0L
                }
                entry.seconds > MAX_DURATION_SECONDS -> {
                    dirtyTraces += DirtyTrace(entry.date, entry.seconds, REASON_OVERFLOW)
                    MAX_DURATION_SECONDS
                }
                else -> entry.seconds
            }
            // 同日重复：保留较大者；打平保留首现那条，保证输出确定性。
            val previous = byDate[entry.date]
            if (previous == null || clamped > previous) {
                byDate[entry.date] = clamped
            }
        }

        val maxPositive = byDate.values.maxOrNull() ?: 0L
        val geometry = HeatGeometry(cellEdge = cellEdge, gap = gap, anchor = anchor)
        val cells = mutableListOf<HeatCell>()
        var totalSeconds = 0L
        var maxDay: MaxDay? = null
        val emptyDays = mutableListOf<String>()
        val startOffset = weekdayOffset(start, anchor)

        var cursor = start
        while (cursor <= end) {
            // 口径替换：日序直接迭代，日期串由 CivilDate 格式化；不再走 LocalDate.plusDays。
            val dateKey = CivilDate.formatIso(cursor)
            val recorded = byDate.containsKey(dateKey)
            val seconds = byDate[dateKey] ?: 0L
            val tier = tierFor(seconds, maxPositive, tierCount)
            val color = colorFor(seconds, tier, recorded, tierCount)
            val shifted = (cursor - start).toInt() + startOffset
            val cell = HeatCell(
                row = shifted % 7,
                col = shifted / 7,
                date = dateKey,
                seconds = seconds,
                tier = tier,
                color = color,
                backfilled = !recorded,
            )
            cells += cell
            totalSeconds += seconds
            if (seconds == 0L) {
                emptyDays += dateKey
            } else if (maxDay == null || seconds > maxDay.seconds) {
                // 日期升序遍历，严格更大才替换；并列时先到的较早日期保留。
                maxDay = MaxDay(dateKey, seconds)
            }
            cursor = cursor + 1
        }

        return HeatmapOutcome.Binned(
            cells = cells,
            totalSeconds = totalSeconds,
            maxDay = maxDay,
            emptyDays = emptyDays,
            dirtyTraces = dirtyTraces,
            geometry = geometry,
            tierCount = tierCount,
        )
    }

    /**
     * 档位下标：零值恒 0；正值按区间最大值线性映射到 [0, tierCount-1]，最大值封顶满档。
     *
     * 为什么用相对最大值而不是固定分钟阈值：阅读强度随区间变化，固定阈值在低强度区间全落低档、
     * 高强度区间全落满档；相对映射在任意区间内都能拉开层次。
     */
    private fun tierFor(seconds: Long, maxPositive: Long, tierCount: Int): Int {
        if (seconds <= 0L || maxPositive <= 0L) return 0
        val raw = seconds.toDouble() * tierCount.toDouble() / maxPositive.toDouble()
        var tier = Math.floor(raw).toInt()
        if (tier >= tierCount) tier = tierCount - 1
        if (tier < 0) tier = 0
        return tier
    }

    /**
     * 色名裁决：补零日绢帛底；有记录的零值日纸白；满档落文金；其余正值石青。
     * 墨色为本件预留槽位，不参与自动分档。
     */
    private fun colorFor(seconds: Long, tier: Int, recorded: Boolean, tierCount: Int): String {
        if (!recorded) return HeatColor.SILK.label
        if (seconds == 0L) return HeatColor.PAPER.label
        return if (tier == tierCount - 1) HeatColor.GOLD.label else HeatColor.AZURITE.label
    }

    /**
     * 星期偏移（0 起）：按行首锚点把 `DayOfWeek` 归到网格行序。
     * 周一锚点：周一=0…周日=6；周日锚点：周日=0…周六=6。
     */
    private fun weekdayOffset(date: Long, anchor: WeekAnchor): Int {
        // 口径替换：原 LocalDate.dayOfWeek.value 取号改为纯整数星期序（周一=1…周日=7），按锚点归行序。
        val iso = CivilDate.dayOfWeekIso(date)
        return when (anchor) {
            WeekAnchor.MONDAY -> iso - 1
            WeekAnchor.SUNDAY -> iso % 7
        }
    }

    /**
     * 解析 ISO 日期串为日序；格式非法返回 null，不抛异常给调用方。
     * 为什么只认 `yyyy-MM-dd`：内核不引日期库、不猜格式；宽松解析会把脏日期静默归到错档。
     */
    private fun parseDate(raw: String): Long? = CivilDate.parseIsoOrNull(raw)
}
