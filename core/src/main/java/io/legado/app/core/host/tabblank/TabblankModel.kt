package io.legado.app.core.host.tabblank

/**
 * 书页侧边页签空态判定纯数据模型（纯 JVM 纯数据，不做渲染、不碰文案框架）。
 *
 * 本包收口：三种空态——页签为 0、页高过小、全部隐藏；每种空态收口为稳定文案键 copyKey
 * 与建议键 suggestion，由视觉侧做多语映射。不持有平台类型，事件、标记、状态独立声明，
 * 不引用其他 host 包。
 */

/**
 * 空态文案。
 *
 * @property copyKey 文案键；Ready 常规态为空串。
 * @property suggestion 建议键；Ready 常规态为空串。
 */
data class TabblankPresentation(
    val copyKey: String,
    val suggestion: String,
)

/**
 * 空态判定快照（不可变，外部只读）。
 *
 * @property count 页签数量，合法域 [0, 1000]。
 * @property pageHeight 可用纵向页高（整数像素），合法域 [0, 100000]。
 * @property hiddenCount 被隐藏的页签数量，合法域 [0, count]。
 * @property presentation 当前文案与建议键。
 */
data class TabblankState(
    val count: Int,
    val pageHeight: Int,
    val hiddenCount: Int,
    val presentation: TabblankPresentation,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TabblankHost]。 */
sealed interface TabblankEvent {

    /** 检查就绪：下发数量、页高、隐藏数；nowMs 由壳层传入，Host 不取系统时钟。 */
    data class Inspect(
        val count: Int,
        val pageHeight: Int,
        val hiddenCount: Int,
        val nowMs: Long,
    ) : TabblankEvent

    /** 复位：回 Empty 哨兵。 */
    data object Reset : TabblankEvent
}

/** 本包内收口标记：常规 / 无页签 / 页高过小 / 全部隐藏 / 非法。 */
enum class TabblankMark {

    /** 常规可展示。 */
    PLAIN,

    /** 页签数量为 0。 */
    NONE,

    /** 页高低于最小高度 36。 */
    TOO_SHORT,

    /** 可见页签全部被隐藏。 */
    ALL_HIDDEN,

    /** 条目未通过校验被拒收；计入 rejectedCount，区别于非法入参。 */
    REJECTED,

    /** 入参不可解释，进 Failed。 */
    INVALID,

    /** 本次上报被拒，未计入有效记录。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（页高过小）/ Empty（无页签或全隐藏）/ Failed（携带 reason）。 */
sealed interface TabblankStage {

    data object Ready : TabblankStage

    data object Degraded : TabblankStage

    data object Empty : TabblankStage

    data object Failed : TabblankStage
}
