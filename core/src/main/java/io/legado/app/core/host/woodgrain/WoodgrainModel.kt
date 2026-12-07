package io.legado.app.core.host.woodgrain

/**
 * 木牌年轮·纹理疏密模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明处置标记、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：年轮数与本宽换算每轮宽、判定纹理是否过密（每轮宽 < 4），并给出建议本宽；
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 处置标记：初始占位 / 就绪 / 纹理过密 / 零年轮空态 / 非法入参。 */
enum class WoodgrainMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始年轮参换算成事件，迁移收口在 [WoodgrainHost]。 */
sealed interface WoodgrainEvent {

    /** 一次纹理判定：年轮数、本宽（格线单位），nowMs 入参代替系统钟。 */
    data class Grain(
        val rings: Int,
        val boardWidth: Int,
        val nowMs: Long,
    ) : WoodgrainEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WoodgrainEvent
}

/** 一张纹理装配面孔（不可变，外部只读）。 */
data class WoodgrainFace(
    val rings: Int,
    val boardWidth: Int,
    val perRing: Int,
    val remainder: Int,
    val dense: Boolean,
    val suggestedWidth: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 每轮宽达到疏密下限，纹理均匀；
 * - [Degraded] 每轮宽不足下限，纹理过密；
 * - [Empty] 年轮为零，尚未取料；
 * - [Failed] 入参破坏状态不变量（年轮为负、本宽非正、时刻为负）。
 */
sealed interface WoodgrainStage {
    data object Ready : WoodgrainStage
    data object Degraded : WoodgrainStage
    data object Empty : WoodgrainStage
    data object Failed : WoodgrainStage
}
