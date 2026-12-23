package io.legado.app.core.host.woodtag

/**
 * 木牌签条·牌面容量模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明处置标记、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：牌宽与字高换算可容字数、是否需横排与剩余宽；时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 处置标记：初始占位 / 就绪 / 局促或过窄 / 零宽空态 / 非法入参。 */
enum class WoodtagMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始牌参换算成事件，迁移收口在 [WoodtagHost]。 */
sealed interface WoodtagEvent {

    /** 一次容量判定：牌宽、字高（格线单位），nowMs 入参代替系统钟。 */
    data class Tag(
        val tagWidth: Int,
        val charHeight: Int,
        val nowMs: Long,
    ) : WoodtagEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WoodtagEvent
}

/** 一张牌面装配面孔（不可变，外部只读）。 */
data class WoodtagFace(
    val tagWidth: Int,
    val charHeight: Int,
    val capacity: Int,
    val remainingWidth: Int,
    val horizontalRequired: Boolean,
    val cramped: Boolean,
    val suggestedWidth: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 一行可容两字及以上；
 * - [Degraded] 仅容一字或连一字都放不下；
 * - [Empty] 牌宽为零，尚未落料；
 * - [Failed] 入参破坏状态不变量（宽为负、字高越界、时刻为负）。
 */
sealed interface WoodtagStage {
    data object Ready : WoodtagStage
    data object Degraded : WoodtagStage
    data object Empty : WoodtagStage
    data object Failed : WoodtagStage
}
