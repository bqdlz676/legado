package io.legado.app.core.host.inkcite

/**
 * 坐标反查模型。纯 JVM 纯数据：坐标 Int，最近距离用整数平方和比较；
 * 本包独立声明点与笔画类型，不引用其他 host 包。
 */

/** 整数平面点。 */
data class InkPoint(val x: Int, val y: Int)

/**
 * 一条可被反查的笔画。
 *
 * @property id 笔画标识；同 id 只保留首条。
 * @property points 书写顺序点列。
 */
data class CiteStroke(val id: String, val points: List<InkPoint>)

/**
 * 反查结果快照（不可变，外部只读）。
 *
 * @property hitId 命中笔画 id；无命中时为空串。
 * @property position 笔内归一化位置 0–1000 整数；无命中时为 -1。
 * @property queryX 本次查询点 x。
 * @property queryY 本次查询点 y。
 * @property strokeCount 当前索引内笔画数。
 */
data class CiteState(
    val hitId: String,
    val position: Int,
    val queryX: Int,
    val queryY: Int,
    val strokeCount: Int,
)

/** 事件封闭集合：迁移规则收口在 [InkciteHost]。 */
sealed interface CiteEvent {

    /** 全量索引就绪（全量替换）。 */
    data class IndexReady(val strokes: List<CiteStroke>) : CiteEvent

    /** 坐标反查：返回最近笔画与笔内归一化位置。 */
    data class Query(val x: Int, val y: Int) : CiteEvent

    /** 索引数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : CiteEvent

    /** 复位：清空索引与结果。 */
    data object Reset : CiteEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 查询时机非法；[DEGRADED] 预留。 */
enum class CiteMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 宿主四态：[Ready] 命中；[Degraded] 预留；[Empty] 无笔画；[Failed] 数据缺失。 */
enum class CiteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
