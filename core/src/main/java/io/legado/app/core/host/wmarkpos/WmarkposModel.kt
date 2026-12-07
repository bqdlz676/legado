package io.legado.app.core.host.wmarkpos

/**
 * 水印落点纯数据模型（纯 JVM 整数几何，不渲染、不碰平台类型；本包与其他 host 子包互不 import）。
 *
 * 收口口径：平铺序号 → 单枚水印左上角坐标、旋转角（0 / 45 度整数）、是否落在安全区内。
 * 全部运算只用整数；行列推算涉及除法前先判节拍是否为零。
 */

/**
 * 布局规格（不可变，外部只读；单位均为整数像素）。
 *
 * @property canvasW 画布宽。
 * @property canvasH 画布高。
 * @property tileW 单枚水印宽。
 * @property tileH 单枚水印高。
 * @property gapX 横向间距。
 * @property gapY 纵向间距。
 * @property safeMargin 安全区内缩边距。
 */
data class PosSpec(
    val canvasW: Int,
    val canvasH: Int,
    val tileW: Int,
    val tileH: Int,
    val gapX: Int,
    val gapY: Int,
    val safeMargin: Int,
)

/**
 * 落点快照（不可变，外部只读）。
 *
 * @property spec 当前布局规格回读。
 * @property index 被定位的平铺序号（0 起）。
 * @property x 左上角横向坐标。
 * @property y 左上角纵向坐标。
 * @property rotation 旋转角：0 或 45（度，整数）。
 * @property insideSafe 是否完全落在安全区内。
 * @property lastEventMs 最近一次事件的时间戳，由壳层下发，Host 不取系统时钟。
 */
data class PosState(
    val spec: PosSpec,
    val index: Int,
    val x: Int,
    val y: Int,
    val rotation: Int,
    val insideSafe: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，落点规则收口在 [WmarkposHost]。 */
sealed interface WmarkposEvent {

    /** 下发布局规格；nowMs 由壳层传入。 */
    data class SetLayout(
        val canvasW: Int,
        val canvasH: Int,
        val tileW: Int,
        val tileH: Int,
        val gapX: Int,
        val gapY: Int,
        val safeMargin: Int,
        val nowMs: Long,
    ) : WmarkposEvent

    /** 按序号定位一枚水印。 */
    data class Locate(val index: Int, val nowMs: Long) : WmarkposEvent

    /** 复位到未设布局的空态；累计统计不清零。 */
    data object Reset : WmarkposEvent
}

/** 本包内收口标记：常规 / 钳制 / 拒入 / 非法 / 落在安全区外 / 同参幂等。 */
enum class WmarkposMark {

    /** 常规接受并算出落点。 */
    PLAIN,

    /** 间距或边距为负被钳到 0。 */
    CLAMPED,

    /** 空态 / Failed / 越界序号下被挡回的动作。 */
    REJECTED,

    /** 入参不可解释，进 Failed。 */
    INVALID,

    /** 落点不在安全区内。 */
    OUTSIDE,

    /** 连续同参未改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（钳制或落点出界）/ Empty（未设布局）/ Failed（reason 空串表正常）。 */
sealed interface WmarkposStage {

    data object Ready : WmarkposStage

    data object Degraded : WmarkposStage

    data object Empty : WmarkposStage

    data object Failed : WmarkposStage
}
