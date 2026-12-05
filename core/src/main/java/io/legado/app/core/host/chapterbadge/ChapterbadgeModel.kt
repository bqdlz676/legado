package io.legado.app.core.host.chapterbadge

/**
 * 章节徽标纯数据模型（为什么这样做：把每章状态档位、批注标记与汇总档位收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 单章徽记（不可变，外部只读）。
 *
 * @property index 章节下标；<0 丢弃（判据④）。
 * @property status 归一化档位："已读" / "在读" / "未读"（判据①）。
 * @property annotated 是否带批注；为真时优先显示 "批注" 徽记（判据②）。
 */
data class BadgeStateBadge(
    val index: Int,
    val status: String,
    val annotated: Boolean,
)

/**
 * 章节徽标状态快照（不可变，外部只读）。
 *
 * @property badges 归一、剔负下标、裁限之后的徽记序列。
 * @property summary 数量最多的档位；平票按 "在读" > "已读" > "未读" 次序（判据③）。
 */
data class ChapterbadgeState(
    val badges: List<BadgeStateBadge>,
    val summary: String,
)

/** 事件封闭集合：目录侧发动作，归一与汇总规则收口在 [ChapterbadgeHost]。 */
sealed interface ChapterbadgeEvent {

    /** 载入章节徽记序列；剔负下标、裁前 300、归一状态、汇总档位（判据①②③④⑤）。 */
    data class DataReady(val chapters: List<BadgeStateBadge>) : ChapterbadgeEvent

    /** 复位到无章节态；累计统计不清零。 */
    data object Reset : ChapterbadgeEvent
}

/** 本包内收口标记：常规接受 / 状态非法回落 / 批注优先 / 平票 / 负下标丢弃 / 超量裁前 300 / 空态拒入。 */
enum class ChapterbadgeMark {
    PLAIN,

    /** status 不在三档内，回落 "未读"。 */
    INVALID,

    /** 存在 annotated=true 的徽记。 */
    ANNOTATED,

    /** 最高票数被两档及以上平分。 */
    TIE,

    /** index <0 被丢弃。 */
    DROPPED,

    /** 徽记超过 300 条，只保留前 300 条。 */
    TRIMMED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 invalid / annotated / tie / dropped / trimmed）/ Empty（无章节）/ Failed。 */
enum class ChapterbadgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
