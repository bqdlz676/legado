package io.legado.app.core.feedback

/**
 * NAV-NEG-01 推荐负反馈三件套内核（落文3.0 总规格 v3 §6.6，P1，C 级设计）。
 *
 * 纯 JVM：零 Android / ui 依赖，状态机与记录不可变；上层 UI 接线只读取步骤、文案与记录，
 * 不在这里触碰存储、网络或控件。三件套：不再推荐 → 选择原因 → 确认生效（“将减少类似推荐” + 明确生效范围）。
 */

/** 三件套步骤（状态机封闭三态，只可顺序前进，不可跳步）。 */
enum class FeedbackStep {
    /** 第一步：入口提示「不再推荐」。 */
    NO_LONGER_RECOMMEND,

    /** 第二步：选择具体原因，可附自由文本补充。 */
    SELECT_REASON,

    /** 第三步：确认生效范围，通知「将减少类似推荐」。 */
    CONFIRM_EFFECT,
}

/** 负反馈原因枚举；空串 / 未知标签一律回落 [OTHER]，不抛、不留空白。 */
enum class FeedbackReason(val label: String) {
    /** 不感兴趣：题材或内容本身不吸引。 */
    NOT_INTERESTED("不感兴趣"),

    /** 已读过：同一内容已在别处读完，无需再推。 */
    ALREADY_READ("已读过"),

    /** 不喜欢类型：偏好与该题材/流派不符。 */
    DISLIKE_TYPE("不喜欢类型"),

    /** 质量差：内容质量、排版或更新不达预期。 */
    POOR_QUALITY("质量差"),

    /** 其他：未归入上述四类的兜底原因。 */
    OTHER("其他"),
}

/** 反馈记录状态：生效中 / 已撤销。撤销后同类推荐恢复基线。 */
enum class FeedbackStatus {
    /** 生效中：参与同类推荐降权。 */
    ACTIVE,

    /** 已撤销：不再参与排序，同类推荐回升。 */
    REVOKED,
}

/**
 * 生效范围：明确哪些推荐位 / 类别受本次反馈影响，以及哪些不受影响。
 *
 * @property affectedSlots 受影响的推荐位（如发现位、推荐位）。
 * @property affectedCategories 受影响的类别/题材。
 * @property unaffectedExplanation 不受影响项说明：搜索结果、已购 / 书架内容不被本次反馈干预。
 */
data class FeedbackEffectScope(
    val affectedSlots: Set<String>,
    val affectedCategories: Set<String>,
    val unaffectedExplanation: String,
) {
    /** 生效范围是否齐备：推荐位、类别均非空，且不受影响项有说明。 */
    val isComplete: Boolean
        get() = affectedSlots.isNotEmpty() && affectedCategories.isNotEmpty() &&
            unaffectedExplanation.isNotBlank()
}

/**
 * 一条负反馈记录（不可变）。
 *
 * @property id 反馈稳定标识。
 * @property targetId 被反馈条目标识。
 * @property targetTitle 被反馈条目标题（展示用）。
 * @property reason 归一后的原因枚举。
 * @property freeText 自由文本补充，可为空。
 * @property category 条目类别/题材，供同类匹配。
 * @property author 条目作者，供同类匹配。
 * @property tags 条目标签集合，供同类匹配。
 * @property createdAtMs 记录时刻（毫秒 epoch）。
 * @property status 生效中 / 已撤销。
 * @property effectScope 本次反馈的生效范围。
 * @property effectCopy 通知文案「将减少类似推荐」。
 */
data class NegativeFeedbackRecord(
    val id: String,
    val targetId: String,
    val targetTitle: String,
    val reason: FeedbackReason,
    val freeText: String,
    val category: String,
    val author: String,
    val tags: Set<String>,
    val createdAtMs: Long,
    val status: FeedbackStatus,
    val effectScope: FeedbackEffectScope,
    val effectCopy: String,
)

/** 三件套状态机与记录组装（纯函数，不持有可变状态）。 */
object NegativeFeedbackFlow {

    /** 通知文案：确认生效后展示「将减少类似推荐」。 */
    const val EFFECT_COPY: String = "将减少类似推荐"

    /** 默认受影响推荐位：发现位与推荐位。 */
    val DEFAULT_AFFECTED_SLOTS: Set<String> = setOf("发现位", "推荐位")

    /** 不受影响项默认说明：搜索与已购/书架不被本次反馈干预。 */
    const val DEFAULT_UNAFFECTED_EXPLANATION: String =
        "不影响搜索结果，也不会移除已加入书架或已购的内容"

    /** 入口步骤：三件套从「不再推荐」开始。 */
    fun start(): FeedbackStep = FeedbackStep.NO_LONGER_RECOMMEND

    /**
     * 状态机前进一步；已到终态 [FeedbackStep.CONFIRM_EFFECT] 后保持终态，不回退、不跳步。
     */
    fun advance(current: FeedbackStep): FeedbackStep = when (current) {
        FeedbackStep.NO_LONGER_RECOMMEND -> FeedbackStep.SELECT_REASON
        FeedbackStep.SELECT_REASON -> FeedbackStep.CONFIRM_EFFECT
        FeedbackStep.CONFIRM_EFFECT -> FeedbackStep.CONFIRM_EFFECT
    }

    /**
     * 原因归一：按枚举名或中文标签匹配；空白、未知、null 一律回落 [FeedbackReason.OTHER]。
     */
    fun normalizeReason(raw: String?): FeedbackReason {
        val key = raw?.trim().orEmpty()
        if (key.isEmpty()) return FeedbackReason.OTHER
        return FeedbackReason.values().firstOrNull {
            it.name.equals(key, ignoreCase = true) || it.label == key
        } ?: FeedbackReason.OTHER
    }

    /**
     * 组装默认生效范围：受影响推荐位固定，类别取被反馈条目题材；不受影响项用默认说明。
     */
    fun defaultScope(category: String): FeedbackEffectScope {
        val cats = if (category.isBlank()) setOf("未分类") else setOf(category.trim())
        return FeedbackEffectScope(
            affectedSlots = DEFAULT_AFFECTED_SLOTS,
            affectedCategories = cats,
            unaffectedExplanation = DEFAULT_UNAFFECTED_EXPLANATION,
        )
    }

    /**
     * 确认并产出反馈记录（纯函数，不入库）。入库由 FeedbackStore 负责。
     */
    fun confirm(
        recordId: String,
        targetId: String,
        targetTitle: String,
        reason: FeedbackReason,
        freeText: String,
        category: String,
        author: String,
        tags: Set<String>,
        createdAtMs: Long,
    ): NegativeFeedbackRecord {
        // 入口统一裁掉类别首尾空白：记录字段与生效范围必须共用同一口径，
        // 否则记录写 trimmed、scope 仍收到原始串，空白类别两边对不上。
        val trimmed = category.trim()
        return NegativeFeedbackRecord(
            id = recordId.trim(),
            targetId = targetId.trim(),
            targetTitle = targetTitle.trim(),
            reason = reason,
            freeText = freeText.trim(),
            category = trimmed,
            author = author.trim(),
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
            createdAtMs = createdAtMs,
            status = FeedbackStatus.ACTIVE,
            effectScope = defaultScope(trimmed),
            effectCopy = EFFECT_COPY,
        )
    }
}
