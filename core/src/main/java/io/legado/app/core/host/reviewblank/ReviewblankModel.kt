package io.legado.app.core.host.reviewblank

/**
 * 空态裁决模型（包 · reviewblank）。
 *
 * 解决什么：把「无书评 / 评分不足 / 网络断」三种情形收敛为一条空态快照，
 * 给出文案键与建议动作；宿主只做裁决，面板消费快照。本件纯 JVM 纯数据，
 * 不读系统时钟，nowMs 仅由入参透传留痕，可离线单测。
 *
 * 判据对齐：
 * - 无书评（reviewCount<=0）给 none 文案键与首评建议（判据①）；
 * - 评分不足（ratingCount<MIN_RATINGS）给 lowRating 文案键与评分建议（判据②）；
 * - 网络断（online=false）给 network 文案键与重试建议，落 Failed（判据③）；
 * - 计数负值钳到 0 并记 invalid（判据④）；
 * - 边界 ratingCount==MIN_RATINGS 归入 READY（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 空态情形分类。 */
enum class BlankCase {
    /** 尚无书评。 */
    NO_REVIEW,

    /** 书评在但评分样本不足。 */
    LOW_RATING,

    /** 网络断开。 */
    OFFLINE,

    /** 数据齐备，非空态。 */
    READY,
}

/** 空态建议动作。 */
enum class BlankSuggestion {
    /** 写下第一条书评。 */
    WRITE_FIRST,

    /** 为先在读物评分。 */
    RATE_NOW,

    /** 联网后重试。 */
    RETRY,

    /** 无建议动作。 */
    NONE,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property copyKey 文案键，与情形一一对应。
 * @property suggestion 建议动作。
 * @property case 裁决后的情形分类。
 */
data class BlankState(
    val copyKey: String,
    val suggestion: BlankSuggestion,
    val case: BlankCase,
) {

    companion object {
        /** 评分样本不足的下限：低于该值走 lowRating。 */
        const val MIN_RATINGS: Int = 3

        /** 空态默认快照：未裁决，非空态口径。 */
        val Empty: BlankState = BlankState(
            copyKey = "",
            suggestion = BlankSuggestion.NONE,
            case = BlankCase.READY,
        )
    }
}

/** 空态事件封闭集合：迁移规则收口在 [ReviewblankHost]。 */
sealed interface ReviewblankEvent {

    /** 按书评数 / 评分数 / 联网状态裁决空态；nowMs 仅留痕，不参与取钟。 */
    data class Evaluate(
        val reviewCount: Int,
        val ratingCount: Int,
        val online: Boolean,
        val nowMs: Long,
    ) : ReviewblankEvent

    /** 全量复位：回到默认快照；累计统计不清零。 */
    data object Reset : ReviewblankEvent
}

/**
 * 宿主显式状态。
 * [Ready] 数据齐备；[Degraded] 评分样本不足；[Empty] 尚无书评；[Failed] 网络断开。
 */
enum class ReviewblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
