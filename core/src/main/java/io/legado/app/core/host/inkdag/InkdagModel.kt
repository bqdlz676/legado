package io.legado.app.core.host.inkdag

/**
 * 笔画接续成链模型。纯 JVM 纯数据：坐标 Int，端点距离用整数平方和比较；
 * 本包独立声明点与笔画类型，不引用其他 host 包。
 */

/** 整数平面点。 */
data class InkPoint(val x: Int, val y: Int)

/**
 * 一条待接续笔画。
 *
 * @property id 笔画标识；同 id 只保留首条。
 * @property points 书写顺序点列；首点为起笔，末点为收笔。
 */
data class DagStroke(val id: String, val points: List<InkPoint>)

/**
 * 链结构快照（不可变，外部只读）。
 *
 * @property chains 有序笔画链，每条链内 id 按接续方向排列；链间按首 id 升序。
 * @property isolated 未与任何笔画衔接的孤立笔画 id，升序。
 * @property thresholdSq 本次接续使用的端点平方距离阈值。
 */
data class DagState(
    val chains: List<List<String>>,
    val isolated: List<String>,
    val thresholdSq: Long,
)

/** 事件封闭集合：笔画侧发动作，迁移规则收口在 [InkdagHost]。 */
sealed interface DagEvent {

    /** 笔画图就绪：端点距离平方不超过阈值即视为衔接。 */
    data class GraphReady(val strokes: List<DagStroke>, val thresholdSq: Long) : DagEvent

    /** 笔画数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : DagEvent

    /** 复位：清空链与孤立集。 */
    data object Reset : DagEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 阈值非法；[DEGRADED] 有笔画被拒或成链。 */
enum class DagMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 常规；[Degraded] 有拒笔或接续；[Empty] 零笔画；[Failed] 数据缺失。 */
enum class DagStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
