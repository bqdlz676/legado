package io.legado.app.ui.history

/**
 * WB301 · 阅读历史时间分组与空组省略判定状态定义（ui/history 层纯 JVM，不持有平台类型）。
 *
 * 职责边界：本文件只持有分桶类别、拒绝原因码、桶快照与封闭结果态；归桶、排序、空桶省略
 * 等迁移规则见 [HistoryGroupPlanner]。本件不碰时钟、存储、网络与视图类型：入参为一串
 * epoch 毫秒（`List<Long>`），可在普通 JVM 单测内逐分支推演。
 *
 * 〔分桶口径，逐条钉死〕
 * 1. 今天：条目本地自然日序号与当前时刻本地自然日序号相等；
 * 2. 昨天：条目本地自然日序号等于当前日序号减一；
 * 3. 本周：条目落在当前自然周（周一为一周起点）周一 00:00 之后，且不属于今天 / 昨天；
 * 4. 更早：早于本周周一 00:00 的条目；
 * 5. 空桶省略：四类桶中无条目的桶不出现在结果列表；桶内条目按时间戳降序（最新在前）。
 *
 * 〔六类语义边界，逐条钉死〕
 * 1. 时间戳为负：epoch 毫秒口径不允许 1970 之前的负时刻，落
 *    [HistoryRejectReason.NEGATIVE_TIMESTAMP]；
 * 2. 时间戳在未来：条目时刻晚于当前时刻，时钟未回拨口径下落
 *    [HistoryRejectReason.FUTURE_TIMESTAMP]；
 * 3. 空列表：无条目可分，落 [HistoryGroupPlan.Empty]，不构造空桶列表兜底；
 * 4. 全在同一桶：只产出一个非空桶，其余三类空桶省略；
 * 5. 时区偏移非法：偏移分钟数落在 [HistoryGroupPlanner.MIN_OFFSET_MINUTES,
 *    HistoryGroupPlanner.MAX_OFFSET_MINUTES] 之外，落 [HistoryRejectReason.OFFSET_OUT_OF_RANGE]；
 * 6. 分桶阈值恰跨周界：恰落在今天 / 昨天 / 本周周一 00:00 的条目按本地自然日序号确定归属，
 *    边界时刻归属规则固定，不随调用顺序漂移。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*`，同包类型直接引用；毫秒一律 `Long`，
 * 时区偏移分钟数为 `Int`，二者不混算、不互比。
 */

/**
 * 分桶中文标签集中处：桶名一律 `String`，不用 CJK 单字 `Char` 字面量；改文案只改本对象。
 */
object HistoryGroupLabels {

    /** 今天桶标签。 */
    const val TODAY: String = "今天"

    /** 昨天桶标签。 */
    const val YESTERDAY: String = "昨天"

    /** 本周桶标签。 */
    const val THIS_WEEK: String = "本周"

    /** 更早桶标签。 */
    const val OLDER: String = "更早"
}

/**
 * 分桶类别封闭枚举；与 [HistoryGroupBucket.kind] 一一对应，消费方按类别分支，不靠标签字符串猜桶。
 *
 * 枚举顺序即结果列表上屏顺序：今天 → 昨天 → 本周 → 更早。
 */
enum class HistoryBucketKind {

    /** 今天：本地自然日与当前日相同。 */
    TODAY,

    /** 昨天：本地自然日为当前日的前一天。 */
    YESTERDAY,

    /** 本周：当前自然周周一之后、今天与昨天之外的条目。 */
    THIS_WEEK,

    /** 更早：早于本周周一 00:00 的条目。 */
    OLDER,
}

/**
 * 分组拒绝原因码：与 [HistoryGroupPlan.Rejected] 分支一一对应，供上层按码分支提示；
 * 不靠匹配字符串猜状态。
 */
enum class HistoryRejectReason {

    /** 时间戳为负：epoch 毫秒口径不允许 1970 之前的负时刻。 */
    NEGATIVE_TIMESTAMP,

    /** 时间戳在未来：条目时刻晚于当前时刻，时钟未回拨口径下拒绝。 */
    FUTURE_TIMESTAMP,

    /** 时区偏移非法：偏移分钟数落在合法区间之外。 */
    OFFSET_OUT_OF_RANGE,
}

/**
 * 结果状态原因码：与 sealed 分支一一对应，不靠匹配字符串猜状态。
 */
enum class HistoryGroupReasonCode {

    /** 空历史：初始态 / 清空后，无条目。 */
    EMPTY,

    /** 已分组：条目落入一个或多个非空桶，空桶已省略。 */
    GROUPED,

    /** 拒绝：入参落入某类封闭边界，整份分组计划不产出。 */
    REJECTED,
}

/**
 * 单个分桶快照（不可变纯数据）。
 *
 * @property kind 桶类别；与 [label] 成对一致。
 * @property label 中文桶名（[HistoryGroupLabels] 对应条目），供上层直接回显。
 * @property timestamps 桶内条目时间戳；按时间戳降序排列，最新在前；非空（空桶已省略）。
 */
data class HistoryGroupBucket(
    val kind: HistoryBucketKind,
    val label: String,
    val timestamps: List<Long>,
)

/**
 * 阅读历史分组计划（sealed 三态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 *
 * 条目顺序约定：桶按 [HistoryBucketKind] 固定顺序排列；桶内时间戳降序。
 */
sealed interface HistoryGroupPlan {

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: HistoryGroupReasonCode

    /** 空历史：初始态 / 全量清空后，无条目，不构造空桶列表。 */
    data object Empty : HistoryGroupPlan {
        override val reasonCode: HistoryGroupReasonCode = HistoryGroupReasonCode.EMPTY
    }

    /**
     * 已分组：条目已落入非空桶；无条目的桶已省略，不占位。
     *
     * @property buckets 非空桶列表；顺序为今天 → 昨天 → 本周 → 更早。
     */
    data class Grouped(
        val buckets: List<HistoryGroupBucket>,
    ) : HistoryGroupPlan {
        override val reasonCode: HistoryGroupReasonCode = HistoryGroupReasonCode.GROUPED
    }

    /**
     * 拒绝：入参落入某类封闭边界，整份分组计划不产出；不夹取默认值、不静默降级。
     *
     * @property reason 细分拒绝原因。
     * @property message 人读明细，带上限数值或坏数据口径（中文短句，可回源展示）。
     */
    data class Rejected(
        val reason: HistoryRejectReason,
        val message: String,
    ) : HistoryGroupPlan {
        override val reasonCode: HistoryGroupReasonCode = HistoryGroupReasonCode.REJECTED
    }
}
