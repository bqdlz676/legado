package io.legado.app.core.host.inkfuse

/**
 * 同层叠墨合并模型。纯 JVM 纯数据：坐标 Int，重叠判据为包围盒相交；
 * 本包独立声明点与笔画类型，不引用其他 host 包。
 */

/** 整数平面点。 */
data class InkPoint(val x: Int, val y: Int)

/**
 * 一条待合并笔画。
 *
 * @property id 笔画标识；同 id 只保留首条。
 * @property layer 层序；层号小者先处理，同层内按输入先后。
 * @property points 书写顺序点列。
 */
data class FuseStroke(val id: String, val layer: Int, val points: List<InkPoint>)

/**
 * 合并结果快照（不可变，外部只读）。
 *
 * @property kept 保留笔 id，按层序与输入先后排列。
 * @property dropped 被同层重叠笔吸收丢弃的 id。
 * @property layers 出现过的层号，升序去重。
 */
data class FuseState(
    val kept: List<String>,
    val dropped: List<String>,
    val layers: List<Int>,
)

/** 事件封闭集合：迁移规则收口在 [InkfuseHost]。 */
sealed interface FuseEvent {

    /** 笔画集就绪：按层序把同层包围盒相交的后笔并入先笔。 */
    data class FuseReady(val strokes: List<FuseStroke>) : FuseEvent

    /** 笔画数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : FuseEvent

    /** 复位：清空保留与丢弃清单。 */
    data object Reset : FuseEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 无；[DEGRADED] 有丢弃或拒笔。 */
enum class FuseMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 常规；[Degraded] 有合并丢弃；[Empty] 零笔画；[Failed] 数据缺失。 */
enum class FuseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
