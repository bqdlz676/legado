package io.legado.app.core.host.terrainrelief

/**
 * 3D 地形隆起纯数据模型（东方美学 · 绢帛军图 · 地形起伏）。
 *
 * 本包解决的问题：把壳层下发的地形规格 / 相机倾角 / 视口尺寸归一成纯 JVM 不可变
 * 快照；字段钳制、方位角归一、倾角降层、网格顶点估算规则收口在 Host。不持有 UI /
 * 平台类型，独立声明自己的事件、标记与状态枚举，不引用其他 host 包（siblingFree）。
 * 数值口径保守：层数与顶点数都收在省电省内存的窄域内。
 */

/**
 * 地形隆起规格（不可变，外部只读）。
 *
 * @property baseDp 基底起伏高度（dp），合法域 [0, 80]。
 * @property amplitudeDp 隆起振幅（dp），合法域 [0, 120]。
 * @property layers 隆起层数，合法域 [1, 5]。
 * @property lightAzimuthDeg 光源方位角（度），归一到 [0, 360)。
 */
data class ReliefSpec(
    val baseDp: Float,
    val amplitudeDp: Float,
    val layers: Int,
    val lightAzimuthDeg: Float,
)

/**
 * 地形视图快照（不可变）。
 *
 * @property spec 生效地形规格。
 * @property cameraTiltDeg 相机倾角（度），合法域 [0, 60]。
 * @property meshVertices 当前网格估算顶点数（上限 40000）。
 */
data class ReliefState(
    val spec: ReliefSpec,
    val cameraTiltDeg: Float,
    val meshVertices: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TerrainReliefHost]。 */
sealed interface ReliefEvent {
    /** 下发地形规格。 */
    data class SetSpec(val spec: ReliefSpec) : ReliefEvent

    /** 设置相机倾角（度）。 */
    data class SetTilt(val deg: Float) : ReliefEvent

    /** 设置视口尺寸（dp）；0 或负值视为未布局。 */
    data class SetViewport(val wDp: Float, val hDp: Float) : ReliefEvent

    /** 复位到未初始化态。 */
    data object Reset : ReliefEvent
}

/** 本包内收口标记：常规接受 / 被拒 / 非法输入 / 越界钳制 / 方位角归一 / 倾角降层 / 顶点封顶。 */
enum class ReliefMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（非有限浮点等），状态不变并进 Failed。 */
    INVALID,

    /** 字段越界被钳在合法域内。 */
    CLAMPED,

    /** 方位角归一到 [0, 360)。 */
    NORMALIZED,

    /** 倾角超过 45 度，层数自动降 1。 */
    AUTODOWN,

    /** 网格顶点超上限被钳到 40000。 */
    CAPPED,
}

/** 宿主四态：Ready / Degraded（有 clamped / autoDown / capped）/ Empty（未布局）/ Failed（携带 reason）。 */
enum class ReliefStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
