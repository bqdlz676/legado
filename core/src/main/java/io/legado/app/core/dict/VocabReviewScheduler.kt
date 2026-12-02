package io.legado.app.core.dict

import kotlin.math.roundToInt

/**
 * 生词本「间隔重复复习调度」纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：生字本里的字 / 词需要按遗忘节奏安排下一次复习——答得好间隔拉长、
 * 答得差退回重学、到点的条目按「久未复习优先」排成今日队列。本件把这条调度规则
 * 收成纯函数：条目状态与本次复习质量分进，下一次间隔 / 易度因子 / 到期时刻 /
 * 毕业与降级标记出；不联网、不读系统时钟、不持有可变状态，同输入两次调用逐项相等。
 *
 * 〔分工边界〕
 * - 本件只做**单条复习结算、到期队列排序、逾期与毕业判定**；不写库、不推通知、
 *   不做拼音 / 释义加工，也不碰 `core/compute`、`core/cache`、`core/annotate` 等既有目录。
 * - 时间一律由入参 `now`（epoch 毫秒）传入；生产侧接时钟端口，测试侧固定毫秒值。
 *
 * 〔规格回源常量〕出处 `docs/落文-规格切片/落文-原文-04-八项新功能.md`：
 * - [GRADUATE_REVIEW_COUNT]：切片第 31 行「复习一次 review_count++，5 次后自动
 *   mastered=1」；第 26 行查询条件 `review_count < 5` 互证。
 * - [OVERDUE_WINDOW_DAYS]：切片第 26 行 `last_reviewed < now - 7天`。
 * - [NOTIFY_MIN_COUNT]：切片第 26 行「如果有 ≥ 3 条 → 推通知」。
 * - 排序权重公式：切片第 31 行「距今天数 × (5 - review_count)，越久没复习排越前」。
 *
 * 〔兜底常量〕切片未给算法参数，下列取经典 SM-2 间隔重复算法的通行口径，取值理由
 * 逐条写在各常量 KDoc；改口径只改本件常量表，不在调用方散落魔法数。
 *
 * 〔边界口径〕sealed 结果态，禁 `null` / 静默降级 / 空白态：
 * - 质量分越界（不在 0..5）→ [ReviewPlan.InvalidQuality]；
 * - 上次复习时刻晚于当前时刻（时刻倒流）→ [ReviewPlan.ClockBackward]；
 * - 条目字段非法（空 id / 负间隔 / 负易度 / 负次数）→ [ReviewPlan.InvalidEntry]；
 * - 空生词本 → [ReviewQueue.Empty]；id 重复冲突 → [ReviewQueue.DuplicateIds]；
 * - 长期逾期一次补完：逾期天数只抬高队列权重，不并入新间隔；答对仍按当前节奏成长。
 */
object VocabReviewScheduler {

    /** 毕业所需复习次数：满本次结算后次数达到该值即毕业（切片 L31「5 次后 mastered=1」）。 */
    const val GRADUATE_REVIEW_COUNT: Int = 5

    /** 逾期窗口天数：距上次复习超过该天数即标逾期（切片 L26「now - 7天」）。 */
    const val OVERDUE_WINDOW_DAYS: Long = 7L

    /** 触发复习通知的最少待复习条数（切片 L26「≥ 3 条」）。 */
    const val NOTIFY_MIN_COUNT: Int = 3

    /** 兜底：新词 / 重学后的首次间隔（天）。理由：SM-2 首间隔 1 天，次日先验一次再拉长。 */
    const val FIRST_INTERVAL_DAYS: Int = 1

    /** 兜底：第二次复习后的间隔（天）。理由：SM-2 经典二间隔 6 天，先跨过一周再进复利成长。 */
    const val SECOND_INTERVAL_DAYS: Int = 6

    /** 兜底：易度因子初始值。理由：SM-2 通行默认 EF=2.5，代表中等记忆保持力。 */
    const val INITIAL_EASE: Double = 2.5

    /** 兜底：易度因子下限。理由：SM-2 通行下限 1.3，防止低保持力条目间隔长期不涨。 */
    const val MIN_EASE: Double = 1.3

    /** 兜底：易度因子上限。理由：SM-2 无硬性上限，此处封顶 2.6，防 EF 无限膨胀导致间隔跳脱可控区间。 */
    const val MAX_EASE: Double = 2.6

    /** 兜底：单条间隔上限（天）。理由：封顶 365 天，防间隔无限拉长变成永不复习。 */
    const val MAX_INTERVAL_DAYS: Int = 365

    /** 兜底：单日复习队列条数上限。理由：单日可完成量有限，超出条目留痕到次日，不硬塞给用户。 */
    const val DAILY_REVIEW_CAP: Int = 20

    /** 毫秒 / 天；内部时间换算唯一来源，不读时区与系统时钟。 */
    private const val MILLIS_PER_DAY: Long = 24L * 60L * 60L * 1000L

    /**
     * 结算单条复习：按本次质量分产出下一次复习计划。
     *
     * @param entry 生词条目快照；本函数不改入参
     * @param quality 本次复习质量分 0..5：0–2 降级重学，3 勉强通过，4 通过，5 完美
     * @param now 当前时刻（epoch 毫秒，调用方传入）
     * @return 四态之一：[ReviewPlan.Scheduled] / [ReviewPlan.InvalidQuality] /
     *         [ReviewPlan.ClockBackward] / [ReviewPlan.InvalidEntry]
     */
    fun planReview(entry: VocabEntry, quality: Int, now: Long): ReviewPlan {
        val entryProblem = validateEntry(entry)
        if (entryProblem != null) {
            return ReviewPlan.InvalidEntry(entryId = entry.id.ifBlank { null }, reason = entryProblem)
        }
        if (quality !in 0..5) {
            return ReviewPlan.InvalidQuality(quality = quality)
        }
        val last = entry.lastReviewedAt
        if (last != null && last > now) {
            return ReviewPlan.ClockBackward(lastReviewedAt = last, now = now)
        }

        val relapsed = quality <= 2
        // 重学后次数清零重新累计；通过 / 勉强通过则次数 +1（切片 L31：复习一次 review_count++）。
        val newReviewCount = if (relapsed) 0 else entry.reviewCount + 1
        val newEase = clampEase(entry.easeFactor + easeDelta(quality))
        val newInterval = nextInterval(entry.intervalDays, newEase, relapsed, quality == 3)
        val graduated = newReviewCount >= GRADUATE_REVIEW_COUNT
        val status = when {
            relapsed -> ReviewStatus.RELAPSED
            graduated -> ReviewStatus.GRADUATED
            entry.reviewCount == 0 -> ReviewStatus.LEARNING
            else -> ReviewStatus.REVIEWING
        }
        val dueAt = now + newInterval * MILLIS_PER_DAY

        return ReviewPlan.Scheduled(
            entryId = entry.id,
            newIntervalDays = newInterval,
            newEaseFactor = newEase,
            dueAt = dueAt,
            newReviewCount = newReviewCount,
            graduated = graduated,
            relapsed = relapsed,
            status = status,
        )
    }

    /**
     * 排今日复习队列：按遗忘曲线权重降序，并列时按锚点时刻升序、再按 id 字典序稳定排序。
     *
     * @param entries 生词条目快照序列；本函数不改入参
     * @param now 当前时刻（epoch 毫秒，调用方传入）
     * @param dailyCap 单日条数上限；小于 1 时回落到 [DAILY_REVIEW_CAP]
     * @return 三态之一：[ReviewQueue.Ready] / [ReviewQueue.Empty] / [ReviewQueue.DuplicateIds]
     */
    fun dueQueue(entries: List<VocabEntry>, now: Long, dailyCap: Int = DAILY_REVIEW_CAP): ReviewQueue {
        if (entries.isEmpty()) {
            return ReviewQueue.Empty(reason = "生词本为空，无条目可排")
        }
        val duplicates = entries.groupingBy { it.id }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return ReviewQueue.DuplicateIds(ids = duplicates)
        }

        val ranked = entries.map { entry ->
            val anchor = entry.lastReviewedAt ?: entry.createdAt
            val ageDays = ageDays(anchor, now)
            QueuedEntry(
                entry = entry,
                weight = reviewWeight(entry, now),
                ageDays = ageDays,
                overdue = now - anchor > OVERDUE_WINDOW_DAYS * MILLIS_PER_DAY,
                anchorAt = anchor,
            )
        }.sortedWith(
            compareByDescending<QueuedEntry> { it.weight }
                .thenBy { it.anchorAt }
                .thenBy { it.entry.id },
        )

        val cap = dailyCap.coerceAtLeast(1)
        val kept = ranked.take(cap)
        val overflowed = ranked.drop(cap).map { it.entry.id }
        return ReviewQueue.Ready(
            items = kept,
            trace = QueueTrace(overflowedIds = overflowed, dailyCap = cap),
        )
    }

    /**
     * 复习权重：距今天数 × (5 - review_count)（切片 L31 公式）。次数满 5 后因子触底为 0，
     * 已掌握条目沉到队尾；距今天数为负（时刻倒流）按 0 计，不产生负权重。
     */
    fun reviewWeight(entry: VocabEntry, now: Long): Double {
        val anchor = entry.lastReviewedAt ?: entry.createdAt
        val ageDays = ageDays(anchor, now)
        val factor = (GRADUATE_REVIEW_COUNT - entry.reviewCount).coerceAtLeast(0)
        return ageDays * factor
    }

    /** 是否达到通知条数阈值（切片 L26：≥3 条）。 */
    fun shouldNotify(dueCount: Int): Boolean = dueCount >= NOTIFY_MIN_COUNT

    /** 条目字段合法性：返回非法原因；合法返回 `null`。空 id / 负间隔 / 负易度 / 负次数均不猜默认值。 */
    private fun validateEntry(entry: VocabEntry): String? {
        if (entry.id.isBlank()) return "条目 id 为空"
        if (entry.createdAt < 0) return "首次入库时刻为负"
        if (entry.intervalDays < 0) return "当前间隔天数为负"
        if (entry.easeFactor <= 0.0) return "易度因子非正"
        if (entry.reviewCount < 0) return "复习次数为负"
        return null
    }

    /** 易度因子调整量（SM-2 通行公式：0.1 - (5-Q)·(0.08 + (5-Q)·0.02)），再夹到上下限。 */
    private fun easeDelta(quality: Int): Double {
        val miss = (5 - quality).toDouble()
        return 0.1 - miss * (0.08 + miss * 0.02)
    }

    private fun clampEase(ease: Double): Double = ease.coerceIn(MIN_EASE, MAX_EASE)

    /**
     * 下一次间隔：重学回首间隔；勉强通过不成长（保底首间隔）；新词首间隔 1 天、
     * 二次 6 天；其后按当前间隔 × 易度因子复利成长，封顶 [MAX_INTERVAL_DAYS]。
     */
    private fun nextInterval(current: Int, ease: Double, relapsed: Boolean, marginal: Boolean): Int {
        if (relapsed) return FIRST_INTERVAL_DAYS
        if (marginal) return current.coerceAtLeast(FIRST_INTERVAL_DAYS)
        if (current <= 0) return FIRST_INTERVAL_DAYS
        if (current == FIRST_INTERVAL_DAYS) return SECOND_INTERVAL_DAYS
        return (current * ease).roundToInt().coerceAtMost(MAX_INTERVAL_DAYS)
    }

    /** 距锚点时刻的天数；为负按 0 计（时刻倒流由入口态拦截，此处二次兜底）。 */
    private fun ageDays(anchor: Long, now: Long): Double =
        ((now - anchor).toDouble() / MILLIS_PER_DAY).coerceAtLeast(0.0)
}

/**
 * 生词条目快照（上游字典 / 生词本件落成后喂入调度器）。
 *
 * @param id 稳定条目 id；空串落 [ReviewPlan.InvalidEntry]
 * @param createdAt 首次入库时刻（epoch 毫秒）
 * @param lastReviewedAt 上次复习时刻；`null` 表示尚未复习过
 * @param intervalDays 当前间隔天数（天）；0 表示新词 / 待学
 * @param easeFactor 易度因子；初始取 [VocabReviewScheduler.INITIAL_EASE]
 * @param reviewCount 累计复习次数；满 [VocabReviewScheduler.GRADUATE_REVIEW_COUNT] 毕业
 * @param overdue 上游标注的逾期标记；本件另有按 7 天窗口的独立判定，二者不互相覆盖
 */
data class VocabEntry(
    val id: String,
    val createdAt: Long,
    val lastReviewedAt: Long?,
    val intervalDays: Int,
    val easeFactor: Double,
    val reviewCount: Int,
    val overdue: Boolean,
)

/**
 * 单条复习结算结论（sealed 四态；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 */
sealed interface ReviewPlan {

    /**
     * 结算成功态：新间隔 / 新易度 / 到期时刻 / 毕业与降级标记齐全。
     *
     * @param newIntervalDays 下一次间隔（天）
     * @param newEaseFactor 结算后易度因子，已夹到上下限
     * @param dueAt 下次到期时刻（epoch 毫秒）= now + 新间隔
     * @param newReviewCount 结算后累计复习次数；重学清零重来
     * @param graduated `true` 表示本次结算后达到毕业次数
     * @param relapsed `true` 表示本次质量分 ≤2，已降级重学
     * @param status 结算后所处学习阶段
     */
    data class Scheduled(
        val entryId: String,
        val newIntervalDays: Int,
        val newEaseFactor: Double,
        val dueAt: Long,
        val newReviewCount: Int,
        val graduated: Boolean,
        val relapsed: Boolean,
        val status: ReviewStatus,
    ) : ReviewPlan

    /** 质量分越界态：分值不在 0..5；不猜意图、不截断到边界。 */
    data class InvalidQuality(val quality: Int) : ReviewPlan

    /** 时刻倒流态：上次复习时刻晚于当前时刻；交上游核对时钟或脏数据。 */
    data class ClockBackward(val lastReviewedAt: Long, val now: Long) : ReviewPlan

    /** 条目字段非法态：逐条给原因；`entryId` 为空时记 `null` 供上游回查。 */
    data class InvalidEntry(val entryId: String?, val reason: String) : ReviewPlan
}

/** 学习阶段：新词学习中 / 保持复习 / 已毕业 / 降级重学。 */
enum class ReviewStatus {

    /** 尚未复习过的新词。 */
    LEARNING,

    /** 已进入间隔循环的保持复习。 */
    REVIEWING,

    /** 复习次数达到毕业阈值。 */
    GRADUATED,

    /** 本次答得差，已退回重学。 */
    RELAPSED,
}

/**
 * 复习队列结论（sealed 三态）。
 */
sealed interface ReviewQueue {

    /**
     * 队列就绪态：已按权重降序排好的今日条目 + 超上限留痕。
     *
     * @param items 今日队列；顺序即展示顺序
     * @param trace 超出单日上限的条目 id 与本次使用的上限
     */
    data class Ready(
        val items: List<QueuedEntry>,
        val trace: QueueTrace,
    ) : ReviewQueue

    /** 空生词本态：输入为空；带原因供上层提示，不返空 list 让展示层自行猜。 */
    data class Empty(val reason: String) : ReviewQueue

    /** id 重复冲突态：逐条列出重复 id；交上游按出处去重，不替选保留哪条。 */
    data class DuplicateIds(val ids: List<String>) : ReviewQueue
}

/** 队列中的单条条目：附权重、距今天数、逾期标记与锚点时刻，供排序与展示。 */
data class QueuedEntry(
    val entry: VocabEntry,
    val weight: Double,
    val ageDays: Double,
    val overdue: Boolean,
    val anchorAt: Long,
)

/** 队列留痕汇总：超出单日上限的条目不静默丢，凭 id 回源到次日队列。 */
data class QueueTrace(
    val overflowedIds: List<String>,
    val dailyCap: Int,
)
