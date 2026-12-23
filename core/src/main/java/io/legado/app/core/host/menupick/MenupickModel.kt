package io.legado.app.core.host.menupick

/**
 * 长按与选中菜单 · 菜单项取舍模型（纯 JVM 纯数据）。
 *
 * 取舍三条件：是否选中文本（[PickInput.hasSelection] + [PickInput.selectionLength]）、
 * 有无字典（[PickInput.hasDictionary]）、有无笔记（[PickInput.hasNote]）。条件只决定
 * 项集合与固定顺序，本包不持有任何 UI / 平台类型，也不引用其他 host 包。
 */

/**
 * 可选菜单项。固定展示顺序即枚举声明序；[id] 供装配侧打点，[labelKey] 为文案键。
 */
enum class PickItem(
    val id: String,
    val labelKey: String,
) {
    Copy("pick_copy", "menu.item.copy"),
    Lookup("pick_lookup", "menu.item.lookup"),
    Note("pick_note", "menu.item.note"),
    Translate("pick_translate", "menu.item.translate"),
    Share("pick_share", "menu.item.share"),
    More("pick_more", "menu.item.more"),
}

/**
 * 取舍条件输入。
 *
 * @property hasSelection 是否存在选区（selectionLength 须 > 0 才算有效选区）。
 * @property hasDictionary 选区内可查字典。
 * @property hasNote 选区已挂笔记。
 * @property selectionLength 选区字数；负数视为非法输入，归一化为 0 并记降级。
 */
data class PickInput(
    val hasSelection: Boolean,
    val hasDictionary: Boolean,
    val hasNote: Boolean,
    val selectionLength: Int,
)

/**
 * 取舍快照（不可变，外部只读）。
 *
 * @property items 最终可见项，保持固定顺序。
 * @property input 归一化后的条件输入。
 * @property actionable 除「更多」外的可操作项数。
 */
data class PickState(
    val items: List<PickItem>,
    val input: PickInput,
    val actionable: Int,
)

/** 事件封闭集合：装配侧发动作，迁移规则收口在 [MenupickHost]。 */
sealed interface PickEvent {

    /** 上下文就绪：按三条件重新取舍。 */
    data class ContextReady(val input: PickInput) : PickEvent

    /** 上下文缺失 / 无法解释，落 Failed。 */
    data class ContextMissing(val reason: String) : PickEvent

    /** 复位：清空取舍结果，回 Empty。 */
    data object Reset : PickEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 事件被拒；[DEGRADED] 输入被降级处置。 */
enum class PickMark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：[Ready] 常规；[Degraded] 条件输入被降级；[Empty] 无可取项；[Failed] 上下文缺失。 */
enum class PickStage { Ready, Degraded, Empty, Failed }
