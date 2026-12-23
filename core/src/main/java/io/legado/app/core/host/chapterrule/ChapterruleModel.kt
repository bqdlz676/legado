package io.legado.app.core.host.chapterrule

/**
 * 章节分隔线纯数据模型：卷首 / 章节之间的装饰横线，按层级选线型与粗细。
 * 为什么这样做：归一状态与事件收口在本包，Host 只做纯函数迁移，不持有 UI / 平台类型；
 * 适用条件：三包互不 import，本包独立声明事件、角色标记与阶段枚举，不引用其他 host 包。
 */

/**
 * 单层分隔线样式（不可变）。
 *
 * @property level 层级，域 [1, 4]；越界在 Host 侧钳回。
 * @property weight 线宽，域 [0.5, 3.0]；越界在 Host 侧钳回。
 * @property dashed 是否虚线；level ≥3 时由 Host 强制为 true。
 */
data class ChapterRuleStyle(
    val level: Int,
    val weight: Float,
    val dashed: Boolean,
)

/**
 * 分隔线状态快照。
 *
 * @property styles 归一后的样式序列（同 level 只留先到者）。
 * @property activeLevel 当前选中层级，域 [1, 4]。
 */
data class ChapterRuleState(
    val styles: List<ChapterRuleStyle>,
    val activeLevel: Int,
)

/** 事件封闭集合：分隔线侧发动作，迁移规则收口在 [ChapterruleHost]。 */
sealed interface ChapterruleEvent {
    /** 载入样式序列；level / weight 钳制、高层级强制虚线、同 level 去重（判据①②③⑤）。 */
    data class DataReady(val styles: List<ChapterRuleStyle>) : ChapterruleEvent

    /** 选中层级；无样式时被拒，越界钳到 [1, 4]。 */
    data class SetLevel(val level: Int) : ChapterruleEvent

    /** 复位到无样式的空态。 */
    data object Reset : ChapterruleEvent
}

/** 本包内收口标记：常规 / 越界钳制 / 高层级强制虚线 / 同层去重 / 回落层级 / 输入被拒。 */
enum class RuleRole {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** level 或 weight 越界被钳回。 */
    CLAMPED,

    /** level ≥3 被强制改为虚线。 */
    FORCED,

    /** 同 level 重复，保留先到者。 */
    DEDUPED,

    /** 无匹配层级，回落 level=1 的样式。 */
    FALLBACK,

    /** 无样式状态下动作被挡回。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / forced / deduped / fallback）/ Empty（无样式）/ Failed。 */
enum class RuleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
