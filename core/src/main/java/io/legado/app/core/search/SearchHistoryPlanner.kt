package io.legado.app.core.search

/**
 * 搜索「历史条目归并与展示分组」纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：搜索框下方要给用户看一份可回点的历史清单。原始素材是一串点击流——同词反复敲、
 * 数秒内连点、旧日记录、零结果查询、空白串或坏时刻；直接上屏会同词刷屏、老记录占位、坏数据
 * 混排。本件把点击流归并成展示用历史列表，每条淘汰记录连同原因逐条留痕，供上层渲染或落库。
 *
 * 〔分工边界〕只做去重归并、排序、淘汰与展示分组；不读索引、不抓召回 id、不做纠错与热词推荐。
 * 归一不重写：判定键由 [QueryNormalizer] 规整结果拼出（条目文本以控制符连接），不另立繁简 /
 * 全半角 / 大小写映射表。存储、时钟、网络、平台类型一律不出现：时间只从入参 `nowMillis` 取。
 *
 * 〔规章口径，逐条钉死〕
 * 1. 同一查询：**归一后相等**视为同一条；规整失败（空白 / 语法错 / 超长）不参与归并，按
 *    [EliminationReason.INVALID_QUERY] 淘汰。
 * 2. 排序：**时效优先的「频次 + 时效」混合序**。最后使用时刻降序 → 频次降序 → 归一键字典序
 *    升序 → 首见时刻升序兜底。不只按频次：历史首要诉求是「刚查过的在上面」，频次只抬同时段常搜词。
 * 3. 零结果：默认**不保留**。命中数 ≤ 0 且未点开结果 → [EliminationReason.ZERO_RESULT]；
 *    未命中但点开过结果视为有效使用，保留。
 * 4. 去抖窗口：同键相邻两次点击间隔 ≤ 窗口 → 合并为同一次使用，频次不累加，时刻取晚、命中数
 *    取大、点开取或；被吸收点击记 [EliminationReason.DEBOUNCED_MERGE] 并指向存活键。窗口外
 *    再次点击计新一次使用，频次 +1。
 * 5. 淘汰先后：非法数据 → 超期 → 零结果 → 超上限；命中多条原因时取最先命中的一条，不叠加。
 *
 * 〔边界口径〕空历史、单条、全同重复、十万条、超长查询、空 / 纯空白、时刻倒流或未来时刻、负
 * 命中数、上限 0、保留天数 0，全部走 sealed 显式分支或明确降级语义，禁抛异常、禁 `null` 兜底。
 *
 * 〔确定性〕纯函数：同输入两次调用逐字段一致；不读系统时钟、不联网、不依赖存储；无内部可变状态。
 */
object SearchHistoryPlanner {

    // ---- 参数常量（规格切片-13 搜索页未给历史条数 / 去抖 / 天数，以下均为兜底，取值理由见各条 KDoc） ----

    /** 默认保留历史条数上限。兜底：常见搜索框历史 10–30 条，取 20 折中；规格切片-13 未点名。 */
    const val DEFAULT_MAX_ENTRIES: Int = 20

    /** 默认去抖窗口（秒）。兜底：5 秒内重复提交 / 连点视为同一次检索；重试通常发生在数秒内。 */
    const val DEFAULT_DEBOUNCE_WINDOW_SECONDS: Long = 5

    /** 默认保留天数。兜底：30 天滚动历史，超出即超期淘汰；规格未点名，按常见滚动周期取一月。 */
    const val DEFAULT_RETENTION_DAYS: Int = 30

    /** 一天的毫秒数；保留天数与「今日 / 本周」分组带宽共用，禁止散落魔法数。 */
    private const val DAY_MILLIS: Long = 86_400_000

    /** 「本周」分组带宽：7 天；超过 7 天归入「更早」。兜底口径，与保留天数相互独立。 */
    private const val WEEK_MILLIS: Long = 7 * DAY_MILLIS

    /** 归一键内条目间分隔符：不可见控制符，不会与检索词面字符碰撞。 */
    private const val KEY_SEPARATOR: String = "␟"

    /** 去抖窗口入参（秒）折算毫秒的换算系数。 */
    private const val MILLIS_PER_SECOND: Long = 1_000

    /**
     * 归并入口：把历史点击流规划成展示用历史清单 + 逐条留痕的淘汰明细。
     *
     * @param clicks 历史点击流；顺序按上游上报即可，内部按时刻重排，不依赖输入有序
     * @param maxEntries 保留条数上限；0 一条不留（全部超上限淘汰），< 0 非法配置
     * @param debounceWindowSeconds 去抖窗口（秒）；< 0 非法配置
     * @param retentionDays 保留天数；0 不留任何历史（全部超期淘汰），< 0 非法配置
     * @param nowMillis 当前时刻（毫秒，epoch 口径）；唯一时间来源，不读系统时钟
     * @return [HistoryPlanResult.Planned] / [HistoryPlanResult.EmptyHistory] / [HistoryPlanResult.InvalidConfig]
     */
    fun plan(
        clicks: List<HistoryClick>,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        debounceWindowSeconds: Long = DEFAULT_DEBOUNCE_WINDOW_SECONDS,
        retentionDays: Int = DEFAULT_RETENTION_DAYS,
        nowMillis: Long,
    ): HistoryPlanResult {
        // 配置非法：上限 / 窗口 / 天数为负属上层坏参数，显式拒绝，不夹取兜底。
        if (maxEntries < 0) {
            return HistoryPlanResult.InvalidConfig(
                "历史条数上限非法：maxEntries=$maxEntries（须 ≥ 0）",
            )
        }
        if (debounceWindowSeconds < 0) {
            return HistoryPlanResult.InvalidConfig(
                "去抖窗口非法：debounceWindowSeconds=$debounceWindowSeconds（须 ≥ 0 秒）",
            )
        }
        if (retentionDays < 0) {
            return HistoryPlanResult.InvalidConfig(
                "保留天数非法：retentionDays=$retentionDays（须 ≥ 0 天）",
            )
        }

        // 空历史：与「有点击但全部被淘汰」区分开，上层可分别展示空态与「无可用历史」。
        if (clicks.isEmpty()) {
            return HistoryPlanResult.EmptyHistory("点击流为空，无历史条目可供规划")
        }

        val debounceWindowMillis = debounceWindowSeconds * MILLIS_PER_SECOND
        val eliminated = mutableListOf<EliminatedEntry>()
        val grouped = LinkedHashMap<String, MutableList<ValidClick>>()

        // 第一遍：逐条校验 + 归一键生成；非法点击当场落淘汰明细，不进入归并池。
        clicks.forEachIndexed { index, click ->
            when (val verdict = validateClick(click, nowMillis)) {
                is ClickVerdict.Invalid -> eliminated += verdict.eliminated(index)
                is ClickVerdict.Valid -> grouped
                    .getOrPut(verdict.click.normalizedKey) { mutableListOf() }
                    .add(verdict.click)
            }
        }

        // 第二遍：同键内按时刻升序走去抖合并；被吸收的重复点击记 DEBOUNCED_MERGE。
        val merged = mutableListOf<MergedEntry>()
        grouped.forEach { (key, bucket) ->
            mergeBucket(key, bucket, debounceWindowMillis, eliminated, merged)
        }

        // 第三遍：超期 → 零结果，两道淘汰按固定先后顺序判定。
        val survivors = mutableListOf<MergedEntry>()
        val cutoffMillis = nowMillis - retentionDays * DAY_MILLIS
        for (entry in merged) {
            when {
                entry.lastUsedAtMillis <= cutoffMillis -> eliminated += entry.eliminated(
                    reason = EliminationReason.OUTDATED,
                    detail = "最后使用时刻 ${entry.lastUsedAtMillis} 早于保留截止 $cutoffMillis" +
                        "（保留 ${retentionDays} 天）",
                )
                entry.hitCount <= 0 && !entry.openedResult -> eliminated += entry.eliminated(
                    reason = EliminationReason.ZERO_RESULT,
                    detail = "命中数 ${entry.hitCount} 且未点开结果，零结果查询不保留",
                )
                else -> survivors += entry
            }
        }

        // 定序：最后使用时刻降序 → 频次降序 → 归一键字典序升序 → 首见时刻升序（稳定兜底）。
        survivors.sortWith(
            compareByDescending<MergedEntry> { it.lastUsedAtMillis }
                .thenByDescending { it.frequency }
                .thenByDescending { it.hitCount }
                .thenBy { it.normalizedKey }
                .thenBy { it.firstSeenMillis },
        )

        // 超上限截断：上限 0 时全部淘汰；丢弃项整体留痕，不静默丢。
        val kept: List<MergedEntry>
        if (survivors.size > maxEntries) {
            kept = survivors.take(maxEntries)
            survivors.drop(maxEntries).forEachIndexed { offset, entry ->
                eliminated += entry.eliminated(
                    reason = EliminationReason.EXCEEDS_LIMIT,
                    detail = "归并排序后第 ${maxEntries + offset + 1} 条超上限 $maxEntries",
                )
            }
        } else {
            kept = survivors
        }

        val entries = kept.map { it.toEntry(nowMillis) }
        return HistoryPlanResult.Planned(entries = entries, eliminated = eliminated)
    }

    /** 单条点击校验结论：合法带归一键，非法带淘汰明细工厂。 */
    private sealed interface ClickVerdict {
        data class Valid(val click: ValidClick) : ClickVerdict
        data class Invalid(val click: HistoryClick, val reason: EliminationReason, val detail: String) : ClickVerdict
    }

    /** 校验通过的点击：归一键已生成，时刻 / 命中数 / 来源页均已过关。 */
    private data class ValidClick(
        val query: String,
        val normalizedKey: String,
        val timestampMillis: Long,
        val hitCount: Int,
        val openedResult: Boolean,
        val sourcePage: String,
    )

    /** 归并后的候选条目：频次为窗口外的独立使用次数，时刻 / 命中数 / 点开状态已聚合。 */
    private data class MergedEntry(
        val query: String,
        val normalizedKey: String,
        val frequency: Int,
        val firstSeenMillis: Long,
        val lastUsedAtMillis: Long,
        val hitCount: Int,
        val openedResult: Boolean,
        val sourcePage: String,
    ) {
        /** 候选条目转展示条目；分组标签按最后使用时刻相对当前时刻的年龄落档。 */
        fun toEntry(nowMillis: Long): HistoryEntry {
            val ageMillis = nowMillis - lastUsedAtMillis
            val group = when {
                ageMillis < DAY_MILLIS -> HistoryGroup.TODAY
                ageMillis < WEEK_MILLIS -> HistoryGroup.WEEK
                else -> HistoryGroup.OLDER
            }
            return HistoryEntry(
                query = query,
                normalizedKey = normalizedKey,
                frequency = frequency,
                lastUsedAtMillis = lastUsedAtMillis,
                hitCount = hitCount,
                openedResult = openedResult,
                sourcePage = sourcePage,
                group = group,
            )
        }

        /** 候选条目落淘汰明细工厂；归一键随条目保留供上层回溯并入对象。 */
        fun eliminated(reason: EliminationReason, detail: String): EliminatedEntry =
            EliminatedEntry(
                query = query,
                normalizedKey = normalizedKey,
                timestampMillis = lastUsedAtMillis,
                reason = reason,
                detail = detail,
                mergedIntoKey = null,
            )
    }

    /** 逐条校验：时刻越界、命中数为负先于归一判定；归一失败按非法查询留痕。 */
    private fun validateClick(click: HistoryClick, nowMillis: Long): ClickVerdict {
        if (click.timestampMillis < 0 || click.timestampMillis > nowMillis) {
            return ClickVerdict.Invalid(
                click = click,
                reason = EliminationReason.INVALID_DATA,
                detail = "时刻越界：timestampMillis=${click.timestampMillis}，当前时刻 $nowMillis",
            )
        }
        if (click.hitCount < 0) {
            return ClickVerdict.Invalid(
                click = click,
                reason = EliminationReason.INVALID_DATA,
                detail = "命中数为负：hitCount=${click.hitCount}，须 ≥ 0",
            )
        }

        when (val normalized = QueryNormalizer.normalize(click.query)) {
            is QueryNormalizeResult.Normalized -> {
                val key = normalized.entries.joinToString(KEY_SEPARATOR) { it.text }
                return ClickVerdict.Valid(
                    ValidClick(
                        query = click.query.trim(),
                        normalizedKey = key,
                        timestampMillis = click.timestampMillis,
                        hitCount = click.hitCount,
                        openedResult = click.openedResult,
                        sourcePage = click.sourcePage,
                    ),
                )
            }
            is QueryNormalizeResult.Empty -> return ClickVerdict.Invalid(
                click = click,
                reason = EliminationReason.INVALID_QUERY,
                detail = "空白查询：${normalized.reason}",
            )
            is QueryNormalizeResult.SyntaxError -> return ClickVerdict.Invalid(
                click = click,
                reason = EliminationReason.INVALID_QUERY,
                detail = "语法错误：${normalized.message}（位置 ${normalized.openingIndex}）",
            )
            is QueryNormalizeResult.Overflow -> return ClickVerdict.Invalid(
                click = click,
                reason = EliminationReason.INVALID_QUERY,
                detail = "超长 / 超限：${normalized.detail}",
            )
        }
    }

    /** 同键归并：时刻升序扫描；窗口内并入当前使用（频次不累加，取晚 / 取大 / 取或），窗口外新开使用。 */
    private fun mergeBucket(
        key: String,
        bucket: List<ValidClick>,
        debounceWindowMillis: Long,
        eliminated: MutableList<EliminatedEntry>,
        merged: MutableList<MergedEntry>,
    ) {
        val ordered = bucket.sortedWith(
            compareBy<ValidClick> { it.timestampMillis }.thenBy { it.normalizedKey },
        )
        var current: MergedEntry? = null
        for (click in ordered) {
            val seed = current
            when {
                seed == null -> current = MergedEntry(
                    query = click.query,
                    normalizedKey = key,
                    frequency = 1,
                    firstSeenMillis = click.timestampMillis,
                    lastUsedAtMillis = click.timestampMillis,
                    hitCount = click.hitCount,
                    openedResult = click.openedResult,
                    sourcePage = click.sourcePage,
                )
                click.timestampMillis - seed.lastUsedAtMillis <= debounceWindowMillis -> {
                    eliminated += EliminatedEntry(
                        query = click.query,
                        normalizedKey = key,
                        timestampMillis = click.timestampMillis,
                        reason = EliminationReason.DEBOUNCED_MERGE,
                        detail = "距上一使用 ${click.timestampMillis - seed.lastUsedAtMillis}ms，" +
                            "在去抖窗口 ${debounceWindowMillis}ms 内，并入同一次使用",
                        mergedIntoKey = key,
                    )
                    current = seed.copy(
                        lastUsedAtMillis = click.timestampMillis,
                        hitCount = maxOf(seed.hitCount, click.hitCount),
                        openedResult = seed.openedResult || click.openedResult,
                        sourcePage = click.sourcePage,
                        query = click.query,
                    )
                }
                else -> {
                    // 窗口外再次点击：同一归一键新开一次独立使用，频次 +1，仍并入同一条展示条目，
                    // 不把同键拆成两条；命中数取大、点开取或，首见时刻保留最早一次。
                    current = seed.copy(
                        frequency = seed.frequency + 1,
                        firstSeenMillis = seed.firstSeenMillis,
                        lastUsedAtMillis = click.timestampMillis,
                        hitCount = maxOf(seed.hitCount, click.hitCount),
                        openedResult = seed.openedResult || click.openedResult,
                        sourcePage = click.sourcePage,
                        query = click.query,
                    )
                }
            }
        }
        current?.let { merged += it }
    }

    /** 非法点击转淘汰明细工厂（与候选条目工厂分列：非法记录不带归一键之外的聚合字段）。 */
    private fun ClickVerdict.Invalid.eliminated(index: Int): EliminatedEntry = EliminatedEntry(
        query = click.query,
        normalizedKey = null,
        timestampMillis = click.timestampMillis,
        reason = reason,
        detail = "第 ${index + 1} 条点击：$detail",
        mergedIntoKey = null,
    )
}

/**
 * 规划结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface HistoryPlanResult {

    /**
     * 规划成功态：展示用历史清单（已归并 / 排序 / 分组 / 截断）+ 全部淘汰明细（逐条带原因）。
     *
     * @param entries 展示清单；顺序即上屏顺序，同输入两次调用一致
     * @param eliminated 被淘汰条目；含超上限 / 超期 / 去抖合并 / 零结果 / 非法查询 / 非法数据
     */
    data class Planned(
        val entries: List<HistoryEntry>,
        val eliminated: List<EliminatedEntry>,
    ) : HistoryPlanResult

    /** 空历史态：输入点击流为空；与「有点击但全部淘汰」区分，上层可分别上空态。 */
    data class EmptyHistory(val reason: String) : HistoryPlanResult

    /** 非法配置态：上限 / 窗口 / 天数为负；带非空原因，不夹取兜底。 */
    data class InvalidConfig(val reason: String) : HistoryPlanResult
}

/**
 * 一条历史点击流原始记录（纯数据，不含任何存储或平台类型）。
 *
 * @param query 用户原始检索串；允许空白 / 超长，非法形态在规划时按淘汰分支留痕
 * @param timestampMillis 点击时刻（毫秒，epoch 口径）；由上游时钟注入，本件不读系统时钟
 * @param hitCount 本次检索命中数；负值属坏数据，按非法数据淘汰
 * @param openedResult 是否点开过结果；零结果判定与该标志联合使用
 * @param sourcePage 来源页面标识（如输入框 / 书签回跳）；纯展示留痕，不参与归并判定
 */
data class HistoryClick(
    val query: String,
    val timestampMillis: Long,
    val hitCount: Int,
    val openedResult: Boolean,
    val sourcePage: String,
)

/**
 * 一条展示用历史条目。
 *
 * @param query 上屏词面：取该归一键最近一次使用的原始串（首尾空白已裁）
 * @param normalizedKey 归一后判定键；同键条目已归并为一条
 * @param frequency 独立使用次数（去抖窗口内的重复点击不累加）
 * @param lastUsedAtMillis 最后使用时刻（毫秒）；排序主键
 * @param hitCount 聚合后的命中数（窗口内取较大者）
 * @param openedResult 聚合后是否点开过结果（窗口内取或）
 * @param sourcePage 最近一次使用的来源页面
 * @param group 展示分组标签（今日 / 本周 / 更早），按最后使用时刻相对当前时刻落档
 */
data class HistoryEntry(
    val query: String,
    val normalizedKey: String,
    val frequency: Int,
    val lastUsedAtMillis: Long,
    val hitCount: Int,
    val openedResult: Boolean,
    val sourcePage: String,
    val group: HistoryGroup,
)

/**
 * 一条被淘汰的历史记录；原因封闭枚举，明细非空，供上层留痕或回查。
 *
 * @param mergedIntoKey 去抖合并并入的存活归一键；其余原因为 `null`
 */
data class EliminatedEntry(
    val query: String,
    val normalizedKey: String?,
    val timestampMillis: Long,
    val reason: EliminationReason,
    val detail: String,
    val mergedIntoKey: String?,
)

/** 淘汰原因封闭枚举；新增原因必须同步更新规划顺序与单测覆盖。 */
enum class EliminationReason {
    /** 归并排序后超出条数上限，尾部条目被截断。 */
    EXCEEDS_LIMIT,

    /** 最后使用时刻早于保留截止时刻，超期淘汰。 */
    OUTDATED,

    /** 去抖窗口内的重复点击，并入同一次使用。 */
    DEBOUNCED_MERGE,

    /** 命中数 ≤ 0 且未点开结果，零结果查询不保留。 */
    ZERO_RESULT,

    /** 规整失败：空白 / 语法错 / 超长超限，不构成可检索查询。 */
    INVALID_QUERY,

    /** 坏数据：时刻越界（负时刻 / 晚于当前时刻）或命中数为负。 */
    INVALID_DATA,
}

/** 展示分组标签；按最后使用时刻相对当前时刻的年龄落档，与保留天数相互独立。 */
enum class HistoryGroup(val wire: String) {
    /** 24 小时之内使用过。 */
    TODAY("今日"),

    /** 24 小时至 7 天之间使用过。 */
    WEEK("本周"),

    /** 超过 7 天使用过。 */
    OLDER("更早"),
}
