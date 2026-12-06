package io.legado.app.core.sourcedeepen.toggle

/**
 * 批量动作方向；纯标签枚举，不散字符串。
 *
 * 为什么单列方向枚举：启用与停用是同一归集流程的两种目标态，枚举把目标态固化进
 * 选择条件，避免上层用布尔值反推方向造成歧义。
 */
enum class ToggleAction {

    /** 批量启用：目标态为启用。 */
    ENABLE,

    /** 批量停用：目标态为停用。 */
    DISABLE,
}

/**
 * 批量启停选择条件（不可变纯数据）。
 *
 * 三类条件可混选：显式 id 清单、来源清单、分组清单；归集时取三者并集，按 id 去重。
 *
 * @param action 批量动作方向，见 [ToggleAction]
 * @param ids 显式规则 id；越界（库存中不存在）的 id 剔除并留痕
 * @param sources 来源标记清单；命中任一来源即入选
 * @param groups 分组标记清单；命中任一分组即入选
 */
data class ToggleSelection(
    val action: ToggleAction,
    val ids: List<String>,
    val sources: List<String>,
    val groups: List<String>,
)
