package io.legado.app.core.host.footnotepopup

/**
 * 脚注弹窗状态机模型（脚注缓存、锚点定位与开闭相位）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；本包不读系统时钟，不引入 java.io / java.nio。三包互不 import，类型包内独立声明。
 */

/**
 * 单条脚注。
 *
 * @property id 脚注唯一标识；[PopupState.footnotes] 以此为键。
 * @property label 弹窗前置标注（如「注 1」）。
 * @property text 脚注正文；可为空串，空串脚注仍可打开但相位标 Empty。
 */
data class Footnote(
    val id: String,
    val label: String,
    val text: String,
)

/**
 * 弹窗快照。
 *
 * @property footnotes 脚注缓存：id -> 脚注；Close 不清除缓存。
 * @property openedId 当前打开的脚注 id；未打开为 null。
 * @property anchorY 锚点纵向坐标（像素），恒钳在 [0, ANCHOR_MAX]。
 * @property phase 当前相位：EMPTY / CLOSED / OPEN / EMPTY_NOTE。
 */
data class PopupState(
    val footnotes: Map<String, Footnote>,
    val openedId: String?,
    val anchorY: Int,
    val phase: String,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
 */
sealed interface PopupEvent {
    /** 脚注数据就绪：完整脚注列表。 */
    data class DataReady(val list: List<Footnote>) : PopupEvent

    /** 打开指定脚注，定位到锚点纵向坐标。 */
    data class Open(val id: String, val anchorY: Int) : PopupEvent

    /** 关闭弹窗：只清 openedId 与 anchorY，缓存保留。 */
    data object Close : PopupEvent

    /** 脚注数据缺失：保留既有缓存，进入 Failed。 */
    data class DataMissing(val reason: String) : PopupEvent

    /** 复位到空弹窗初始快照；累计统计不清零。 */
    data object Reset : PopupEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 打开不存在的 id；[CLAMPED] 锚点越界被钳制；
 * [HIT] 再次打开同 id 直接命中缓存；[OVERWRITE] 同 id 重复数据就绪后写覆盖；
 * [EMPTY_NOTE] 打开了正文为空的脚注。
 */
enum class PopupMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    HIT,
    OVERWRITE,
    EMPTY_NOTE,
}

/**
 * 宿主四态：必须显式落态。
 * [Ready] 常规；[Degraded] 曾有锚点越界钳制；[Empty] 无脚注数据；[Failed] 数据缺失并保留缓存。
 */
enum class PopupStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
