package io.legado.app.core.host.latticecell

/**
 * 菱格压印 · 版心分格模型（纯 JVM 纯数据）。
 *
 * 口径：版心宽高与菱边长均为同一单位的非负整数；横菱数 = 宽 / 边长，纵菱数 = 高 / 边长，
 * 余边 = 版心尺寸对边长取模；余边为偶即左右 / 上下可对称留白。本包不引用其他 host 包。
 */

/**
 * 分格快照（不可变，外部只读）。
 *
 * @property cols 横向上可排的菱格数量。
 * @property rows 纵向上可排的菱格数量。
 * @property remW 宽度方向余边（版心宽减整排菱格后的剩余）。
 * @property remH 高度方向余边。
 * @property symmetric 余边是否均可平分（remW 与 remH 同为偶数）。
 * @property nowMs 调用方传入的时间戳毫秒，宿主不读取系统时钟。
 */
data class CellLayout(
    val cols: Int,
    val rows: Int,
    val remW: Int,
    val remH: Int,
    val symmetric: Boolean,
    val nowMs: Long,
)

/** 事件封闭集合：视觉侧发动作，分格规则收口在 [LatticecellHost]。 */
sealed interface CellEvent {
    /** 按版心宽高与菱边长规划分格；nowMs 由调用方注入。 */
    data class Plan(val width: Int, val height: Int, val edge: Int, val nowMs: Long) : CellEvent

    /** 版心非法（宽或高非正），落 Failed。 */
    data class FrameIllegal(val reason: String, val nowMs: Long) : CellEvent

    /** 复位：清空分格结果。 */
    data object Reset : CellEvent
}

/** 本包内收口标记。[PLAIN] 余边对称；[ASYMMETRIC] 余边为奇、不可平分；[INVALID] 请求非法；[DEGRADED] 数据经降级处置。 */
enum class CellVerdict { PLAIN, ASYMMETRIC, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 分格有效且余边对称；[Degraded] 分格有效但余边不对称；
 * [Empty] 菱边为 0、无法成格；[Failed] 版心非法。
 */
enum class CellStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
