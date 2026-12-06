package io.legado.app.core.host.windowlattice

/**
 * 冰裂纹窗棂纯数据模型（为什么这样做：把容器尺寸收格、格点校验与对称铺格结果收口成
 * 不可变快照；适用条件：纯 JVM 调度层，供阅读页分隔与封面装饰复用，三包互不 import）。
 */

/**
 * 窗棂格点（归一化之后不可变，外部只读）。
 *
 * @property row 行号，落在当前网格行区间内（判据③）。
 * @property col 列号，落在当前网格列区间内（判据③）。
 * @property span 跨格数；装饰侧可按此画冰裂纹跨格条。
 */
data class LatticeCell(
    val row: Int,
    val col: Int,
    val span: Int,
)

/**
 * 窗棂状态快照（不可变，外部只读）。
 *
 * @property cells 校验去重之后的格点序列。
 * @property rows 网格行数，钳到 [2, 12]（判据①②）。
 * @property cols 网格列数，钳到 [2, 12]（判据①②）。
 */
data class LatticeState(
    val cells: List<LatticeCell>,
    val rows: Int,
    val cols: Int,
)

/** 事件封闭集合：窗棂侧发动作，收格与校验规则收口在 [WindowLatticeHost]。 */
sealed interface WindowLatticeEvent {

    /** 按容器尺寸铺格；行列越界钳制，行列积超 144 按比例收格（判据①②）。 */
    data class Resize(val rows: Int, val cols: Int) : WindowLatticeEvent

    /** 载入格点；越界丢弃、同坐标保留先到者（判据③⑤）。 */
    data class DataReady(val cells: List<LatticeCell>) : WindowLatticeEvent

    /** 翻转某格点；坐标不存在则被拒（判据④）。 */
    data class ToggleCell(val row: Int, val col: Int) : WindowLatticeEvent

    /** 复位到未铺格态；累计统计不清零。 */
    data object Reset : WindowLatticeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 超额收格 / 越界丢弃 / 重复去重 / 不存在拒入。 */
enum class LatticeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** rows / cols 越界被钳回。 */
    CLAMPED,

    /** 行列积超 144，按比例收格。 */
    TRIMMED,

    /** 格点 row / col 越界被丢弃。 */
    DROPPED,

    /** 同 (row, col) 重复，保留先到者。 */
    DEDUPED,

    /** 翻转不存在的格子被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / trimmed / dropped / deduped）/ Empty（未铺格）/ Failed。 */
enum class LatticeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
