package io.legado.app.core.stats

import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 回顾卡片展示档：主 / 次 / 隐藏。三档封顶（样板 P2 一屏一焦点）；主档恒不超过
 * [MonthlyReviewComposer.PRIMARY_CAP] 段，不达门槛的段落隐藏并走兜底文案键。
 */
enum class ReviewTier {
    /** 主档：当月最值得上屏的焦点数字，段数封顶。 */
    PRIMARY,

    /** 次档：达门槛但不进焦点的补充数字，排主档之后。 */
    SECONDARY,

    /** 隐藏档：缺失 / 不达门槛 / 越界；段仍在列表里持兜底键，渲染层按档隐藏数值。 */
    HIDDEN,
}

/**
 * 与上月同口径的环比方向。上月同维度缺失（或新用户无历史）时禁止拿 0 当基准硬算涨跌，
 * [NO_COMPARISON] 是显式分支，调用侧不得再当成持平渲染。
 */
enum class ReviewDirection {
    /** 本月 > 上月（上月为真实上报值，含真实上报的 0）。 */
    UP,

    /** 本月 < 上月。 */
    DOWN,

    /** 本月与上月同口径数值相等。 */
    FLAT,

    /** 无对比：上月整份缺失、上月同维度缺失，或调用方标注新用户。 */
    NO_COMPARISON,
}

/**
 * 回顾卡片八个可编排维度；枚举顺序即主档挑选的权重序（时长 → 读完 → 连续 → 覆盖 →
 * 在读 → 摘录 → 书签 → 夜读占比）。
 *
 * @param sectionKey 段键，渲染层定位槽位用，禁改字
 * @param metricTextKey 达门槛时的正常文案键
 * @param fallbackTextKey 缺失 / 不达门槛 / 越界时的兜底文案键
 * @param unit 上屏单位；夜读占比单位为百分号
 */
enum class ReviewDimension(
    val sectionKey: String,
    val metricTextKey: String,
    val fallbackTextKey: String,
    val unit: String,
) {
    /** 本月阅读时长（入参口径：分钟）。 */
    MINUTES("review.section.minutes", "review.metric.minutes", "review.fallback.minutes", "小时"),

    /** 本月读完本数。 */
    FINISHED("review.section.finished", "review.metric.finished", "review.fallback.finished", "本"),

    /** 最长连续阅读天数。 */
    STREAK("review.section.streak", "review.metric.streak", "review.fallback.streak", "天"),

    /** 本月覆盖到的书籍数。 */
    COVERED("review.section.covered", "review.metric.covered", "review.fallback.covered", "本"),

    /** 本月在读本数。 */
    READING("review.section.reading", "review.metric.reading", "review.fallback.reading", "本"),

    /** 摘录条数。 */
    QUOTES("review.section.quotes", "review.metric.quotes", "review.fallback.quotes", "条"),

    /** 书签条数。 */
    BOOKMARKS("review.section.bookmarks", "review.metric.bookmarks", "review.fallback.bookmarks", "条"),

    /** 夜间阅读占比（入参口径：0.0–1.0 的小数）。 */
    NIGHT("review.section.night", "review.metric.night", "review.fallback.night", "%"),
}

/**
 * 当月（或上月）八个维度统计入参；每项均可缺失，缺失传 null，禁止用 0 冒充缺失。
 * 负值 / 占比越界按脏数据留痕并落兜底，不抛异常。
 */
data class MonthlyStats(
    val minutesRead: Long? = null,
    val booksFinished: Int? = null,
    val booksReading: Int? = null,
    val longestStreakDays: Int? = null,
    val quoteCount: Int? = null,
    val bookmarkCount: Int? = null,
    val nightShare: Double? = null,
    val booksCovered: Int? = null,
)

/**
 * 一条回顾取段（不可变纯数据）。兜底段 [numericValue] 为 null、[formattedValue] 为空串，
 * 渲染层不得再取默认 0。
 *
 * @param dimension 所属维度，权重序与段键以此为准
 * @param tier 展示档：主 / 次 / 隐藏
 * @param textKey 本段文案键；达门槛用正常键，否则用兜底键
 * @param needsFallback true = 本段缺失 / 不达门槛 / 越界，必须走兜底文案
 * @param comparison 与上月同口径的环比方向
 */
data class ReviewSection(
    val dimension: ReviewDimension,
    val sectionKey: String,
    val numericValue: Double?,
    val unit: String,
    val tier: ReviewTier,
    val textKey: String,
    val needsFallback: Boolean,
    val comparison: ReviewDirection,
    val formattedValue: String,
)

/** 单条编排留痕：缺失、不达门槛、越界脏数据、参考月畸形分别留痕，不允许静默丢弃。 */
data class ReviewTrace(
    val kind: String,
    val detail: String,
)

/**
 * 编排结论四态：正常 / 部分缺失 / 全部缺失 / 不可受理。sealed 而非抛异常 / 返回 null，
 * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
 */
sealed interface ReviewVerdict {

    /** 正常态：八个维度全部有上报值（是否达门槛另由展示档判定）。 */
    data object Normal : ReviewVerdict

    /** 部分缺失态：至少一个维度为 null，但仍有维度有上报值。 */
    data class PartialMissing(val missing: List<ReviewDimension>) : ReviewVerdict

    /** 全部缺失态：八个维度均为 null；整卡降级为引导开始阅读。 */
    data object AllMissing : ReviewVerdict

    /** 不可受理态：月份结构级非法；整批中止，不出取段。 */
    data class Invalid(val reason: String) : ReviewVerdict
}

/**
 * 月度阅读回顾编排结果（不可变）。
 *
 * @param sections 取段列表；正常 / 部分缺失态按枚举权重序排八段，隐藏段持兜底键；
 *                 整卡降级时为最小引导段集（一段）；不可受理态为空列表
 * @param sectionCount 列表长度，与 [sections] 逐项相等
 * @param isOnboardingDegraded true = 无任何达门槛段，整卡降级为「引导开始阅读」
 * @param cardTextKey 卡级文案键：正常卡标题键或引导卡标题键
 */
data class MonthlyReviewResult(
    val monthKey: String,
    val sections: List<ReviewSection>,
    val sectionCount: Int,
    val isOnboardingDegraded: Boolean,
    val cardTextKey: String,
    val verdict: ReviewVerdict,
    val traces: List<ReviewTrace>,
)

/**
 * 月度阅读回顾编排纯函数内核：当月各维度可选统计 → 回顾卡片取段列表（数值 + 展示档 +
 * 文案键 + 单位 + 兜底标记 + 环比方向）+ 空数据兜底 + 排序。
 *
 * 为什么是纯对象：不读系统时钟、不读网络、不读文件、不持有可变状态；月份由入参给定，
 * 「未来月份」判定所需参考月也由调用方注入；同一份输入两次调用逐项相等。
 *
 * 〔分工边界〕本件只做编排：哪些数字达门槛上屏、落哪一档、用哪条文案键、环比标什么方向；
 * 不做统计累计（归 `core/stats` 既有周累计 / 分箱件），不生成图片、不持颜色与动效参数，
 * 不引任何 UI 类型。
 *
 * 〔规格回源〕`docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:54-61` 年报指标给出
 * 「年度阅读 x 本书、累计 xx 小时、最常读时段、批注 / 点击量」指标族；月度回顾是同一指标
 * 族的月口径编排。切片未给月度门槛与档位，下列阈值均为本件兜底口径，报告门槛表逐条标注理由。
 */
object MonthlyReviewComposer {

    /** 正常卡标题文案键。 */
    const val CARD_TITLE_KEY: String = "review.card.title"

    /** 引导卡标题文案键（整卡降级时使用）。 */
    const val ONBOARDING_TITLE_KEY: String = "review.onboarding.title"

    /** 引导卡行动句文案键（最小引导段使用）。 */
    const val ONBOARDING_CTA_KEY: String = "review.onboarding.cta"

    /** 兜底门槛：阅读分钟不足此值不上屏（不足半小时渲染成 0.xx 小时失落感强）。 */
    private const val MIN_DISPLAY_MINUTES: Long = 30L

    /** 兜底门槛：读完本数 ≥1 才上屏。 */
    private const val MIN_DISPLAY_FINISHED: Int = 1

    /** 兜底门槛：连续天数 ≥2 才上屏（单日不构成「连续」语义）。 */
    private const val MIN_DISPLAY_STREAK: Int = 2

    /** 兜底门槛：覆盖书籍 ≥1 才上屏。 */
    private const val MIN_DISPLAY_COVERED: Int = 1

    /** 兜底门槛：在读本数 ≥1 才上屏。 */
    private const val MIN_DISPLAY_READING: Int = 1

    /** 兜底门槛：摘录 ≥3 条才上屏（1–2 条属零星标记，不进回顾焦点）。 */
    private const val MIN_DISPLAY_QUOTES: Int = 3

    /** 兜底门槛：书签 ≥3 条才上屏。 */
    private const val MIN_DISPLAY_BOOKMARKS: Int = 3

    /** 兜底门槛：夜间占比 ≥20% 才上屏（低于此值「夜读型」定性不成立）。 */
    private const val MIN_DISPLAY_NIGHT_SHARE: Double = 0.20

    /** 时长格式阈值：超过 100 小时用整数小时，否则保留两位小数。 */
    private const val INTEGER_HOUR_THRESHOLD: Double = 100.0

    /** 小时两位小数位数；超过阈值时改用整数。 */
    private const val HOUR_DECIMALS: Int = 2

    /** 主档段数封顶：一屏一焦点。 */
    private const val PRIMARY_CAP: Int = 3

    /** 月份键格式：`yyyy-MM`，月份 01–12。 */
    private val MONTH_KEY_REGEX: Regex = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")

    private const val REASON_BLANK_MONTH: String = "月份字符串为空"
    private const val REASON_MALFORMED_MONTH: String = "月份格式非法，应为 yyyy-MM（01–12）"
    private const val REASON_FUTURE_MONTH: String = "月份晚于调用方注入的参考月"

    /**
     * 编排入口。
     *
     * @param monthKey 月份键，形如 `2026-11`；空串 / 格式非法 / 晚于参考月落 [ReviewVerdict.Invalid]
     * @param current 当月八个维度统计，每项可缺失
     * @param previous 上月同维度统计；整份缺失时所有环比为 [ReviewDirection.NO_COMPARISON]
     * @param isNewUser 新用户（无历史）；true 时忽略上月入参，全部环比标无对比
     * @param referenceMonthKey 调用方注入的参考月键（时钟由外层端口提供）；为空则不做未来月判定，
     *                          格式畸形时留痕并跳过判定，不抛异常
     */
    fun compose(
        monthKey: String,
        current: MonthlyStats,
        previous: MonthlyStats? = null,
        isNewUser: Boolean = false,
        referenceMonthKey: String? = null,
    ): MonthlyReviewResult {
        val traces = mutableListOf<ReviewTrace>()

        if (monthKey.isBlank()) {
            return invalidResult(monthKey, REASON_BLANK_MONTH, traces)
        }
        if (!MONTH_KEY_REGEX.matches(monthKey)) {
            return invalidResult(monthKey, REASON_MALFORMED_MONTH, traces)
        }
        if (!referenceMonthKey.isNullOrBlank()) {
            if (!MONTH_KEY_REGEX.matches(referenceMonthKey)) {
                traces += ReviewTrace("reference-malformed", "参考月键格式畸形，跳过未来月判定：$referenceMonthKey")
            } else if (monthKey > referenceMonthKey) {
                return invalidResult(monthKey, REASON_FUTURE_MONTH, traces)
            }
        }

        val plans = ReviewDimension.values().map { dimension ->
            planDimension(dimension, current, previous, isNewUser, traces)
        }
        val missing = plans.filter { it.value == null }.map { it.dimension }
        val eligible = plans.filter { it.eligible }
        val tiered = assignTiers(eligible)
        val sections = plans.map { plan -> plan.toSection(tiered[plan.dimension] ?: ReviewTier.HIDDEN) }

        val verdict = when {
            missing.size == ReviewDimension.values().size -> ReviewVerdict.AllMissing
            missing.isEmpty() -> ReviewVerdict.Normal
            else -> ReviewVerdict.PartialMissing(missing)
        }

        // 整卡降级为引导段：仅「全部缺失」或「全量上报但全部低于门槛（Normal 且无达门槛段）」；
        // 部分缺失态仍保留八个隐藏兜底段，供渲染层按档隐藏数值，不得整卡收成单段。
        val collapseToOnboarding = verdict is ReviewVerdict.AllMissing ||
            (verdict is ReviewVerdict.Normal && eligible.isEmpty())
        if (collapseToOnboarding) {
            val onboardingSection = ReviewSection(
                dimension = ReviewDimension.MINUTES,
                sectionKey = "review.section.onboarding",
                numericValue = null,
                unit = "",
                tier = ReviewTier.HIDDEN,
                textKey = ONBOARDING_CTA_KEY,
                needsFallback = true,
                comparison = ReviewDirection.NO_COMPARISON,
                formattedValue = "",
            )
            return MonthlyReviewResult(
                monthKey = monthKey,
                sections = listOf(onboardingSection),
                sectionCount = 1,
                isOnboardingDegraded = true,
                cardTextKey = ONBOARDING_TITLE_KEY,
                verdict = verdict,
                traces = traces,
            )
        }

        return MonthlyReviewResult(
            monthKey = monthKey,
            sections = sections,
            sectionCount = sections.size,
            isOnboardingDegraded = false,
            cardTextKey = CARD_TITLE_KEY,
            verdict = verdict,
            traces = traces,
        )
    }

    /** 单维度编排计划：数值、是否达门槛、格式化文案、环比方向与留痕。 */
    private class DimensionPlan(
        val dimension: ReviewDimension,
        val value: Double?,
        val eligible: Boolean,
        val formattedValue: String,
        val comparison: ReviewDirection,
    ) {
        fun toSection(tier: ReviewTier): ReviewSection = ReviewSection(
            dimension = dimension,
            sectionKey = dimension.sectionKey,
            numericValue = value,
            unit = dimension.unit,
            tier = tier,
            textKey = if (eligible) dimension.metricTextKey else dimension.fallbackTextKey,
            needsFallback = !eligible,
            comparison = comparison,
            formattedValue = formattedValue,
        )
    }

    /** 逐维度取数、判门槛、定环比；缺失与脏数据分别留痕，不抛异常、不返 null。 */
    private fun planDimension(
        dimension: ReviewDimension,
        current: MonthlyStats,
        previous: MonthlyStats?,
        isNewUser: Boolean,
        traces: MutableList<ReviewTrace>,
    ): DimensionPlan {
        val rawCurrent = valueOf(dimension, current)
        val rawPrevious = previous?.let { valueOf(dimension, it) }
        val comparison = compareDirection(rawCurrent, rawPrevious, isNewUser)

        if (rawCurrent == null) {
            traces += ReviewTrace("missing", "${dimension.sectionKey} 当月缺失，落兜底键 ${dimension.fallbackTextKey}")
            return DimensionPlan(dimension, null, false, "", comparison)
        }

        val eligible = eligibility(dimension, rawCurrent)
        if (!eligible) {
            traces += ReviewTrace("below-threshold", "${dimension.sectionKey} 上报 $rawCurrent 未达门槛，落兜底键 ${dimension.fallbackTextKey}")
        }
        val formatted = if (eligible) formatValue(dimension, rawCurrent) else ""
        return DimensionPlan(dimension, rawCurrent, eligible, formatted, comparison)
    }

    /** 取维度数值；字段为 null 返回 null，不把 0 当缺失，也不把缺失当 0。 */
    private fun valueOf(dimension: ReviewDimension, stats: MonthlyStats): Double? = when (dimension) {
        ReviewDimension.MINUTES -> stats.minutesRead?.toDouble()
        ReviewDimension.FINISHED -> stats.booksFinished?.toDouble()
        ReviewDimension.STREAK -> stats.longestStreakDays?.toDouble()
        ReviewDimension.COVERED -> stats.booksCovered?.toDouble()
        ReviewDimension.READING -> stats.booksReading?.toDouble()
        ReviewDimension.QUOTES -> stats.quoteCount?.toDouble()
        ReviewDimension.BOOKMARKS -> stats.bookmarkCount?.toDouble()
        ReviewDimension.NIGHT -> stats.nightShare
    }

    /** 门槛判定：负值 / 占比越界与低于门槛分别留痕类别；返回是否达门槛。 */
    private fun eligibility(dimension: ReviewDimension, value: Double): Boolean = when (dimension) {
        ReviewDimension.MINUTES -> value >= MIN_DISPLAY_MINUTES.toDouble()
        ReviewDimension.FINISHED -> value >= MIN_DISPLAY_FINISHED.toDouble()
        ReviewDimension.STREAK -> value >= MIN_DISPLAY_STREAK.toDouble()
        ReviewDimension.COVERED -> value >= MIN_DISPLAY_COVERED.toDouble()
        ReviewDimension.READING -> value >= MIN_DISPLAY_READING.toDouble()
        ReviewDimension.QUOTES -> value >= MIN_DISPLAY_QUOTES.toDouble()
        ReviewDimension.BOOKMARKS -> value >= MIN_DISPLAY_BOOKMARKS.toDouble()
        ReviewDimension.NIGHT -> value in 0.0..1.0 && value >= MIN_DISPLAY_NIGHT_SHARE
    }

    /** 环比：新用户或任一侧缺失标无对比；同口径数值相等持平，否则上升 / 下降。 */
    private fun compareDirection(
        current: Double?,
        previous: Double?,
        isNewUser: Boolean,
    ): ReviewDirection {
        if (isNewUser || current == null || previous == null) return ReviewDirection.NO_COMPARISON
        return when {
            current > previous -> ReviewDirection.UP
            current < previous -> ReviewDirection.DOWN
            else -> ReviewDirection.FLAT
        }
    }

    /** 主档按权重序取前 [PRIMARY_CAP] 段，其余达门槛段落次档。 */
    private fun assignTiers(eligible: List<DimensionPlan>): Map<ReviewDimension, ReviewTier> {
        val tiers = mutableMapOf<ReviewDimension, ReviewTier>()
        eligible.forEachIndexed { index, plan ->
            tiers[plan.dimension] = if (index < PRIMARY_CAP) ReviewTier.PRIMARY else ReviewTier.SECONDARY
        }
        return tiers
    }

    /** 格式化：分钟转小时（≤100 小时两位小数，>100 小时整数小时）；计数原样；占比转整数百分比。 */
    private fun formatValue(dimension: ReviewDimension, value: Double): String = when (dimension) {
        ReviewDimension.MINUTES -> {
            val hours = value / 60.0
            if (hours > INTEGER_HOUR_THRESHOLD) hours.roundToLong().toString()
            else "%.${HOUR_DECIMALS}f".format(hours)
        }

        ReviewDimension.FINISHED,
        ReviewDimension.STREAK,
        ReviewDimension.COVERED,
        ReviewDimension.READING,
        ReviewDimension.QUOTES,
        ReviewDimension.BOOKMARKS -> value.roundToLong().toString()

        ReviewDimension.NIGHT -> "${(value * 100).roundToInt()}%"
    }

    /** 不可受理统一出口：空取段、引导降级标记不置位，结论带原因与留痕。 */
    private fun invalidResult(
        monthKey: String,
        reason: String,
        traces: MutableList<ReviewTrace>,
    ): MonthlyReviewResult = MonthlyReviewResult(
        monthKey = monthKey,
        sections = emptyList(),
        sectionCount = 0,
        isOnboardingDegraded = false,
        cardTextKey = ONBOARDING_TITLE_KEY,
        verdict = ReviewVerdict.Invalid(reason),
        traces = traces,
    )
}
