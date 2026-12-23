package io.legado.app.core.host.swiperule

/**
 * 滑动判定模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明方向、裁决、快照与事件封闭集合，不引用其他 host 包。
 * 主题：起止点 → 方向与是否翻页；短滑 / 斜滑 / 静止分别给忽略原因。
 * 位移、距离一律 Int；时长与时刻由事件入参携带，Host 不取系统钟。
 */

/** 滑动方向四向加静止。 */
enum class RuleDir {
    LEFT,
    RIGHT,
    UP,
    DOWN,
    NONE,
}

/** 裁决结果：翻上一页 / 翻下一页 / 距离不足 / 斜滑忽略 / 静止忽略。 */
enum class RuleVerdict {
    FLIP_PREV,
    FLIP_NEXT,
    IGNORE_SHORT,
    IGNORE_DIAGONAL,
    IGNORE_IDLE,
}

/** 一次轨迹裁决的不可变快照（外部只读）。 */
data class RuleSnapshot(
    val dir: RuleDir,
    val verdict: RuleVerdict,
    val dx: Int,
    val dy: Int,
    val majorPx: Int,
    val minorPx: Int,
    val effective: Boolean,
)

/** 事件封闭集合：壳层把起止点换算成事件，迁移收口在 [SwiperuleHost]。 */
sealed interface RuleEvent {

    /** 一次滑动：起点 (sx, sy)、终点 (ex, ey)、时长 durationMs，nowMs 入参代替系统钟。 */
    data class Fling(
        val sx: Int,
        val sy: Int,
        val ex: Int,
        val ey: Int,
        val durationMs: Long,
        val nowMs: Long,
    ) : RuleEvent

    /** 重设阈值：最小有效位移 px；斜滑判定千分比（次轴 / 主轴）。 */
    data class Configure(val minDistancePx: Int, val diagPermille: Int) : RuleEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : RuleEvent
}

/** 最近一条事件处置标记。 */
enum class RuleMark {
    PLAIN,
    FLIP,
    SHORT,
    DIAG,
    IDLE,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 判定过有效翻页；
 * - [Degraded] 出现过短滑 / 斜滑损耗；
 * - [Empty] 尚无滑动样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class RuleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
