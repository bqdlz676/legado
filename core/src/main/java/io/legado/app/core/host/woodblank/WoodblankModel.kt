package io.legado.app.core.host.woodblank

/**
 * 木牌空态·兜底文案模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明处置标记、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：牌宽为零 / 字高非法 / 年轮为零三种空态，各配文案键与处置建议；
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 处置标记：初始占位 / 可评估 / 偏窄降级 / 空态占位 / 非法入参。 */
enum class WoodblankMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始牌参换算成事件，迁移收口在 [WoodblankHost]。 */
sealed interface WoodblankEvent {

    /** 一次空态巡检：牌宽、字高、年轮数，nowMs 入参代替系统钟。 */
    data class Assess(
        val width: Int,
        val charHeight: Int,
        val rings: Int,
        val nowMs: Long,
    ) : WoodblankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WoodblankEvent
}

/** 一张空态兜底面孔（不可变，外部只读）。 */
data class WoodblankFace(
    val width: Int,
    val charHeight: Int,
    val rings: Int,
    val copyKey: String,
    val suggestion: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 三项入参均合法且牌面可评估；
 * - [Degraded] 牌宽不足一字之高，偏窄待补；
 * - [Empty] 命中三类空态之一（零宽 / 字高非法 / 零年轮）；
 * - [Failed] 入参破坏状态不变量（任一为负、时刻为负）。
 */
sealed interface WoodblankStage {
    data object Ready : WoodblankStage
    data object Degraded : WoodblankStage
    data object Empty : WoodblankStage
    data object Failed : WoodblankStage
}
