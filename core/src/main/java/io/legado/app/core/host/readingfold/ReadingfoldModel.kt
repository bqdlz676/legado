package io.legado.app.core.host.readingfold

/**
 * 折页阅读契约：书页沿折痕对折显示，按折位数与总行数切分左右两栏，
 * 纯 JVM 内核，不持有 UI / 平台类型；本包与其他 host 子目录互不 import。
 */

/**
 * 折页规格（不可变，外部只读）。
 *
 * @property folds 折位数，钳到 [1, 4]（判据①）。
 * @property linesPerFold 每折行数 = 总行数 / folds 向上取整（判据②）。
 */
data class FoldSpec(
    val folds: Int,
    val linesPerFold: Int,
)

/**
 * 折页状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的折页规格。
 * @property leftLines 左栏行数。
 * @property rightLines 右栏行数；两者之和恒等于采用的总行数（判据③）。
 */
data class FoldState(
    val spec: FoldSpec,
    val leftLines: Int,
    val rightLines: Int,
)

/** 事件封闭集合：设折位数、设总行数、翻折交换左右、复位；迁移收口在 [ReadingfoldHost]。 */
sealed interface ReadingfoldEvent {
    /** 设定折位数；越界钳到 [1, 4]（判据①）。 */
    data class SetFolds(val folds: Int) : ReadingfoldEvent

    /** 设定总行数；≤0 时两栏均为 0 计 rejected（判据②），变化时按比例重算（判据⑤）。 */
    data class SetLines(val total: Int) : ReadingfoldEvent

    /** 交换左右两栏行数（判据④）。 */
    data object Flip : ReadingfoldEvent

    /** 复位到未设总行数态。 */
    data object Reset : ReadingfoldEvent
}

/** 处置标记：常规接受 / 折位钳制 / 拒入 / 左右交换 / 行数重映射 / 非法输入。 */
enum class ReadingfoldMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 折位数越界被钳回（判据①）。 */
    CLAMPED,

    /** 总行数 ≤0，两栏归零，事件被挡回（判据②）。 */
    REJECTED,

    /** 左右两栏行数交换（判据④）。 */
    FLIPPED,

    /** 总行数变化，两栏按比例重算（判据⑤）。 */
    REMAPPED,

    /** 状态机内部不变量失守，进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded(有 clamped/remapped) / Empty(未设总行数) / Failed。 */
enum class ReadingfoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
