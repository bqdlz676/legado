package io.legado.app.core.host.menublank

/**
 * 长按与选中菜单 · 空态模型（纯 JVM 纯数据）。
 *
 * 三种空态：无可操作项 [BlankKind.NoActionable]、选区失效 [BlankKind.SelectionInvalid]、
 * 屏幕过小 [BlankKind.ScreenTooSmall]。每种空态给出文案键与一条建议。
 * 本包不持有任何 UI / 平台类型，不引用其他 host 包。
 */

/** 空态类别。 */
enum class BlankKind { NoActionable, SelectionInvalid, ScreenTooSmall }

/**
 * 空态评估输入。
 *
 * @property hasActionable 是否存在可操作菜单项。
 * @property selectionValid 当前选区是否有效。
 * @property screenWidth 屏幕宽（整数）。
 * @property screenHeight 屏幕高（整数）。
 * @property minWidth 菜单可用最小屏宽（整数）。
 * @property minHeight 菜单可用最小屏高（整数）。
 */
data class BlankAssessment(
    val hasActionable: Boolean,
    val selectionValid: Boolean,
    val screenWidth: Int,
    val screenHeight: Int,
    val minWidth: Int,
    val minHeight: Int,
)

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态类别；非空态为 null。
 * @property titleKey 标题文案键。
 * @property hintKey 提示文案键。
 * @property suggestion 建议文案。
 * @property blank 是否处于空态。
 */
data class BlankState(
    val kind: BlankKind?,
    val titleKey: String,
    val hintKey: String,
    val suggestion: String,
    val blank: Boolean,
)

/** 事件封闭集合：装配侧发动作，迁移规则收口在 [MenublankHost]。 */
sealed interface BlankEvent {

    /** 评估就绪：按输入判定空态类别与文案。 */
    data class AssessReady(val assessment: BlankAssessment) : BlankEvent

    /** 上下文缺失 / 无法解释，落 Failed。 */
    data class ContextMissing(val reason: String) : BlankEvent

    /** 复位：清空空态，回 Empty。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 事件被拒；[DEGRADED] 评估被降级处置。 */
enum class BlankMark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：[Ready] 非空态；[Degraded] 评估被降级；[Empty] 命中空态；[Failed] 上下文缺失。 */
enum class BlankStage { Ready, Degraded, Empty, Failed }
