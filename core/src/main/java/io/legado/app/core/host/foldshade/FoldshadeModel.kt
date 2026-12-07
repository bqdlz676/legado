package io.legado.app.core.host.foldshade

/**
 * 折面明暗 · 纯整数模型（为什么这样做：把折面 / 背面亮度与高光判定收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不渲染不绘色，本包与其他 host 子包互不 import）。
 *
 * 光照方向编码：0 上、1 右上、2 右、3 右下、4 下、5 左下、6 左、7 左上；
 * 折角固定在左上，故 7 为顺光角。
 */

/**
 * 明暗结果快照（不可变，外部只读）。
 *
 * @property side 折角边长 px；@property lightDir 光照方向编码 0..7。
 * @property faceBright 折面亮度 0..1000；@property backBright 背面亮度 0..1000。
 * @property highlight 是否需要在折角点打高光。
 */
data class ShadeResult(
    val side: Int,
    val lightDir: Int,
    val faceBright: Int,
    val backBright: Int,
    val highlight: Boolean,
)

/** 事件封闭集合：折边边长 / 光照方向 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FoldshadeEvent {

    /** 设折边边长；≤0 落空态，负值进 Failed，超长夹紧。 */
    data class SetSide(val side: Int, val nowMs: Long) : FoldshadeEvent

    /** 设光照方向编码；越出 0..7 进 Failed。 */
    data class SetLight(val dir: Int, val nowMs: Long) : FoldshadeEvent

    /** 复位到无折面态；累计统计不清零。 */
    data object Reset : FoldshadeEvent
}

/** 本包内收口标记：常规 / 越界夹紧 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FoldshadeMark {

    /** 常规接受并改了亮度。 */
    PLAIN,

    /** 边长超长被夹紧。 */
    CLAMPED,

    /** 无折面，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（夹紧降级）/ Empty（无折面）/ Failed（非法输入）。 */
enum class FoldshadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
