package io.legado.app.core.habit

import kotlin.math.floor
import kotlin.math.max

/**
 * 阅读打卡「连续天数 / 补签 / 断签」裁决器（纯 JVM 内核，零平台依赖，时刻与偏移全部由入参注入）。
 * 为什么归 core：达标判定、连续串推演、缺口补签都是给定纯数据后的规则裁决；本件不读系统时钟、
 * 不读全局状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。打卡记录落库、提醒、多端同步归接线层。
 *
 * 〔口径冻结〕
 * - 日界：按**用户本地时区偏移**切日，不用 UTC 零点。日序号 = floor((epochMs + 偏移毫秒) / 一日毫秒)，
 *   纯算术，不调系统日历、不引日期库。日序号只作连续比较的稳定序数，不格式化成日期标签。
 * - 达标：同一本地日内多条记录的阅读秒数**合并求和**，合计 **≥** [dailyThresholdSeconds] 算达标
 *   （等于阈值算达标，与统计件「严格大于挂机阈」口径不同：打卡阈值是达标线，踩到即过）。
 * - 补签窗口：只补最近一个达标日回推 [makeupWindowDays] 天内（不含今日）的缺口；一次补签的缺口日计入连续串；
 *   推演时从**最近的缺口**向前补，先补最贴近今日的缺口，以最大化当前连续天数。
 * - 跨时区对齐：记录自带 [CheckInRecord.offsetMinutes] 时按**当时观测到的偏移**归本地日；为空则用
 *   当前偏移。历史记录不按当前偏移重排——若把旧日记录挪到现偏移下重切，深夜打卡会被跨零点搬动、
 *   改写历史归属；记录当时的本地日是稳定事实。夏令时切换同理：偏移变化留在记录自带偏移里吸收。
 * - 脏数据：时间戳晚于 [nowMs] 的记录判未来脏数据，剔除留痕不进统计；时间戳非有限 / 为负、阅读
 *   秒数为负、记录偏移越界属字段非法，整批拒绝出 [StreakOutcome.Invalid]，不猜默认值。
 *
 * 本件纯函数、确定性：同输入两次调用结果一致；所有时间取自入参，内核不读时钟。
 */
object ReadingStreakTracker {

    // ---- 判定常量（集中一处，禁散落魔法数） ----

    /** 一日默认毫秒数（24 × 60 × 60 × 1000）；时区偏移由入参锚点吸收，内核不再做时区换算。 */
    const val DEFAULT_DAY_MS: Double = 24.0 * 60.0 * 60.0 * 1000.0

    /**
     * 补签回溯窗口默认天数：7 天。**兜底取值，非规格行号**：常见打卡产品的补签宽限为一周内可回溯；
     * 接线层可通过 [makeupWindowDays] 覆盖。窗口不含今日（今日尚未结束，不存在补签问题）。
     */
    const val DEFAULT_MAKEUP_WINDOW_DAYS: Int = 7

    /**
     * 单日达标阈值默认秒数：300 秒（5 分钟）。**兜底取值，非规格行号**：阅读打卡的常见最低时长；
     * 真实阈值以入参 [dailyThresholdSeconds] 为准，本常量仅作接线层默认参照。
     */
    const val DEFAULT_DAILY_THRESHOLD_SECONDS: Int = 300

    /** 合法偏移下界：−12 小时（分钟）。依据：任务书边界「偏移 < −12h 非法」。 */
    const val MIN_OFFSET_MINUTES: Int = -12 * 60

    /** 合法偏移上界：+14 小时（分钟）。依据：任务书边界「偏移 > +14h 非法」。 */
    const val MAX_OFFSET_MINUTES: Int = 14 * 60

    /**
     * 单条打卡记录（不可变纯数据；裁决函数只读它，不就地改字段）。
     * @param timestampMs 打卡时刻时间戳（epoch 毫秒，有限非负）；调用方注入，内核不读时钟。
     * @param readSeconds 当日本次阅读秒数（非负）；同日多条在归日后合并求和。
     * @param offsetMinutes 记录当时观测到的本地偏移（分钟）；为空表示沿用调用方当前偏移。
     */
    data class CheckInRecord(
        val timestampMs: Double,
        val readSeconds: Int,
        val offsetMinutes: Int? = null,
    )

    /**
     * 被剔除的脏数据留痕（不可变）：未来时刻 / 不可解析记录不进裁决，但原样保留供回源核对，不静默丢弃。
     * @param timestampMs 被剔除记录的时间戳（原样保留）。
     * @param readSeconds 被剔除记录的阅读秒数（原样保留）。
     * @param reason 剔除原因（中文短句，可回源展示）。
     */
    data class DroppedRecord(
        val timestampMs: Double,
        val readSeconds: Int,
        val reason: String,
    )

    /**
     * 打卡裁决结果（不可变）：连续天数、历史最长、今日达标态、补签推演与断签清单全部落在这里。
     * @param todayIndex 当前时刻所在本地日序号（纯序数，不格式化成日期标签）。
     * @param todayQualified 今日是否已达标；今日尚未到达标时长时为 false，今日未达标不立即打断历史连续串。
     * @param currentStreak 当前连续天数：今日达标则从今日向前数；今日未达标则从昨日向前数；断在缺口处。
     * @param longestStreak 历史最长连续天数：全部达标日中相邻日序号差 1 的最长串；无达标日为 0。
     * @param qualifiedDays 全部达标日序号，按升序稳定排列（供回源与复核，不作展示标签）。
     * @param breakDays 断签日清单：最早达标日与昨日之间、未达标的日序号，按升序排列；今日待完成不计入。
     * @param remainingMakeUpQuota 可用补签次数：入参额度减去本次推演已占用数；额度用尽为 0。
     * @param eligibleMakeUpGaps 可补签缺口：落在补签窗口内、尚未达标的日序号，按升序排列。
     * @param makeUpApplied 本次推演会占用的补签次数：min(额度, 可补缺口数)。
     * @param streakAfterMakeUp 补签后的连续天数推演：把 [eligibleMakeUpGaps] 中最近的 [makeUpApplied]
     *   天补为达标后，重新数出的当前连续天数；额度用尽时与 [currentStreak] 一致。
     */
    data class StreakStats(
        val todayIndex: Int,
        val todayQualified: Boolean,
        val currentStreak: Int,
        val longestStreak: Int,
        val qualifiedDays: List<Int>,
        val breakDays: List<Int>,
        val remainingMakeUpQuota: Int,
        val eligibleMakeUpGaps: List<Int>,
        val makeUpApplied: Int,
        val streakAfterMakeUp: Int,
    )

    /**
     * 裁决封闭三态：有效出结果（可带剔除留痕）/ 记录为空 / 输入非法拒绝，互斥禁 `null`。
     */
    sealed interface StreakOutcome {

        /**
         * 有效裁决：存在可解析记录，统计口径出齐；[dropped] 为被剔除的脏数据留痕（可为空）。
         * @param stats 裁决结果。
         * @param dropped 被剔除记录列表，按原始出现顺序保留。
         */
        data class Valid(val stats: StreakStats, val dropped: List<DroppedRecord>) : StreakOutcome

        /** 记录为空：打卡列表 0 条，无任何裁决口径可出；原因见 [reason]。 */
        data class Empty(val reason: String) : StreakOutcome

        /** 输入非法：时刻非有限、偏移越界、阈值非正、额度为负、窗口非法、字段越界等；不猜默认统计值。 */
        data class Invalid(val reason: String) : StreakOutcome
    }

    /**
     * 裁决入口：校验入参与逐条记录 → 脏数据剔除留痕 → 按本地日界归日合并 → 达标判定 → 连续串 /
     * 断签清单 → 补签窗口缺口与补签后推演。校验顺序：空表闸 → 参数闸 → 逐条字段闸 → 分组归并。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参；同输入两次调用结果一致。
     *
     * @param records 打卡记录列表；顺序不限，出口日序号一律升序。
     * @param nowMs 当前时刻（epoch 毫秒，有限）；由调用方注入，内核不读系统时钟。
     * @param offsetMinutes 用户当前时区偏移（分钟）；合法区间 [MIN_OFFSET_MINUTES, MAX_OFFSET_MINUTES]。
     * @param makeUpQuota 本月可用补签次数；须 ≥ 0。
     * @param dailyThresholdSeconds 单日达标阈值（秒）；须 > 0。
     * @param makeupWindowDays 补签回溯窗口天数；须 ≥ 1，默认 [DEFAULT_MAKEUP_WINDOW_DAYS]。
     * @param dayMs 一日毫秒数；须有限且 > 0，默认 [DEFAULT_DAY_MS]。
     */
    fun evaluate(
        records: List<CheckInRecord>,
        nowMs: Double,
        offsetMinutes: Int,
        makeUpQuota: Int,
        dailyThresholdSeconds: Int,
        makeupWindowDays: Int = DEFAULT_MAKEUP_WINDOW_DAYS,
        dayMs: Double = DEFAULT_DAY_MS,
    ): StreakOutcome {
        // 边界分支一：记录数为 0，无打卡可裁决（独立于非法参数，空表与坏参数分态返回）。
        if (records.isEmpty()) {
            return StreakOutcome.Empty("打卡记录数为 0，无连续天数 / 补签口径可裁决")
        }

        // 边界分支二：汇总参数非法——时刻非有限、偏移越界、阈值非正、额度为负、窗口非正、日长非法。
        if (!nowMs.isFinite()) {
            return StreakOutcome.Invalid("当前时刻 $nowMs 非有限，NaN / Infinity 不可作裁决基准时刻")
        }
        if (offsetMinutes < MIN_OFFSET_MINUTES || offsetMinutes > MAX_OFFSET_MINUTES) {
            return StreakOutcome.Invalid(
                "时区偏移 $offsetMinutes 分钟越界：合法区间 [$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES]",
            )
        }
        if (dailyThresholdSeconds <= 0) {
            return StreakOutcome.Invalid("达标阈值 $dailyThresholdSeconds 秒非法：须为正整数")
        }
        if (makeUpQuota < 0) {
            return StreakOutcome.Invalid("补签额度 $makeUpQuota 为负：可用次数须 ≥ 0")
        }
        if (makeupWindowDays < 1) {
            return StreakOutcome.Invalid("补签窗口 $makeupWindowDays 天非法：须 ≥ 1")
        }
        if (!dayMs.isFinite() || dayMs <= 0.0) {
            return StreakOutcome.Invalid("一日毫秒数 $dayMs 非法：须为有限正数")
        }

        // 边界分支三：逐条字段校验；坏数据带定位拒绝，整批不出局部结果。
        records.forEachIndexed { index, record ->
            validateRecord(record)?.let { reason ->
                return StreakOutcome.Invalid("第 $index 条打卡记录非法：$reason")
            }
        }

        // 分组归并：未来时刻记录剔除留痕；其余按本地日序号合并阅读秒数。
        val totalsByDay = HashMap<Int, Int>()
        val dropped = mutableListOf<DroppedRecord>()
        for (record in records) {
            if (record.timestampMs > nowMs) {
                dropped += DroppedRecord(
                    timestampMs = record.timestampMs,
                    readSeconds = record.readSeconds,
                    reason = "时刻晚于当前时刻 $nowMs（未来脏数据），不纳入历史裁决",
                )
                continue
            }
            val recordOffset = record.offsetMinutes ?: offsetMinutes
            val dayIndex = dayIndexOf(record.timestampMs, recordOffset, dayMs)
            totalsByDay[dayIndex] = (totalsByDay[dayIndex] ?: 0) + record.readSeconds
        }

        // 达标日集合：同日合并秒数 ≥ 阈值；等于阈值算达标。
        val qualified = totalsByDay
            .filterValues { total -> total >= dailyThresholdSeconds }
            .keys
            .toHashSet()

        val todayIndex = dayIndexOf(nowMs, offsetMinutes, dayMs)
        val todayQualified = qualified.contains(todayIndex)

        val qualifiedDays = qualified.sorted()
        val currentStreak = countCurrentStreak(qualified, todayIndex)
        val longestStreak = longestStreak(qualifiedDays)
        val breakDays = collectBreakDays(qualified, todayIndex)

        // 补签推演：窗口锚点取最近一个达标日（今日达标即今日），自该锚点回推 makeupWindowDays；
        // 早于锚点 −N 的旧缺口不进入可补签集合（最近合格日回推口径）。
        val anchorDay = qualifiedDays.lastOrNull { it <= todayIndex } ?: todayIndex
        val windowStart = anchorDay - makeupWindowDays
        val eligibleGaps = breakDays.filter { day -> day >= windowStart && day < todayIndex }
            .sorted()
        val applied = minOf(makeUpQuota, eligibleGaps.size)
        val remainingQuota = makeUpQuota - applied

        // 推演集合：把最近的 applied 个缺口补为达标；从最近向前补以贴住今日连续串。
        val afterMakeUp = HashSet(qualified)
        eligibleGaps.sortedDescending().take(applied).forEach { afterMakeUp.add(it) }
        val streakAfterMakeUp = countCurrentStreak(afterMakeUp, todayIndex)

        val stats = StreakStats(
            todayIndex = todayIndex,
            todayQualified = todayQualified,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            qualifiedDays = qualifiedDays,
            breakDays = breakDays,
            remainingMakeUpQuota = remainingQuota,
            eligibleMakeUpGaps = eligibleGaps,
            makeUpApplied = applied,
            streakAfterMakeUp = streakAfterMakeUp,
        )
        return StreakOutcome.Valid(stats, dropped)
    }

    // ---- 内部实现 ----

    /** 单条记录字段校验：合法返回 `null`，非法返回中文原因短句。校验：时间戳有限非负 → 秒数非负 → 偏移区间。 */
    private fun validateRecord(record: CheckInRecord): String? {
        if (!record.timestampMs.isFinite() || record.timestampMs < 0.0) {
            return "时间戳 ${record.timestampMs} 非有限或为负，epoch 毫秒口径非法"
        }
        if (record.readSeconds < 0) {
            return "阅读秒数 ${record.readSeconds} 为负，时长口径非法"
        }
        val recordOffset = record.offsetMinutes
        if (recordOffset != null && (recordOffset < MIN_OFFSET_MINUTES || recordOffset > MAX_OFFSET_MINUTES)) {
            return "记录偏移 $recordOffset 分钟越界：合法区间 [$MIN_OFFSET_MINUTES, $MAX_OFFSET_MINUTES]"
        }
        return null
    }

    /** 日序号：(epochMs + 偏移毫秒) / 一日毫秒向下取整；纯算术，不调系统日历。 */
    private fun dayIndexOf(timestampMs: Double, offsetMinutes: Int, dayMs: Double): Int {
        val offsetMs = offsetMinutes * 60.0 * 1000.0
        return floor((timestampMs + offsetMs) / dayMs).toInt()
    }

    /**
     * 当前连续天数：今日达标从今日向前数；今日未达标（今日进行中）从昨日向前数；起点不在达标集则为 0。
     * 今日未达标不立即打断历史连续串——今日尚未结束，不计作断签。
     */
    private fun countCurrentStreak(qualified: Set<Int>, todayIndex: Int): Int {
        val cursor = if (qualified.contains(todayIndex)) todayIndex else todayIndex - 1
        if (!qualified.contains(cursor)) return 0
        var run = 0
        var probe = cursor
        while (qualified.contains(probe)) {
            run += 1
            probe -= 1
        }
        return run
    }

    /** 历史最长连续天数：相邻日序号差 1 计入同一段，差 > 1 断开；单段为 1，空集合为 0。 */
    private fun longestStreak(sortedDays: List<Int>): Int {
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var run = 1
        for (index in 1 until sortedDays.size) {
            run = if (sortedDays[index] - sortedDays[index - 1] == 1) run + 1 else 1
            best = max(best, run)
        }
        return best
    }

    /** 断签日清单：相邻两个达标日之间恰好缺一天的那个缺口日；跨越多日的空白段属「无在场记录」，
     *  不逐日枚举进断签清单（可补签缺口另由补签窗口从清单筛出）。无达标日时为空。 */
    private fun collectBreakDays(qualified: Set<Int>, todayIndex: Int): List<Int> {
        if (qualified.isEmpty()) return emptyList()
        val sorted = qualified.sorted()
        val gaps = mutableListOf<Int>()
        for (index in 1 until sorted.size) {
            val prev = sorted[index - 1]
            val curr = sorted[index]
            if (curr - prev == 2) gaps += prev + 1
        }
        return gaps
    }
}
