package io.legado.app.core.host.woodhang

/**
 * 木牌挂孔·吊绳对位模型（纯 JVM 纯数据，全程整数；不持有平台事件类型）。
 *
 * 本包独立声明处置标记、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：吊孔位与牌高换算孔中心 y、判定是否偏离中线（离中线 > 3），并给出绳长建议；
 * 时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 处置标记：初始占位 / 居中稳妥 / 偏孔降级 / 未挂牌空态 / 非法入参。 */
enum class WoodhangMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始挂孔参换算成事件，迁移收口在 [WoodhangHost]。 */
sealed interface WoodhangEvent {

    /** 一次挂孔判定：孔位 y（自牌顶起算）、牌高（格线单位），nowMs 入参代替系统钟。 */
    data class Hang(
        val holeY: Int,
        val tagHeight: Int,
        val nowMs: Long,
    ) : WoodhangEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WoodhangEvent
}

/** 一张挂孔装配面孔（不可变，外部只读）。 */
data class WoodhangFace(
    val holeY: Int,
    val tagHeight: Int,
    val holeCenterY: Int,
    val midline: Int,
    val offset: Int,
    val offCenter: Boolean,
    val ropeSuggestion: Int,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 孔位离中线不超过容差，挂起稳妥；
 * - [Degraded] 孔位偏离中线超容差，吊牌易斜；
 * - [Empty] 尚未挂牌；
 * - [Failed] 入参破坏状态不变量（牌高非正、孔位越界、时刻为负）。
 */
sealed interface WoodhangStage {
    data object Ready : WoodhangStage
    data object Degraded : WoodhangStage
    data object Empty : WoodhangStage
    data object Failed : WoodhangStage
}
