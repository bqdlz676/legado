package io.legado.app.core.host.wmarktile

/**
 * 纸页水印平铺纯数据模型（纯 JVM 整数几何，不渲染、不碰平台类型；本包与其他 host 子包互不 import）。
 *
 * 收口口径：画布宽高 + 水印尺寸 + 间距 → 平铺行列数、总个数、是否需裁边。
 * 全部运算只用整数；涉及除法前先判间距节拍是否为零，避免除零崩溃。
 */

/**
 * 平铺规格（不可变，外部只读；单位均为整数像素）。
 *
 * @property canvasW 画布宽。
 * @property canvasH 画布高。
 * @property tileW 单枚水印宽。
 * @property tileH 单枚水印高。
 * @property gapX 横向水印间距。
 * @property gapY 纵向水印间距。
 */
data class TileSpec(
    val canvasW: Int,
    val canvasH: Int,
    val tileW: Int,
    val tileH: Int,
    val gapX: Int,
    val gapY: Int,
)

/**
 * 平铺布局快照（不可变，外部只读）。
 *
 * @property spec 当前规格回读。
 * @property cols 可完整容纳的横向枚数。
 * @property rows 可完整容纳的纵向枚数。
 * @property total 平铺总个数 = cols × rows。
 * @property clipped 最后一枚完整水印之外仍有边缘余量，需裁边。
 * @property lastEventMs 最近一次事件的时间戳，由壳层下发，Host 不取系统时钟。
 */
data class TileLayoutState(
    val spec: TileSpec,
    val cols: Int,
    val rows: Int,
    val total: Int,
    val clipped: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，平铺规则收口在 [WmarktileHost]。 */
sealed interface WmarktileEvent {

    /** 设画布宽高；nowMs 由壳层传入，Host 不取系统时钟。 */
    data class SetCanvas(val canvasW: Int, val canvasH: Int, val nowMs: Long) : WmarktileEvent

    /** 设单枚水印宽高。 */
    data class SetTileSize(val tileW: Int, val tileH: Int, val nowMs: Long) : WmarktileEvent

    /** 设横向 / 纵向间距。 */
    data class SetGap(val gapX: Int, val gapY: Int, val nowMs: Long) : WmarktileEvent

    /** 复位到未设画布 / 水印的空态；累计统计不清零。 */
    data object Reset : WmarktileEvent
}

/** 本包内收口标记：常规 / 间距钳零 / 拒入 / 非法 / 同参幂等 / 排不出一枚。 */
enum class WmarktileMark {

    /** 常规接受并算出布局。 */
    PLAIN,

    /** 间距为负被钳到 0。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 入参不可解释，进 Failed。 */
    INVALID,

    /** 连续同参未改状态。 */
    IDEMPOTENT,

    /** 画布排不出哪怕一枚完整水印。 */
    ZERO_TILE,
}

/** 宿主四态：Ready / Degraded（钳制或零枚）/ Empty（未设全）/ Failed（携带 reason，空串表正常）。 */
sealed interface WmarktileStage {

    data object Ready : WmarktileStage

    data object Degraded : WmarktileStage

    data object Empty : WmarktileStage

    data object Failed : WmarktileStage
}
