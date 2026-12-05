package io.legado.app.core.host.readingfontwizard

/**
 * 阅读字体向导状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 步骤、事件、标记与四态枚举，不引用同批另外两包（pageslider / dictwordcard）。
 */

/** 向导步骤：必须按枚举顺序单向推进，Back 逐级回退。 */
enum class WizardStep {
    PICK_FAMILY,
    PICK_SIZE,
    PICK_WEIGHT,
    CONFIRM,
}

/**
 * 向导快照（不可变，外部只读）。
 *
 * @property step 当前步骤。
 * @property family 字体家族；null 表示尚未选择。
 * @property sizeSp 字号（sp），恒 ∈ [SIZE_MIN, SIZE_MAX]。
 * @property weight 字重，仅允许 300 / 400 / 500 / 600 / 700。
 * @property confirmed 是否已在确认步完成确认。
 */
data class WizardState(
    val step: WizardStep,
    val family: String?,
    val sizeSp: Float,
    val weight: Int,
    val confirmed: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [ReadingFontWizardHost]。 */
sealed interface ReadingFontWizardEvent {

    /** 选择字体家族；向导任意步重选都保留既有字号与字重。 */
    data class PickFamily(val family: String) : ReadingFontWizardEvent

    /** 选择字号；仅在 PICK_SIZE 步且家族已选时受理。 */
    data class PickSize(val sizeSp: Float) : ReadingFontWizardEvent

    /** 选择字重；仅在 PICK_WEIGHT 步受理，非法值回落默认字重并计 invalid。 */
    data class PickWeight(val weight: Int) : ReadingFontWizardEvent

    /** 回退一步；CONFIRM 退回 PICK_WEIGHT 并清 confirmed。 */
    data object Back : ReadingFontWizardEvent

    /** 确认；仅在 CONFIRM 步且前序非空时生效。 */
    data object Confirm : ReadingFontWizardEvent

    /** 回到初始未开始快照；累计统计不清零。 */
    data object Reset : ReadingFontWizardEvent
}

/**
 * 本包内收口标记。[PLAIN] 常规；[REJECTED] 跳步 / 非法确认 / 首步回退被拒；[INVALID] 字重非法回落；
 * [KEPT] 重选家族后字号字重保留；[CONFIRMED] 确认生效。
 */
enum class ReadingFontWizardMark {
    PLAIN,
    REJECTED,
    INVALID,
    KEPT,
    CONFIRMED,
}

/** 宿主四态：Ready / Degraded（有 invalid / kept）/ Empty（未开始）/ Failed（预留）。 */
enum class ReadingFontWizardStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
