package io.legado.app.core.compute

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlin.math.max

/**
 * 阅读时长统计与速度估计（纯 JVM 内核，零平台依赖，时间戳由调用方注入）。
 *
 * 为什么归 core：从翻页 / 滚动事件序列算有效阅读时长、本段字 / 分钟、剩余时长区间、
 * 跨日累计与连续阅读天数、昼夜分账，都是给定纯数据后的规则判定；本件不读时钟、不读
 * 全局状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。统计页 UI 回显、时长落库、多端同步
 * 协议归后置接线层，本件只对已摘平的事件列表出封闭决策。
 *
 * 〔与 W76 [ReadingProgressMemo] 的分工〕W76 回答「读到哪」：章锚 + 章内百分比 + 版式
 * 指纹记忆续读位置；本件回答「读了多久、读得多快、按当前速度还需多久」。两件互不持有
 * 对方状态：本件不反查章锚与版式，W76 不消费时长统计；续读位置归 W76，时长与速度归本件。
 *
 * 〔与 W85 [SearchSnippetBuilder] 的分工〕W85 负责正文切片段与高亮区间，其字数口径为
 * 字符序列长度（`String.length`，UTF-16 码元口径，非字节、非 Unicode 码点）；本件不切
 * 正文、不算字数，只消费上层按 W85 口径填报的 [ReadingEvent.charsAdvanced]。字数来源
 * 归 W85 / 排版引擎，本件只做时长与速度统计。
 *
 * 〔口径冻结〕
 * - 时间戳为 epoch 毫秒（非负），由调用方按时钟取好传入；内核自身不读时钟，保证纯函数
 *   确定性。同一批事件时间戳必须非递减；倒退属坏数据，直接落拒绝分支。
 * - 字数为 W85 口径字符长度；`charsAdvanced < 0` 属非法，本段累计字数 ≤ 0 拒绝估速。
 * - 昼夜分账不判时区：[ReadingEvent.isNight] 由调用方按本地时段标注，内核只做累加；
 *   夜间口径（22:00–06:00）见 [NIGHT_START_HOUR] / [NIGHT_END_HOUR] 常量注释。
 * - 非法 / 残缺输入一律落封闭 sealed 分支：[PaceOutcome] 四态互斥，禁 `null` 兜底、
 *   禁静默取默认速度、禁空白态。
 */
object ReadingPaceEstimator {

    // ---- 判定阈值常量（集中一处，禁散落魔法数） ----

    /**
     * 相邻两次翻页 / 滚动的最小合理间隔（毫秒）：短于它视为瞬时误触（连点 / 手抖），
     * 不计入有效时长。依据：正常翻页阅读不可能 300ms 内连发两页，连发多为误触。
     */
    const val MIN_GAP_MS: Long = 300L

    /**
     * 相邻两次事件的最长连续阅读间隔（毫秒，10 分钟）：长于它视为离开阅读的超长停顿，
     * 切开不计入有效时长。依据：超过十分钟未翻页，中间大概率离席 / 切后台，停顿不能
     * 算进阅读速度。
     */
    const val MAX_PAUSE_MS: Long = 10 * 60_000L

    /**
     * 进入 [PaceOutcome.Estimated] 所需的有效相邻事件对数（含）；低于它样本偏少，
     * 归 [PaceOutcome.Sparse]。依据：两三页之内速度受单页长短影响过大，不足以估稳。
     */
    const val MIN_ADMISSIBLE_GAPS: Int = 3

    /**
     * 有效时长下限（毫秒，5 秒）：低于它样本过短，速度易被单页波动带偏，归
     * [PaceOutcome.Skewed]。依据：五秒内翻页次数太少，字 / 分比值抖动剧烈。
     */
    const val MIN_EFFECTIVE_MS: Long = 5_000L

    /**
     * 剔除间隔占比阈值：误触 + 超长停顿占全部相邻间隔 ≥ 此比例时，样本被停顿主导，
     * 归 [PaceOutcome.Skewed]。依据：一半以上间隔无效，留下的有效段不代表真实阅读节奏。
     */
    const val SKEWED_EXCLUDED_FRACTION: Double = 0.5

    /**
     * 剩余时长区间带宽（相对速度的 ± 比例）：区间给快慢两端，不给单点估值。
     * 依据：单段速度本身有波动，25% 带宽覆盖常见快慢档位；带宽写死在此处便于调参。
     */
    const val PACE_UNCERTAINTY: Double = 0.25

    /** 速度下限兜底（字 / 分钟）：避免慢端速度被不确定性压到 0 而除零；正常估速不会触底。 */
    const val MIN_PACE_FLOOR: Double = 1.0

    /** 夜间起始小时（24 小时制，含）：22 点起进入夜间口径；仅作调用方标注参照，内核不判时区。 */
    const val NIGHT_START_HOUR: Int = 22

    /** 夜间结束小时（24 小时制，不含）：到 6 点止；6:00–22:00 为日间口径。 */
    const val NIGHT_END_HOUR: Int = 6

    /** 毫秒折算分钟的除数：60 秒 × 1000 毫秒。 */
    private const val MS_PER_MINUTE: Double = 60_000.0

    /**
     * 单条翻页 / 滚动事件（不可变纯数据；判定函数只读它，不就地改字段）。
     *
     * @param timestampMs 事件时间戳（epoch 毫秒，非负）；由调用方注入，内核不读时钟。
     * @param charsAdvanced 本次事件相对上一条推进的字数（W85 字符序列长度口径）；须 ≥ 0。
     * @param isNight 调用方按本地时段标注是否夜间；内核只据此昼夜分账，不做时区换算。
     */
    data class ReadingEvent(
        val timestampMs: Long,
        val charsAdvanced: Int,
        val isNight: Boolean,
    )

    /**
     * 本段有效阅读汇总（不可变）：剔除停顿与误触后真正计入估速的时长、字数与计数。
     *
     * @param effectiveMs 有效阅读时长（毫秒）：落在 [MIN_GAP_MS, MAX_PAUSE_MS] 内的间隔之和。
     * @param charsRead 计入估速的字数：首条推进 + 有效间隔目的事件推进（W85 口径）。
     * @param admissibleGaps 有效相邻间隔对数；Sparse / Estimated 分类的样本量依据。
     * @param instantTouches 被判瞬时误触的间隔条数。
     * @param longPauses 被判超长停顿的间隔条数。
     * @param nightMs 有效时长中落在夜间的毫秒数。
     * @param dayMs 有效时长中落在日间的毫秒数。
     */
    data class SegmentSummary(
        val effectiveMs: Long,
        val charsRead: Int,
        val admissibleGaps: Int,
        val instantTouches: Int,
        val longPauses: Int,
        val nightMs: Long,
        val dayMs: Long,
    )

    /**
     * 剩余时长估计区间（不可变）；只给快慢两端，不给单点。
     *
     * @param remainingChars 待读字数（W85 口径）；0 表示本段已读完。
     * @param lowMinutes 乐观端（按较快速度）剩余分钟数；≤ [highMinutes]。
     * @param highMinutes 保守端（按较慢速度）剩余分钟数；≥ [lowMinutes]。
     */
    data class RemainingEstimate(
        val remainingChars: Int,
        val lowMinutes: Double,
        val highMinutes: Double,
    )

    /**
     * 本段估速封闭四态：样本充足可估 / 样本偏少粗估 / 样本被污染失真 / 数据不足拒绝，
     * 互斥禁 `null`。
     */
    sealed interface PaceOutcome {

        /**
         * 样本充足：有效间隔数、有效时长、剔除占比均达标，速度可用于剩余时长区间估计。
         *
         * @param pace 本段速度（字 / 分钟，W85 字数口径）。
         * @param remaining 剩余时长区间（快慢两端）；[done] 为 true 时区间归零。
         * @param done 是否已读完（剩余字数为 0）。
         * @param summary 本段有效阅读汇总。
         */
        data class Estimated(
            val pace: Double,
            val remaining: RemainingEstimate,
            val done: Boolean,
            val summary: SegmentSummary,
        ) : PaceOutcome

        /**
         * 样本偏少：速度可算但有效间隔不足，仅作粗估，UI 须标注低置信。
         *
         * @param pace 本段速度（字 / 分钟）；样本少，波动大。
         * @param reason 偏少原因（含有效间隔数与下限，中文短句，可回源展示）。
         * @param summary 本段有效阅读汇总。
         */
        data class Sparse(
            val pace: Double,
            val reason: String,
            val summary: SegmentSummary,
        ) : PaceOutcome

        /**
         * 样本被污染：有效时长过短或剔除占比过高，速度易被停顿 / 误触带偏，仅作参考。
         *
         * @param pace 本段速度（字 / 分钟）；失真风险见 [reason]。
         * @param reason 失真原因（时长过短 / 停顿占比过高，中文短句，可回源展示）。
         * @param summary 本段有效阅读汇总。
         */
        data class Skewed(
            val pace: Double,
            val reason: String,
            val summary: SegmentSummary,
        ) : PaceOutcome

        /** 数据不足 / 输入非法：事件为 0、时间戳倒退 / 为负、字数为负、有效时长 0、字数 ≤ 0、剩余字数为负等；不猜默认速度。 */
        data class InsufficientData(val reason: String) : PaceOutcome
    }

    /**
     * 单日阅读记录（不可变纯数据；跨日累计的输入切片）。
     *
     * @param dateKey 日期键，ISO `yyyy-MM-dd`；连续天数据此解析相邻日差。
     * @param chars 当日阅读字数（W85 口径）；须 ≥ 0。
     * @param activeMs 当日有效阅读时长（毫秒）；须 ≥ 0。
     * @param nightMs 当日夜间有效时长（毫秒）；0 ≤ nightMs ≤ activeMs。
     * @param dayMs 当日日间有效时长（毫秒）；0 ≤ dayMs ≤ activeMs，且 nightMs + dayMs ≤ activeMs。
     */
    data class DayRecord(
        val dateKey: String,
        val chars: Int,
        val activeMs: Long,
        val nightMs: Long,
        val dayMs: Long,
    )

    /**
     * 跨日累计封闭结果：累计成功 / 数据不足或非法拒绝。
     */
    sealed interface AggregateOutcome {

        /**
         * 累计成功：跨日字数、时长、昼夜分账求和，并算出最长连续阅读天数。
         *
         * @param totalDays 参与累计的去重日期天数。
         * @param totalChars 跨日累计字数（W85 口径）。
         * @param totalActiveMs 跨日累计有效时长（毫秒）。
         * @param streakDays 最长连续阅读天数（日期相邻且有记录的最长串）。
         * @param nightMs 跨日夜间有效时长合计（毫秒）。
         * @param dayMs 跨日日间有效时长合计（毫秒）。
         * @param days 去重后按日期键升序的单日记录原样保留，供回源核对。
         */
        data class Aggregated(
            val totalDays: Int,
            val totalChars: Int,
            val totalActiveMs: Long,
            val streakDays: Int,
            val nightMs: Long,
            val dayMs: Long,
            val days: List<DayRecord>,
        ) : AggregateOutcome

        /** 累计被拒：记录为空、日期键非法、字数 / 时长为负、昼夜时长越界等；原因见 [reason]。 */
        data class InsufficientData(val reason: String) : AggregateOutcome
    }

    /**
     * 本段估速入口：从翻页 / 滚动事件序列剔除超长停顿与瞬时误触，算有效时长与字 / 分钟，
     * 按剩余字数出剩余时长区间；样本量 / 污染程度归类到 [PaceOutcome] 四态之一。
     *
     * 校验顺序：事件空闸 → 逐条时间戳 / 字数闸 → 剩余字数闸 → 间隔分类累计 → 有效时长 0
     * 闸 → 字数 0 闸 → 速度归类。本函数纯：不读时钟、不抛运行时异常、不就地改动入参
     * 列表；同输入两次调用结果一致。
     *
     * @param events 翻页 / 滚动事件序列；须按时间戳非递减排列。
     * @param remainingChars 待读字数（W85 口径）；< 0 属进度坏数据，0 表示已读完。
     */
    fun estimateSegment(
        events: List<ReadingEvent>,
        remainingChars: Int,
    ): PaceOutcome {
        // 边界分支一：事件数为 0，无序列可算。
        if (events.isEmpty()) {
            return PaceOutcome.InsufficientData("事件数为 0，无翻页 / 滚动序列可估速")
        }

        // 边界分支二：逐条校验时间戳非负、非递减与字数非负；坏数据带定位拒绝。
        events.forEachIndexed { index, event ->
            if (event.timestampMs < 0) {
                return PaceOutcome.InsufficientData(
                    "第 $index 条事件时间戳 ${event.timestampMs} 为负，epoch 毫秒口径非法",
                )
            }
            if (index > 0 && event.timestampMs < events[index - 1].timestampMs) {
                return PaceOutcome.InsufficientData(
                    "第 $index 条事件时间戳 ${event.timestampMs} 早于前条 ${events[index - 1].timestampMs}，时间戳倒退，拒绝估速",
                )
            }
            if (event.charsAdvanced < 0) {
                return PaceOutcome.InsufficientData(
                    "第 $index 条事件字数 ${event.charsAdvanced} 为负，字数口径非法",
                )
            }
        }

        // 边界分支三：剩余字数为负，属上层进度坏数据，拒绝。
        if (remainingChars < 0) {
            return PaceOutcome.InsufficientData("剩余字数 $remainingChars 为负，进度口径非法")
        }

        var effectiveMs = 0L
        var nightMs = 0L
        var dayMs = 0L
        var admissibleGaps = 0
        var instantTouches = 0
        var longPauses = 0
        // 首条推进计入本段开场阅读；其无前导间隔，不参与时长剔除判定。
        var charsRead = events.first().charsAdvanced
        // 上一条有效保留事件的时刻；瞬时误触事件本身是噪声，剔除后不重新锚定，
        // 下一条有效事件与上一条有效事件直接配对，避免把误触时刻并进有效间隔。
        var lastKeptTs = events.first().timestampMs

        for (index in 1 until events.size) {
            val cur = events[index]
            val gap = cur.timestampMs - lastKeptTs
            when {
                // 瞬时误触：间隔短于下限，不计时长；该条推进字数也不计入阅读量；不更新锚点。
                gap < MIN_GAP_MS -> instantTouches += 1
                // 超长停顿：间隔长于上限，切开不计；停顿边界落到本条事件，下一条从本条起算。
                gap > MAX_PAUSE_MS -> {
                    longPauses += 1
                    lastKeptTs = cur.timestampMs
                }
                // 有效间隔：计入时长与字数，昼夜按目的事件标注分账。
                else -> {
                    admissibleGaps += 1
                    effectiveMs += gap
                    if (cur.isNight) nightMs += gap else dayMs += gap
                    charsRead += cur.charsAdvanced
                    lastKeptTs = cur.timestampMs
                }
            }
        }

        // 边界分支四：有效时长为 0（全是误触 / 停顿 / 等时戳），速度分母不可为 0。
        if (effectiveMs <= 0L) {
            return PaceOutcome.InsufficientData(
                "有效阅读时长为 0（间隔全部被判误触或超长停顿），无法估速",
            )
        }
        // 边界分支五：计入字数 ≤ 0，速度分子不可为 0。
        if (charsRead <= 0) {
            return PaceOutcome.InsufficientData(
                "本段计入字数 $charsRead ≤ 0，无阅读内容可估速",
            )
        }

        val pace = paceOf(charsRead, effectiveMs)
        val summary = SegmentSummary(
            effectiveMs = effectiveMs,
            charsRead = charsRead,
            admissibleGaps = admissibleGaps,
            instantTouches = instantTouches,
            longPauses = longPauses,
            nightMs = nightMs,
            dayMs = dayMs,
        )

        val gaps = events.size - 1
        val excludedFraction = if (gaps == 0) {
            1.0
        } else {
            (instantTouches + longPauses).toDouble() / gaps
        }

        // 归类优先级：样本太少（Sparse）→ 样本污染（Skewed）→ 充足（Estimated）。
        return when {
            admissibleGaps < MIN_ADMISSIBLE_GAPS -> PaceOutcome.Sparse(
                pace = pace,
                reason = "有效间隔 $admissibleGaps 对 < 下限 $MIN_ADMISSIBLE_GAPS，样本偏少，速度仅作粗估",
                summary = summary,
            )
            effectiveMs < MIN_EFFECTIVE_MS || excludedFraction >= SKEWED_EXCLUDED_FRACTION ->
                PaceOutcome.Skewed(
                    pace = pace,
                    reason = skewedReason(effectiveMs, excludedFraction, instantTouches, longPauses),
                    summary = summary,
                )
            else -> PaceOutcome.Estimated(
                pace = pace,
                remaining = remainingEstimate(remainingChars, pace),
                done = remainingChars == 0,
                summary = summary,
            )
        }
    }

    /**
     * 跨日累计入口：把各单日记录按字数 / 时长 / 昼夜分账求和，并算最长连续阅读天数；
     * 同日重复记录去重（保留首条），日期键非法或字段越界整批拒绝。
     *
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参；同输入两次调用结果一致。
     *
     * @param records 单日阅读记录列表；顺序不限，出口按日期键升序。
     */
    fun aggregateDays(records: List<DayRecord>): AggregateOutcome {
        // 边界分支一：记录数为 0，无跨日数据可累计。
        if (records.isEmpty()) {
            return AggregateOutcome.InsufficientData("单日记录数为 0，无跨日数据可累计")
        }

        records.forEachIndexed { index, record ->
            validateDay(record)?.let { reason ->
                return AggregateOutcome.InsufficientData("第 $index 条记录非法：$reason")
            }
        }

        // 同日重复去重：保留首条，避免重复打开留痕把当日字数 / 时长算两遍。
        val distinct = records.distinctBy { it.dateKey }
        val totalChars = distinct.sumOf { it.chars }
        val totalActiveMs = distinct.sumOf { it.activeMs }
        val nightMs = distinct.sumOf { it.nightMs }
        val dayMs = distinct.sumOf { it.dayMs }

        return AggregateOutcome.Aggregated(
            totalDays = distinct.size,
            totalChars = totalChars,
            totalActiveMs = totalActiveMs,
            streakDays = longestStreak(distinct.map { it.dateKey }),
            nightMs = nightMs,
            dayMs = dayMs,
            days = distinct.sortedBy { it.dateKey },
        )
    }

    // ---- 内部实现 ----

    /** 速度：字数 / 有效分钟数；调用方须保证 charsRead > 0、effectiveMs > 0（上游已闸）。 */
    private fun paceOf(charsRead: Int, effectiveMs: Long): Double =
        charsRead.toDouble() / (effectiveMs.toDouble() / MS_PER_MINUTE)

    /**
     * 剩余时长区间：快端速度 = 名义速度 ×(1 + 带宽)，慢端 = 名义速度 ×(1 − 带宽)；
     * 剩余字数 0 时区间归零，不做除法。
     */
    private fun remainingEstimate(remainingChars: Int, pace: Double): RemainingEstimate {
        if (remainingChars == 0) {
            return RemainingEstimate(remainingChars = 0, lowMinutes = 0.0, highMinutes = 0.0)
        }
        val fastPace = pace * (1 + PACE_UNCERTAINTY)
        val slowPace = (pace * (1 - PACE_UNCERTAINTY)).coerceAtLeast(MIN_PACE_FLOOR)
        return RemainingEstimate(
            remainingChars = remainingChars,
            lowMinutes = remainingChars / fastPace,
            highMinutes = remainingChars / slowPace,
        )
    }

    /** 失真原因：时长过短 / 剔除占比过高分别写清，供上层回源标注。 */
    private fun skewedReason(
        effectiveMs: Long,
        excludedFraction: Double,
        instantTouches: Int,
        longPauses: Int,
    ): String {
        val parts = mutableListOf<String>()
        if (effectiveMs < MIN_EFFECTIVE_MS) {
            parts += "有效时长 $effectiveMs ms < 下限 $MIN_EFFECTIVE_MS ms，样本过短"
        }
        if (excludedFraction >= SKEWED_EXCLUDED_FRACTION) {
            val percent = (excludedFraction * 100).toInt()
            parts += "剔除间隔占比 $percent% ≥ ${(SKEWED_EXCLUDED_FRACTION * 100).toInt()}%" +
                "（误触 $instantTouches 条 / 停顿 $longPauses 条），速度易失真"
        }
        return parts.joinToString("；")
    }

    /**
     * 单日记录字段校验：合法返回 `null`，非法返回中文原因短句。
     *
     * 校验顺序：日期键空白 → ISO 日期可解析 → 字数 / 时长非负 → 昼夜时长不越界。
     */
    private fun validateDay(record: DayRecord): String? {
        if (record.dateKey.isBlank()) {
            return "日期键为空"
        }
        try {
            LocalDate.parse(record.dateKey)
        } catch (_: DateTimeParseException) {
            return "日期键「${record.dateKey}」非 ISO yyyy-MM-dd 格式"
        }
        if (record.chars < 0) {
            return "字数 ${record.chars} 为负"
        }
        if (record.activeMs < 0) {
            return "有效时长 ${record.activeMs} 为负"
        }
        if (record.nightMs < 0 || record.dayMs < 0) {
            return "夜间 / 日间时长为负（nightMs=${record.nightMs}, dayMs=${record.dayMs}）"
        }
        if (record.nightMs + record.dayMs > record.activeMs) {
            return "昼夜时长之和 ${record.nightMs + record.dayMs} ms 超过有效时长 ${record.activeMs} ms"
        }
        return null
    }

    /**
     * 最长连续阅读天数：解析 ISO 日期键后升序去重，相邻日差 1 计入同一段，日差 > 1 断开；
     * 单段返回 1，空列表返回 0（调用方已在记录空闸拒绝，此处兜底）。
     */
    private fun longestStreak(dateKeys: List<String>): Int {
        val dates = dateKeys.map { LocalDate.parse(it) }.distinct().sorted()
        if (dates.isEmpty()) return 0
        var best = 1
        var run = 1
        for (index in 1 until dates.size) {
            run = if (ChronoUnit.DAYS.between(dates[index - 1], dates[index]) == 1L) run + 1 else 1
            best = max(best, run)
        }
        return best
    }
}
